package io.github.fate_grand_automata.ui.planner

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Local proposal only. Never changes the game or FGA battle configs. */
class SlotPlanStore(context:Context){
    private val prefs=context.getSharedPreferences("local_party_slot_plan_v1",Context.MODE_PRIVATE)
    private fun key(slot:Int):String{require(slot in 1..15);return "slot_"+slot}
    fun read(slot:Int):SlotPlan?=prefs.getString(key(slot),null)?.let{SlotPlanCodec.decode(it)}
    fun save(slot:Int,plan:SlotPlan){
        val k=key(slot)
        val edit=prefs.edit()
        prefs.getString(k,null)?.let{edit.putString(k+"_previous",it)}
        check(edit.putString(k,SlotPlanCodec.encode(plan)).remove(k+"_verified").commit())
    }
    fun restore(slot:Int):Boolean{
        val k=key(slot)
        val old=prefs.getString(k+"_previous",null)?:return false
        SlotPlanCodec.decode(old)
        return prefs.edit().putString(k,old).remove(k+"_previous").remove(k+"_verified").commit()
    }
    fun markReviewed(slot:Int,plan:SlotPlan):Boolean{
        val k=key(slot)
        if(read(slot)!=plan)return false
        return prefs.edit().putLong(k+"_verified",System.currentTimeMillis()).commit()
    }
    fun reviewed(slot:Int)=prefs.getLong(key(slot)+"_verified",0)
}
@Composable
fun PartySlotPlanPage(onDismiss:()->Unit){
    val context=LocalContext.current
    val store=remember(context){SlotPlanStore(context)}
    var slot by remember{mutableStateOf(10)}
    var refresh by remember{mutableStateOf(0)}
    var checked by remember{mutableStateOf(emptySet<Int>())}
    var message by remember{mutableStateOf("")}
    var confirmRestore by remember{mutableStateOf(false)}
    val plan=remember(slot,refresh){runCatching{store.read(slot)}.getOrNull()}
    AlertDialog(onDismissRequest=onDismiss,title={Text("PARTY 編成計画・照合")},text={
        Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("編成候補ページから保存した提案を確認します。ゲーム内への反映は手動です。")
            (1..15).chunked(5).forEach{group->Row{group.forEach{n->
                TextButton(modifier=Modifier.weight(1f),contentPadding=PaddingValues(0.dp),onClick={slot=n;checked=emptySet();message="";confirmRestore=false}){Text(if(n==slot)"●"+n else n.toString())}
            }}}
            Text("PARTY "+slot)
            if(plan==null)Text("保存済み計画なし。3T候補＋絆育成の画面から保存してください。")
            plan?.let{p->
                Text(p.quest+" / 火力未確認 "+p.unknownDamage+" Wave")
                if(p.event.isNotBlank())Text(p.event+" / 1枠加算 +"+p.drop)
                if(store.reviewed(slot)>0)Text("前回の手動確認済み（現在のゲーム状態を保証しません）")
                p.checklist(slot).forEachIndexed{i,line->
                    Row{Checkbox(checked=i in checked,onCheckedChange={yes->checked=if(yes)checked+i else checked-i});Text(line)}
                }
                if(p.targets.isNotEmpty())Text("単体NP付与候補："+p.targets.joinToString("、"))
                if(p.model.isNotBlank())Text(p.model)
                if(p.steps.isNotEmpty()){
                    Text("戦闘手順案（手動確認・操作用）")
                    SelectionContainer{Text(p.steps.joinToString("\n"))}
                }
                SelectionContainer{Text(p.checklist(slot).joinToString("\n"))}
                Button(enabled=checked.size==p.checklist(slot).size,onClick={
                    message=if(store.markReviewed(slot,p))"確認を記録しました" else "計画が変更されました。再確認してください"
                    refresh++
                }){Text("全枠・礼装を手動照合済みにする")}
                TextButton(onClick={
                    if(!confirmRestore){confirmRestore=true;message="直前のローカル計画に戻しますか？もう一度押してください。"}
                    else{message=if(store.restore(slot))"直前の計画を復元しました" else "復元できる計画がありません";refresh++;checked=emptySet();confirmRestore=false}
                }){Text(if(confirmRestore)"復元を確定" else "直前の計画を復元")}
            }
            Text(message)
        }
    },confirmButton={TextButton(onClick=onDismiss){Text("戻る")}})
}
