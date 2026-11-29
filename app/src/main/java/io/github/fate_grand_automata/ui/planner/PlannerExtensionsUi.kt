package io.github.fate_grand_automata.ui.planner

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun QuestLookupPage(onDismiss:()->Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val cache=remember(context){QuestCache(context)}
    var recent by remember{mutableStateOf(emptyList<CachedQuest>())}
    var name by remember{mutableStateOf("")}
    var hits by remember{mutableStateOf(emptyList<QuestLookup.Hit>())}
    var busy by remember{mutableStateOf(false)}
    var message by remember{mutableStateOf("")}
    var preview by remember{mutableStateOf<AtlasImport.QuestPreview?>(null)}
    AlertDialog(onDismissRequest={if(!busy)onDismiss()},title={Text("初見クエスト検索（JP）")},text={
        Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("検索ボタンで公開APIにクエスト名だけを送信します。所持情報は送信しません。")
            OutlinedTextField(name,{name=it;hits=emptyList();preview=null;message=""},enabled=!busy,label={Text("クエスト名")},modifier=Modifier.fillMaxWidth())
            Button(enabled=!busy&&name.isNotBlank(),onClick={
                val query=name;busy=true;hits=emptyList();preview=null;message=""
                scope.launch{
                    try{
                        hits=withContext(Dispatchers.IO){QuestLookup.search(query)}
                        message="検索結果 "+hits.size+"件（最大30件表示）"
                    }catch(e:CancellationException){throw e}catch(e:Exception){message="検索失敗："+e.message.orEmpty()}finally{busy=false}
                }
            }){Text(if(busy)"取得中" else "検索")}
            Button(enabled=!busy,onClick={
                busy=true
                scope.launch{
                    try{recent=withContext(Dispatchers.IO){cache.recent()};message="保存済み公開データ "+recent.size+"件"}
                    catch(e:CancellationException){throw e}catch(e:Exception){message="読込失敗："+e.message.orEmpty()}finally{busy=false}
                }
            }){Text("過去に取得したクエストを表示（オフライン）")}
            recent.forEach{c->
                TextButton(enabled=!busy,onClick={
                    preview=runCatching{c.preview()}.getOrNull()
                    message="保存データ：現在の敵構成・開催状況は未確認"
                }){Text(c.name+" / ID "+c.id+" Phase "+c.phase+" / "+java.text.DateFormat.getDateInstance().format(java.util.Date(c.savedAt)))}
            }
            Text(message)
            val now=System.currentTimeMillis()/1000
            QuestLookup.ranked(hits,name,now).take(30).forEach{h->
                Text(h.name+" / "+h.spot+" / "+h.war+" / "+h.type+" / "+h.afterClear+
                    " / ID "+h.id+" Phase "+h.phase+(h.ap?.let{" / AP "+it}?:"")+(if(h.closedAt?.let{it in 1..now}==true)" / 終了済み候補" else ""))
                Button(enabled=!busy,onClick={
                    busy=true;preview=null;message=""
                    scope.launch{
                        try{
                            val fetched=withContext(Dispatchers.IO){
                                val raw=QuestLookup.phaseRaw(h)
                                val p=QuestLookup.parsePhase(raw,h)
                                val saved=runCatching{cache.save(h,raw)}.isSuccess
                                p to saved
                            }
                            preview=fetched.first;message="取得成功・敵構成を確認してください"+(if(fetched.second)"" else "（キャッシュ保存失敗）")
                        }
                        catch(e:CancellationException){throw e}catch(e:Exception){
                            val cached=withContext(Dispatchers.IO){cache.read(h.id,h.phase)}
                            preview=cached?.preview()
                            message="取得失敗："+e.message.orEmpty()+(if(cached!=null)" / 過去のデータを表示（現行構成未確認）" else "")
                        }finally{busy=false}
                    }
                }){Text("敵情報を取得")}
            }
            preview?.let{p->
                Text(p.text);p.warnings.forEach{Text(it)}
                p.enemies.forEach{e->Text("W"+e.wave+" "+e.name+" / HP "+e.hp+" / "+(e.clazz?:"クラス不明")+" / "+(e.attribute?:"属性不明")+" / 特性 "+(e.traits?.joinToString(",")?:"未確認")+" / NP補正 "+(e.npRate?.let{it.toString()+"倍"}?:"未確認"))}
                Button(enabled=!busy,onClick={
                    val prefs=context.getSharedPreferences("local_party_search_v2",Context.MODE_PRIVATE)
                    val old=prefs.getString("roster","").orEmpty()
                    val enemies=EnemyReferenceText.encode(p.enemies)
                    val same=prefs.getString("quest",null)==p.text&&prefs.getString("enemy_reference",null)==enemies
                    message=if(prefs.edit().putString("roster",if(same)old else PlannerText.clearDamage(old)).putString("quest",p.text).putString("enemy_reference",enemies).commit())
                        "クエストを保存しました。編成候補画面で再計算してください。" else "保存失敗"
                }){Text("このクエストを保存")}
            }
        }
    },confirmButton={TextButton(enabled=!busy,onClick=onDismiss){Text("戻る")}})
}

