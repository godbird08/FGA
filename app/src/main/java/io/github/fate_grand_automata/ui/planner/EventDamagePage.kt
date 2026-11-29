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
import java.security.MessageDigest

class EventDamageStore(context:Context){
    private val prefs=context.getSharedPreferences("local_event_damage_v1",Context.MODE_PRIVATE)
    private fun signature(vararg data:String):String {
        val digest=MessageDigest.getInstance("SHA-256")
        data.forEach{v->val bytes=v.toByteArray(Charsets.UTF_8);digest.update(bytes.size.toString().toByteArray());digest.update(0.toByte());digest.update(bytes)}
        return digest.digest().joinToString(""){"%02x".format(it.toInt() and 255)}
    }
    fun readMatching(roster:String,ce:String,quest:String,event:String):Map<EquipDamageKey,Int>{
        if(prefs.getString("signature","")!=signature(roster,ce,quest,event))return emptyMap()
        return EventDamageMatrix.parse(prefs.getString("rows","").orEmpty(),PlannerText.roster(roster),PlannerText.ce(ce),PlannerText.quest(quest))
    }
    fun rawMatching(roster:String,ce:String,quest:String,event:String):String =
        if(prefs.getString("signature","")==signature(roster,ce,quest,event))prefs.getString("rows","").orEmpty() else ""
    fun save(roster:String,ce:String,quest:String,event:String,raw:String):Int{
        require(event.isNotBlank())
        val parsed=EventDamageMatrix.parse(raw,PlannerText.roster(roster),PlannerText.ce(ce),PlannerText.quest(quest))
        check(prefs.edit().putString("signature",signature(roster,ce,quest,event)).putString("rows",raw).commit())
        return parsed.size
    }
}
@Composable
fun EventDamagePage(onDismiss:()->Unit){
    val context=LocalContext.current
    val store=remember(context){EventDamageStore(context)}
    val source=remember(context){context.getSharedPreferences("local_party_search_v2",Context.MODE_PRIVATE)}
    val bond=remember(context){context.getSharedPreferences("local_bond_planner_v1",Context.MODE_PRIVATE)}
    val roster=source.getString("roster","").orEmpty();val ce=source.getString("ce","").orEmpty();val quest=source.getString("quest","").orEmpty()
    var event by remember{mutableStateOf(bond.getString("event_name","").orEmpty())}
    var raw by remember{mutableStateOf(store.rawMatching(roster,ce,quest,event))}
    var message by remember{mutableStateOf("")}
    AlertDialog(onDismissRequest=onDismiss,title={Text("イベント特効・礼装別火力")},text={
        Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("編成探索に、確認済みの礼装別最低火力を追加します。全体宝具で各敵を撃破する前提。イベント特効の種類・対象・倍率は公開情報で確認し、火力比較画面で試算してください。")
            Text(quest.ifBlank{"クエストを先に保存してください"})
            OutlinedTextField(event,{event=it;raw=store.rawMatching(roster,ce,quest,it);message=""},label={Text("イベント名・対象素材（編成画面と同じ）")})
            Text("1行：サーヴァント名|礼装名（凸別）|Wave番号|敵ごとの最低火力をカンマ区切り")
            Text("例：A|イベント礼装凸|1|40000,50000,60000")
            OutlinedTextField(raw,{raw=it;message=""},modifier=Modifier.fillMaxWidth(),minLines=4,label={Text("確認済みの火力")})
            Button(onClick={message=runCatching{
                "保存 "+store.save(roster,ce,quest,event,raw)+"件。イベント編成探索で反映します。"
            }.getOrElse{"入力エラー："+it.message.orEmpty()}}){Text("確認済み火力を保存")}
            Text(message)
            Text("所持情報・クエスト・イベント名が変わると自動的に無効化。未登録の組合せは既存の保守的な火力または未確認として扱います。固定敵構成のみ。自動特効取得・実戦保証はありません。")
        }
    },confirmButton={TextButton(onClick=onDismiss){Text("戻る")}})
}
