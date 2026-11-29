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
fun ExtendedTurnPage(onDismiss:()->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val source=remember(context){context.getSharedPreferences("local_party_search_v2",Context.MODE_PRIVATE)}
    val prefs=remember(context){context.getSharedPreferences("local_extended_turn_v1",Context.MODE_PRIVATE)}
    val quest=source.getString("quest","").orEmpty()
    var actors by remember{mutableStateOf(prefs.getString("actors","").orEmpty())}
    var options by remember{mutableStateOf(if(prefs.getString("quest",null)==quest)prefs.getString("options","").orEmpty() else "")}
    var busy by remember{mutableStateOf(false)}
    var result by remember{mutableStateOf("")}
    AlertDialog(onDismissRequest={if(!busy)onDismiss()},title={Text("3〜6ターンの手順試算")},text={
        Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("保存クエスト・固定前衛3騎に対して最短手順を探索。通常攻撃を含む1ターン単位の確認済み最低ダメージを使用します。カード運・ギミック・交代・敵行動は予測しません。")
            Text(quest.ifBlank{"先にクエストを保存"})
            Text("前衛3行：名前|初期NP|NP上限|全体または単体")
            OutlinedTextField(actors,{actors=it;result=""},enabled=!busy,minLines=3,label={Text("前衛")},modifier=Modifier.fillMaxWidth())
            Text("1行：Wave|手順名|宝具使用者1〜3または通常|敵別最低ダメージ|開始前NP付与3人分|終了後NP増加3人分|一度のみ使える資源名または -")
            Text("例：1|宝具A|1|40000,40000|50,0,0|20,0,0|スキルA")
            Text("同じ資源名は全Waveで1回まで。繰返し可能な手順のみ - を指定。ダメージ・NP増加は敵の生存状態が変化しても成立する下限を指定してください。")
            OutlinedTextField(options,{options=it;result=""},enabled=!busy,minLines=4,label={Text("確認済み手順候補")},modifier=Modifier.fillMaxWidth())
            Button(enabled=!busy,onClick={
                val a=actors;val o=options;busy=true;result=""
                scope.launch{
                    try{
                        val plan=withContext(Dispatchers.Default){ExtendedTurnPlanner.search(PlannerText.quest(quest),RepeatNpPlanner.actors(a),ExtendedTurnPlanner.parse(o))}
                        result=if(plan.steps==null)"条件内で候補なし"+(if(plan.truncated)"（探索上限）" else "（指定モデル内）") else
                            plan.steps.size.toString()+"ターン候補\n"+plan.steps.mapIndexed{i,s->"T"+(i+1)+" / W"+s.wave+" "+s.label+" / NP "+s.npBefore.joinToString(",")+" / 残HP "+s.remaining.joinToString(",")}.joinToString("\n")
                        result+="\n探索 "+plan.visited+"件。実戦成功は未検証。"
                        prefs.edit().putString("actors",a).putString("options",o).putString("quest",quest).apply()
                    }catch(e:CancellationException){throw e}catch(e:Exception){result="入力エラー："+e.message.orEmpty()}finally{busy=false}
                }
            }){Text(if(busy)"探索中" else "最短手順を試算")}
            Text(result)
        }
    },confirmButton={TextButton(enabled=!busy,onClick=onDismiss){Text("戻る")}})
}
