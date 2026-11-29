package io.github.fate_grand_automata.ui.planner
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

@Composable
fun IntegratedAutoPlanPage(onDismiss:()->Unit){
    val context=LocalContext.current
    val source=remember(context){context.getSharedPreferences("local_party_search_v2",Context.MODE_PRIVATE)}
    val prefs=remember(context){context.getSharedPreferences("local_bond_planner_v1",Context.MODE_PRIVATE)}
    val store=remember(context){SlotPlanStore(context)}
    val scope=rememberCoroutineScope()
    var cap by remember{mutableStateOf(prefs.getString("cost","").orEmpty())}
    var slot by remember{mutableStateOf("10")}
    var event by remember{mutableStateOf(false)}
    var bond by remember{mutableStateOf(prefs.getBoolean("bonus_first",false))}
    var busy by remember{mutableStateOf(false)}
    var friend by remember{mutableStateOf(runCatching{FriendSupportSpec.decode(prefs.getString("friend_support","").orEmpty())}.getOrNull())}
    var showFriend by remember{mutableStateOf(false)}
    var mystic by remember{mutableStateOf(runCatching{MysticCodeSpec.decode(prefs.getString("mystic_code","").orEmpty())}.getOrNull())}
    var showMystic by remember{mutableStateOf(false)}
    var result by remember{mutableStateOf<IntegratedAutoPlan.Result?>(null)}
    var pending by remember{mutableStateOf<SlotPlan?>(null)}
    var message by remember{mutableStateOf("")}
    if(showMystic)MysticCodeDialog(mystic,onSave={spec->mystic=spec;prefs.edit().putString("mystic_code",spec?.encode().orEmpty()).apply();result=null;pending=null;showMystic=false},onDismiss={showMystic=false})
    if(showFriend)FriendSupportDialog(friend,onSave={spec->friend=spec;prefs.edit().putString("friend_support",spec?.encode().orEmpty()).apply();result=null;pending=null;showFriend=false},onDismiss={showFriend=false})
    AlertDialog(onDismissRequest={if(!busy)onDismiss()},title={Text("自動編成・3〜6T試算")},text={
        Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("保存済み所持情報と公開クエスト、APK同梱の公開参照を使用。前衛各1回の通常攻撃宝具（単体は敵1体Waveのみ）、攻撃役1騎＋支援2騎の連射、攻撃役2騎＋支援1騎を比較。フレンドは後衛または指定した前衛支援役。スキルNPと基本火力を自動試算。ゲーム操作は行いません。")
            Text(source.getString("quest","").orEmpty().ifBlank{"先にクエスト検索から敵情報を保存"})
            OutlinedTextField(cap,{cap=it;result=null;pending=null},enabled=!busy,label={Text("編成コスト上限")},singleLine=true)
            TextButton(enabled=!busy,onClick={event=!event;result=null;pending=null}){Text(if(event)"保存済みイベント加算を利用（特効倍率は未対応）" else "通常周回")}
            TextButton(enabled=!busy,onClick={bond=!bond;result=null;pending=null}){Text(if(bond)"後衛：絆礼装優先" else "後衛：育成優先")}
            TextButton(enabled=!busy,onClick={showFriend=true}){Text(friend?.let{"前衛フレンド候補: "+it.name+" "+it.levels.joinToString("/")}?: "前衛フレンド候補を指定（任意）")}
            TextButton(enabled=!busy,onClick={showMystic=true}){Text(mystic?.let{"魔術礼装: "+it.name+" Lv."+it.level}?:"魔術礼装を指定（任意）")}
            Button(enabled=!busy,onClick={
                val selectedFriend=friend;val selectedMystic=mystic
                val max=cap;val ev=event;val b=bond;busy=true;result=null;pending=null;message=""
                scope.launch{
                    try{
                        result=withContext(Dispatchers.IO){
                            val r=PlannerText.roster(source.getString("roster","").orEmpty())
                            val e=PlannerText.ce(source.getString("ce","").orEmpty())
                            val q=PlannerText.quest(source.getString("quest","").orEmpty())
                            val enemies=EnemyReferenceText.decode(source.getString("enemy_reference","[]").orEmpty())
                            val catalog=context.assets.open("planner_reference.json").bufferedReader().use{IntegratedAutoPlan.catalog(it.readText())}
                            val members=runCatching{BondPlanning.members(prefs.getString("members","").orEmpty())}.getOrDefault(emptyList())
                            val equips=runCatching{BondPlanning.equipment(prefs.getString("ce","").orEmpty(),e)}.getOrDefault(emptyList())
                            val en=if(ev)prefs.getString("event_name","").orEmpty().also{require(it.isNotBlank()){"イベント名・報酬設定を先に保存"}} else ""
                            IntegratedAutoPlan.search(r,e,q,enemies,catalog,max.toInt(),members,equips,en,b,listOfNotNull(selectedFriend),selectedMystic)
                        }
                        prefs.edit().putString("cost",max).apply()
                    }catch(e:CancellationException){throw e}catch(e:Exception){message="計算不可："+e.message.orEmpty()}finally{busy=false}
                }
            }){Text(if(busy)"計算中" else "保存データから自動計算")}
            result?.let{r->
                Text("探索 "+r.examined+"件"+(if(r.limited)" / 探索範囲制限あり" else " / 基本モデル内"))
                if(r.candidates.isEmpty())Text("候補なし。実際の3T不可とは断定しません。")
                OutlinedTextField(slot,{slot=it;pending=null},label={Text("保存先 PARTY 1〜15")},singleLine=true)
                r.candidates.forEachIndexed{i,c->
                    Text("候補 "+(i+1)+" / "+c.turns+"T / 基本火力余裕 "+(c.margin?:"未確認")+" / コスト "+c.plan.cost)
                    c.plan.members.forEachIndexed{j,m->Text((j+1).toString()+" "+(if(m.support)"【フレンド】" else "")+m.name+" / "+m.ce.ifBlank{"礼装なし"})}
                    c.plan.steps.forEach{Text(it)}
                    Button(enabled=(slot.toIntOrNull()?:0) in 1..15,onClick={pending=c.plan}){Text("この候補を保存先へ割当")}
                }
                pending?.let{plan->
                    val number=slot.toIntOrNull()
                    if(number!=null&&number in 1..15){
                        val old=runCatching{store.read(number)}.getOrNull()
                        Text("PARTY "+number+" のローカル計画"+if(old==null)"を作成" else "を置換")
                        plan.members.forEachIndexed{i,m->if(old?.members?.getOrNull(i)!=m)Text("変更 "+(i+1)+": "+(old?.members?.getOrNull(i)?.name?:"未登録")+" → "+m.name+" / "+m.ce)}
                        Button(onClick={message=runCatching{store.save(number,plan);"計画・手順案を保存"}.getOrElse{"保存失敗："+it.message.orEmpty()};pending=null}){Text("確認して保存")}
                    }
                }
                Text("除外・要確認 "+r.notes.size+"件")
                r.notes.take(25).forEach{Text(it)}
            }
            Text(message)
            Text("強化状態・Lvが未確定のスキルは使用せず、未対応の特殊宝具は除外。単体宝具は敵1体Waveのみ。礼装の初期NP・ATK・一部の攻撃力/宝具威力を公開参照から試算。連射は即時NP付与・時限バフ・公開敵補正がある場合の非オーバーキル回収を試算。未対応の礼装効果、通常カード、交代、退場、ギミックは別途確認。表示は実戦成功保証ではありません。")
        }
    },confirmButton={TextButton(enabled=!busy,onClick=onDismiss){Text("戻る")}})
}
