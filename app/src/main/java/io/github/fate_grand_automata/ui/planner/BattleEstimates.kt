package io.github.fate_grand_automata.ui.planner

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.floor

object EnemyReferenceText {
    fun encode(enemies:List<AtlasImport.EnemyReference>):String = JSONArray().apply {
        enemies.forEach{e->put(JSONObject().put("wave",e.wave).put("name",e.name).put("hp",e.hp)
            .put("class",e.clazz?:JSONObject.NULL).put("attribute",e.attribute?:JSONObject.NULL)
            .put("traits",e.traits?.let{JSONArray(it)}?:JSONObject.NULL).put("npRate",e.npRate?:JSONObject.NULL))}
    }.toString()
    fun decode(raw:String):List<AtlasImport.EnemyReference>{
        val a=JSONArray(raw);require(a.length()<=18)
        fun field(x:JSONObject,k:String)=x.optString(k).takeUnless{it.isBlank()||it=="null"}
        return List(a.length()){i->val x=a.getJSONObject(i)
            val traits=x.optJSONArray("traits")?.let{v->List(v.length()){v.getInt(it)}}
            val rate=x.optDouble("npRate",Double.NaN).takeIf{it.isFinite()&&it in 0.0..5.0}
            AtlasImport.EnemyReference(x.getInt("wave"),x.getString("name"),x.getInt("hp"),field(x,"class"),field(x,"attribute"),traits,rate)
        }
    }
}
data class RefundEnemy(val hits:Int,val overkillHits:Int,val rate:Double) {
    init {require(hits in 1..50 && overkillHits in 0..hits && rate.isFinite() && rate in 0.0..5.0)}
}
data class RefundInput(val card:NpCard,val ratePercent:Double,val cardBuff:Double,val npGainBuff:Double,val enemies:List<RefundEnemy>) {
    init {
        require(ratePercent.isFinite() && ratePercent in 0.0..100.0)
        require(listOf(cardBuff,npGainBuff).all{it.isFinite()&&it in -100.0..400.0})
        require(enemies.size in 1..6)
    }
}
data class RefundEstimate(val noOverkill:Double,val withSpecifiedOverkill:Double)
object NpRefund {
    /** Ordinary offensive NP; explicit effective enemy rate. No flat NP gains, card followup,
     * first-card bonus or critical. Decimal flooring approximation, not a game-exact simulator. */
    fun estimate(x:RefundInput):RefundEstimate {
        val cardRate=when(x.card){NpCard.ARTS->3.0;NpCard.QUICK->1.0;NpCard.BUSTER->0.0}
        var ordinary=0L;var specified=0L
        for(e in x.enemies){
            val hundredths=floor(x.ratePercent*cardRate*(1+x.cardBuff/100)*e.rate*(1+x.npGainBuff/100)*100+1e-8).toLong()
            ordinary+=hundredths*e.hits
            specified+=hundredths*(e.hits-e.overkillHits)+(hundredths*3/2)*e.overkillHits
        }
        return RefundEstimate(ordinary/100.0,specified/100.0)
    }
    fun enemies(raw:String):List<RefundEnemy> = raw.lineSequence().filter{it.isNotBlank()}.map{line->
        val f=line.split(',').map{it.trim()};require(f.size==3)
        RefundEnemy(f[0].toInt(),f[1].toInt(),f[2].toDouble())
    }.toList()
}
data class CeDamageProfile(val name:String,val atk:Int,val cardBuff:Double,val attackBuff:Double,val npBuff:Double,val powerBuff:Double,val eventPower:Double=0.0) {
    init {require(name.isNotBlank()&&atk in 0..10000 && listOf(cardBuff,attackBuff,npBuff,powerBuff,eventPower).all{it.isFinite()&&it in -100.0..400.0})}
}
data class CeDamageResult(val name:String,val normal:DamageEstimate,val enhanced:DamageEstimate)
object CeDamageComparison {
    fun compare(base:DamageInput,profiles:List<CeDamageProfile>,masterLevel:Int):List<CeDamageResult> {
        require(profiles.size in 1..100 && profiles.map{it.name}.distinct().size==profiles.size)
        return profiles.map{ce->
            val x=base.copy(atk=base.atk+ce.atk,cardBuff=base.cardBuff+ce.cardBuff,attackBuff=base.attackBuff+ce.attackBuff,
                npBuff=base.npBuff+ce.npBuff,powerBuff=base.powerBuff+ce.powerBuff+ce.eventPower)
            CeDamageResult(ce.name,NpDamage.calculate(x),ChaldeaUniform.withInstantEnhancement(x,masterLevel))
        }.sortedByDescending{it.normal.low}
    }
    fun profiles(raw:String):List<CeDamageProfile> = raw.lineSequence().filter{it.isNotBlank()}.map{line->
        val f=line.split('|').map{it.trim()};require(f.size in 6..7)
        CeDamageProfile(f[0],f[1].toInt(),f[2].toDouble(),f[3].toDouble(),f[4].toDouble(),f[5].toDouble(),f.getOrNull(6)?.toDouble()?:0.0)
    }.toList()
}
