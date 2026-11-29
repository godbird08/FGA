package io.github.fate_grand_automata.ui.planner

/** Offline rear-slot allocation. Costs and bond bonuses must be confirmed by the user.
 *  One external support is reserved in the rear and is not charged to the player's cost.
 *  No game input or account access. A blank CE is allowed. */
data class BondMember(val name:String,val cost:Int,val priority:Int) {
    init { require(name.isNotBlank() && cost in 0..30 && priority in 0..100) }
}
data class BondEquipment(val name:String,val cost:Int,val bonus:Int,val count:Int,val eventDrop:Int=0) {
    init { require(name.isNotBlank() && cost in 0..30 && bonus in 0..100 && count in 0..999 && eventDrop in 0..100) }
}
data class BondRear(val members:List<BondMember>,val equipment:List<BondEquipment>,val cost:Int) {
    val priority:Int get()=members.sumOf{it.priority}
    val bonus:Int get()=equipment.sumOf{it.bonus}
    val eventDrop:Int get()=equipment.sumOf{it.eventDrop}
}
object BondPlanning {
    private data class Choice<T>(val items:List<T>,val score:Int)
    private fun <T> choices(items:List<T>,slots:Int,budget:Int,cost:(T)->Int,score:(T)->Int):Map<Pair<Int,Int>,Choice<T>> {
        val dp=mutableMapOf((0 to 0) to Choice<T>(emptyList(),0))
        for(item in items) {
            for((key,old) in dp.toMap()) {
                val (n,c)=key
                val next=(n+1) to (c+cost(item))
                if(next.first>slots || next.second>budget)continue
                val candidate=Choice(old.items+item,old.score+score(item))
                if(candidate.score>(dp[next]?.score?:-1))dp[next]=candidate
            }
        }
        return dp
    }
    fun rear(frontNames:Set<String>,usedCe:Map<String,Int>,members:List<BondMember>,equipment:List<BondEquipment>,
             remainingCost:Int,slots:Int=2,preferBondBonus:Boolean=false,preferEvent:Boolean=false,equipmentSlots:Int=slots):BondRear? {
        require(slots in 1..3 && equipmentSlots in slots..5 && remainingCost in 0..200 && members.size<=500 && equipment.size<=PartySearch.MAX_CE)
        require(members.map{it.name}.distinct().size==members.size && equipment.map{it.name}.distinct().size==equipment.size)
        require(usedCe.values.all{it>=0})
        val m=choices(members.filter{it.name !in frontNames},slots,remainingCost,{it.cost},{it.priority})
        val available=equipment.flatMap{e->List((e.count-(usedCe[e.name]?:0)).coerceIn(0,equipmentSlots)){e}}
        val e=choices(available,equipmentSlots,remainingCost,{it.cost},{if(preferEvent)it.eventDrop*501+it.bonus else it.bonus})
        var best:BondRear?=null
        val compare=if(preferEvent)compareBy<BondRear>{it.eventDrop}.thenBy{it.bonus}.thenBy{it.priority}.thenByDescending{it.cost}
            else if(preferBondBonus)compareBy<BondRear>{it.bonus}.thenBy{it.priority}.thenByDescending{it.cost}
            else compareBy<BondRear>{it.priority}.thenBy{it.bonus}.thenByDescending{it.cost}
        for((mk,mv) in m) {
            if(mk.first!=slots)continue
            for((ek,ev) in e) {
                if(ek.first>equipmentSlots || mk.second+ek.second>remainingCost)continue
                val candidate=BondRear(mv.items,ev.items,mk.second+ek.second)
                if(best==null || compare.compare(candidate,best)>0)best=candidate
            }
        }
        return best
    }
    fun members(raw:String)=raw.lineSequence().filter{it.isNotBlank()&&!it.trimStart().startsWith("#")}.mapNotNull{
        val f=it.split('|').map(String::trim);require(f.size==3){"サーヴァント：名前|コスト|育成優先度"}
        if(f[1].isBlank()||f[1]=="?")null else BondMember(f[0],f[1].toInt(),f[2].toInt())
    }.toList()
    fun equipment(raw:String,owned:List<OwnedCe>):List<BondEquipment> = raw.lineSequence().filter{it.isNotBlank()&&!it.trimStart().startsWith("#")}.mapNotNull{
        val f=it.split('|').map(String::trim);require(f.size in 3..4){"礼装：名前|コスト|絆ボーナス%|イベント1枠加算（任意）"}
        val ce=owned.singleOrNull{it.name==f[0]}?:error("所持礼装にない名前："+f[0])
        if(f[1].isBlank()||f[1]=="?")null else BondEquipment(f[0],f[1].toInt(),f[2].toInt(),ce.count,f.getOrNull(3)?.toInt()?:0)
    }.toList()
}
