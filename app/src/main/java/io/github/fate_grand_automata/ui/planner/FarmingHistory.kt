package io.github.fate_grand_automata.ui.planner

import android.content.Context
import io.github.fate_grand_automata.scripts.entrypoints.AutoBattle
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date

object FarmingHistory {
    private fun prefs(c:Context)=c.getSharedPreferences("local_farming_history_v1",Context.MODE_PRIVATE)
    @Synchronized fun record(c:Context,e:AutoBattle.ExitException,configName:String?,party:Int?){
        val s=e.state
        val old=read(c)
        val data=JSONArray().put(JSONObject().put("at",System.currentTimeMillis())
            .put("reason",e.reason.javaClass.simpleName).put("runs",s.timesRan).put("withdraws",s.withdrawCount)
            .put("config",configName?:JSONObject.NULL).put("party",party?.takeIf{it in 0..14}?.plus(1)?:JSONObject.NULL)
            .put("minTurns",s.minTurnsPerRun).put("maxTurns",s.maxTurnsPerRun)
            .put("limit",s.runLimit?:JSONObject.NULL)
            .put("seconds",s.totalTime.inWholeSeconds).put("refills",s.timesRefilled).put("ces",s.ceDropCount))
        for(i in 0 until minOf(old.length(),99))data.put(old.getJSONObject(i))
        check(prefs(c).edit().putString("sessions",data.toString()).commit())
    }
    fun read(c:Context):JSONArray=JSONArray(prefs(c).getString("sessions","[]")?:"[]")
    fun clear(c:Context){prefs(c).edit().remove("sessions").apply()}
}
@Composable
fun FarmingHistoryPage(onDismiss:()->Unit){
    val context=LocalContext.current
    var rows by remember{mutableStateOf(runCatching{FarmingHistory.read(context)}.getOrDefault(JSONArray()))}
    var confirm by remember{mutableStateOf(false)}
    AlertDialog(onDismissRequest=onDismiss,title={Text("周回履歴（端末内）")},text={
        Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("停止したセッションを最大100件保存します。周回数はFGAの集計値です。強制終了時は記録されない場合があります。")
            if(rows.length()==0)Text("履歴なし")
            val groups=HistorySummary.aggregate((0 until minOf(rows.length(),100)).map{ i ->
                val r=rows.getJSONObject(i)
                HistorySession(r.optString("config").takeUnless{it=="null"||it.isBlank()}?:"未記録",r.optInt("party",-1).takeIf{it in 1..15},r.optInt("runs"),r.optInt("withdraws"),r.optLong("seconds"),r.optInt("ces"))
            })
            if(groups.isNotEmpty()){
                Text("戦闘設定名・PARTY別集計（異なるクエストが混在する場合あり）")
                groups.forEach{g->
                    val sec=g.secondsPerRun?.let{String.format(java.util.Locale.JAPAN,"%.1f",it)}?:"不明"
                    val speed=g.runsPerHour?.let{String.format(java.util.Locale.JAPAN,"%.1f",it)}?:"不明"
                    Text(g.config+" / PARTY "+(g.party?:"未記録")+" / "+g.sessions+"セッション\n周回 "+g.runs+" / "+sec+"秒/周 / "+speed+"周/時 / 撤退 "+g.withdraws+" / CE "+g.ce)
                }
                HorizontalDivider()
            }
            for(i in 0 until rows.length()){
                val row=rows.getJSONObject(i)
                Text(DateFormat.getDateTimeInstance().format(Date(row.getLong("at")))+" / "+row.optString("reason")+(row.optString("config").takeIf{it.isNotBlank()&&it!="null"}?.let{" / "+it}?:"")+
                    "\n周回 "+row.optInt("runs")+" / 撤退 "+row.optInt("withdraws")+" / "+row.optLong("seconds")+"秒 / AP回復 "+row.optInt("refills")+" / CE "+row.optInt("ces")+(if(row.has("minTurns")&&row.optInt("runs")>0)" / "+row.optInt("minTurns")+"〜"+row.optInt("maxTurns")+"T" else ""))
                HorizontalDivider()
            }
            if(confirm){Button(onClick={FarmingHistory.clear(context);rows=JSONArray();confirm=false}){Text("全履歴を削除する")}}
            else TextButton(onClick={confirm=true}){Text("履歴を削除")}
        }
    },confirmButton={TextButton(onClick=onDismiss){Text("戻る")}})
}
