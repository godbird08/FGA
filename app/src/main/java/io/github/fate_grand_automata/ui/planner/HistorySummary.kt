package io.github.fate_grand_automata.ui.planner
data class HistorySession(val config:String,val party:Int?,val runs:Int,val withdraws:Int,val seconds:Long,val ce:Int)
data class HistoryGroup(val config:String,val party:Int?,val sessions:Int,val runs:Long,val withdraws:Long,val seconds:Long,val ce:Long){
    val secondsPerRun:Double? get()=if(runs>0&&seconds>0)seconds.toDouble()/runs else null
    val runsPerHour:Double? get()=secondsPerRun?.let{3600/it}
}
object HistorySummary{
    fun aggregate(rows:List<HistorySession>):List<HistoryGroup>{
        require(rows.size<=100)
        return rows.filter{it.runs>=0&&it.withdraws>=0&&it.seconds>=0&&it.ce>=0}.groupBy{it.config to it.party}.map{(k,v)->
            HistoryGroup(k.first,k.second,v.size,v.sumOf{it.runs.toLong()},v.sumOf{it.withdraws.toLong()},v.sumOf{it.seconds},v.sumOf{it.ce.toLong()})
        }.sortedWith(compareByDescending<HistoryGroup>{it.runsPerHour?:-1.0}.thenByDescending{it.runs})
    }
}
