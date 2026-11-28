package io.github.fate_grand_automata.ui.planner

/** Manual planning aid, fixed 3-person frontline, no swaps or card follow-up.
 * Inputs must be conservative lower bounds for that exact team, enemy and turn.
 * Refund only credited to the actor who actually fires. NP is consumed in full.
 * Supports may never fire. No implied skill refresh, overkill, or passive charge. */
object ChaldeaUniform {
    const val name = "魔術礼装・カルデア"
    fun attackUp(level:Int):Int {
        require(level in 1..10)
        return if(level==10) 50 else 28+2*level
    }
    fun withInstantEnhancement(input:DamageInput,level:Int):DamageEstimate =
        NpDamage.calculate(input.copy(attackBuff=input.attackBuff+attackUp(level)))
}
data class RepeatActor(val name:String,val initial:Int,val cap:Int,val allEnemyNp:Boolean) {
    init { require(name.isNotBlank() && cap in listOf(100,200,300) && initial in 0..cap) }
}
data class RepeatCell(val charge:Int,val refund:Int,val low:Long?,val boostedLow:Long?) {
    init { require(charge in 0..300 && refund in 0..300 && listOf(low,boostedLow).all{it==null||it>=0}) }
}
data class RepeatPlan(val attackers:List<Int>,val masterWave:Int?,val npBefore:List<Int>,val minMargin:Long)
object RepeatNpPlanner {
    fun search(actors:List<RepeatActor>, quest:QuestWaves, turns:List<List<RepeatCell>>):List<RepeatPlan> {
        require(actors.size==3 && actors.map{it.name.trim()}.distinct().size==3)
        require(turns.size==3 && turns.all{it.size==3})
        val out=mutableListOf<RepeatPlan>()
        fun visit(w:Int,np:List<Int>,master:Int?,chosen:List<Int>,before:List<Int>,margin:Long) {
            if(w==3){out+=RepeatPlan(chosen,master,before,margin);return}
            val cells=turns[w]
            val charged=np.mapIndexed{i,n->minOf(actors[i].cap,n+cells[i].charge)}
            val hp=quest.hp[w].maxOrNull()!!.toLong()
            for(i in actors.indices) {
                if(charged[i]<100 || (!actors[i].allEnemyNp && quest.hp[w].size>1))continue
                val c=cells[i]
                for(use in listOf(false,true)){
                    if(use && master!=null)continue
                    val low=if(use)c.boostedLow else c.low
                    if(low==null || low<hp)continue
                    val next=charged.toMutableList()
                    next[i]=minOf(actors[i].cap,c.refund)
                    visit(w+1,next,if(use)w else master,chosen+i,before+charged[i],minOf(margin,low-hp))
                }
            }
        }
        visit(0,actors.map{it.initial},null,emptyList(),emptyList(),Long.MAX_VALUE)
        return out.sortedWith(compareBy<RepeatPlan>{it.masterWave!=null}.thenByDescending{it.minMargin}).take(10)
    }
    fun actors(raw:String):List<RepeatActor> = raw.lineSequence().filter{it.isNotBlank()}.map { row ->
        val f=row.split('|').map{it.trim()};require(f.size==4)
        RepeatActor(f[0],f[1].toInt(),f[2].toInt(),when(f[3]){"全体"->true;"単体"->false;else->error("宝具種別は全体または単体")})
    }.toList()
    fun turns(raw:String):List<List<RepeatCell>> = raw.lineSequence().filter{it.isNotBlank()}.map { row ->
        row.split(';').map{cell->
            val f=cell.split(',').map{it.trim()};require(f.size==4)
            fun low(s:String)=if(s=="?")null else s.toLong()
            RepeatCell(f[0].toInt(),f[1].toInt(),low(f[2]),low(f[3]))
        }
    }.toList()
}