@Composable
fun RepeatPlannerPage(onDismiss:()->Unit) {
    val context=LocalContext.current
    val prefs=remember(context){context.getSharedPreferences("local_repeat_planner_v1",Context.MODE_PRIVATE)}
    val questPrefs=remember(context){context.getSharedPreferences("local_party_search_v2",Context.MODE_PRIVATE)}
    var actors by remember{mutableStateOf(prefs.getString("actors","").orEmpty())}
    val masterPrefs=remember(context){context.getSharedPreferences("local_master_uniform_v1",Context.MODE_PRIVATE)}
    var quest by remember{mutableStateOf(questPrefs.getString("quest","").orEmpty())}
    var masterLevel by remember{mutableStateOf(masterPrefs.getString("level","1").orEmpty())}
    var turns by remember{mutableStateOf(if(prefs.getString("quest",null)==quest && prefs.getString("master",null)==masterLevel) prefs.getString("turns","").orEmpty() else "")}
    var result by remember{mutableStateOf("")}
    val attack=runCatching{ChaldeaUniform.attackUp(masterLevel.toInt())}.getOrNull()
    AlertDialog(onDismissRequest=onDismiss,title={Text("宝具連射・支援役の編成試算")},text={
        Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("魔術礼装・カルデア固定。自前3騎、交代なし。各Wave1宝具。支援役が宝具を撃たない編成も探索します。")
            OutlinedTextField(masterLevel,{masterLevel=it;result="";turns=""},label={Text("魔術礼装Lv（未確認時は1）")},singleLine=true)
            Text("瞬間強化：攻撃力 "+(attack?.let{"$it%"}?:"不明")+" / 1T / 1回")
            Text("1行1騎：名前|初期NP|NP上限|全体 または 単体。上限は宝具Lvに合わせて100/200/300を指定。")
            OutlinedTextField(actors,{actors=it;result="";turns=""},label={Text("前衛3騎")},modifier=Modifier.fillMaxWidth(),minLines=3)
            OutlinedTextField(quest,{quest=it;result="";turns=""},label={Text("クエスト名＋3行の敵HP")},modifier=Modifier.fillMaxWidth(),minLines=4)
            Text("1行1Wave。左から3騎の「そのターンに付与されるNP,宝具後最低回収NP,通常最低火力,瞬間強化込み最低火力」を ; で区切ります。未確認火力は ?。支援スキルの対象・使用回数・CTを先に確認してください。")
            OutlinedTextField(turns,{turns=it;result=""},label={Text("3 Waveの確認済み数値")},modifier=Modifier.fillMaxWidth(),minLines=3)
            Button(onClick={
                result=runCatching{
                    requireNotNull(attack)
                    val a=RepeatNpPlanner.actors(actors)
                    val q=PlannerText.quest(quest)
                    val rows=RepeatNpPlanner.turns(turns)
                    val plans=RepeatNpPlanner.search(a,q,rows)
                    prefs.edit().putString("actors",actors).putString("turns",turns).putString("master",masterLevel).putString("quest",quest).apply()
                    masterPrefs.edit().putString("level",masterLevel).apply()
                    if(plans.isEmpty())"入力条件で成立する候補なし" else plans.mapIndexed{i,p->
                        "候補 "+(i+1)+"："+p.attackers.mapIndexed{w,x->"W"+(w+1)+" "+a[x].name+"（NP "+p.npBefore[w]+"%）"}.joinToString(" → ")+
                            "\n瞬間強化："+(p.masterWave?.let{"W"+(it+1)}?:"不要")+" / 最小火力余裕 "+p.minMargin
                    }.joinToString("\n\n")
                }.getOrElse{"入力エラー："+it.message.orEmpty()}
            }){Text("連射候補を計算")}
            Text(result)
            Text("火力・回収量は全敵・最低乱数・実際のスキル順を確認した値が必要です。CT短縮・条件付きNP・敵ギミックは自動計算しません。")
        }
    },confirmButton={TextButton(onClick=onDismiss){Text("戻る")}})
}
