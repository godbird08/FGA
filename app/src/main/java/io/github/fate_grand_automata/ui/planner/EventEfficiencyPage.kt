package io.github.fate_grand_automata.ui.planner

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.util.Locale

data class EventRun(val label:String,val turns:Int,val seconds:Double,val ap:Int,val base:Double,val stacks:Double,val bonus:Int) {
    init { require(label.isNotBlank() && turns in 1..100 && seconds.isFinite() && seconds>0 && ap in 1..1000 && base.isFinite() && base>=0 && stacks.isFinite() && stacks>=0 && bonus in 0..600) }
    val perRun get()=base+stacks*bonus
    val perHour get()=perRun*3600/seconds
    val perAp get()=perRun/ap
}
object EventEfficiency {
    fun parse(raw:String)=raw.lineSequence().filter{it.isNotBlank()&&!it.trimStart().startsWith("#")}.map{
        val f=it.split('|').map(String::trim);require(f.size==7)
        EventRun(f[0],f[1].toInt(),f[2].toDouble(),f[3].toInt(),f[4].toDouble(),f[5].toDouble(),f[6].toInt())
    }.toList().also{require(it.size in 1..100)}
    fun rank(runs:List<EventRun>,perHour:Boolean)=runs.sortedByDescending{if(perHour)it.perHour else it.perAp}
}
@Composable
fun EventEfficiencyPage(onDismiss:()->Unit) {
    var raw by remember{mutableStateOf("")}
    var hour by remember{mutableStateOf(true)}
    var result by remember{mutableStateOf("")}
    AlertDialog(onDismissRequest=onDismiss,title={Text("イベント周回効率比較")},text={
        Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("同一のイベント素材1種を比較。対象アイテムの通常ドロップ枠数・基礎個数は実測平均、秒数はリザルトと再出撃を含める。成功した周回のみのモデルです。")
            Text("名前|ターン|秒/周|AP|礼装なし平均個数|平均ドロップ枠数|全礼装の1枠加算合計")
            OutlinedTextField(raw,{raw=it;result=""},modifier=Modifier.fillMaxWidth(),minLines=3,label={Text("編成別の実測・見積値")})
            TextButton(onClick={hour=!hour;result=""}){Text(if(hour)"優先：時間効率" else "優先：AP効率")}
            Button(onClick={result=runCatching{
                fun fmt(x:Double)=String.format(Locale.JAPAN,"%.2f",x)
                EventEfficiency.rank(EventEfficiency.parse(raw),hour).joinToString("\n\n"){r->
                    r.label+" / "+r.turns+"T\n"+fmt(r.perRun)+"個/周 / "+fmt(r.perHour)+"個/時 / "+fmt(r.perAp)+"個/AP"
                }
            }.getOrElse{"有効な7列を入力してください："+it.message.orEmpty()}}){Text("比較")}
            Text(result)
            Text("攻撃特効礼装は宝具火力の試算でイベント固有の威力アップとして確認してください。効果の対象・倍率が未確認の場合は加算しないでください。ドロップ率変化、ボックス・ポイントの別計算は未対応。")
        }
    },confirmButton={TextButton(onClick=onDismiss){Text("戻る")}})
}
