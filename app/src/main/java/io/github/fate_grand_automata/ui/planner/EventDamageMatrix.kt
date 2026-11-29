package io.github.fate_grand_automata.ui.planner

data class EquipDamageKey(val attacker:String,val ce:String,val wave:Int)
/** Explicit, reviewed lower estimates for every enemy in a wave, for this exact servant/CE.
 * Values must use the same party-independent assumptions as the base search. No guessed effects. */
object EventDamageMatrix {
    fun parse(raw:String,roster:List<OwnedAttacker>,ces:List<OwnedCe>,quest:QuestWaves):Map<EquipDamageKey,Int>{
        require(raw.length<=100_000)
        val names=roster.map{it.name}.toSet();val ceNames=ces.map{it.name}.toSet()
        val out=linkedMapOf<EquipDamageKey,Int>()
        for(line in raw.lineSequence().map{it.trim()}.filter{it.isNotBlank()&&!it.startsWith("#")}){
            val f=line.split('|').map{it.trim()}
            require(f.size==4){"4列が必要："+line}
            val w=f[2].toInt();require(f[0] in names&&f[1] in ceNames&&w in 1..3){"未登録名またはWave"}
            val damage=f[3].split(',').map{it.trim().toInt()}
            require(damage.size==quest.hp[w-1].size&&damage.all{it>=0}){"全敵の最低火力が必要"}
            // Convert the worst per-enemy margin to a lower bound on the largest HP.
            // This preserves the exact yes/no outcome even if enemies differ in HP and affinity.
            val hp=quest.hp[w-1];val margin=damage.zip(hp).minOf{(d,h)->d.toLong()-h}
            val low=(hp.maxOrNull()!!.toLong()+margin).coerceIn(0,Int.MAX_VALUE.toLong()).toInt()
            require(out.put(EquipDamageKey(f[0],f[1],w),low)==null){"重複行："+line}
        }
        return out
    }
}
