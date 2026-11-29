package io.github.fate_grand_automata.ui.planner

import org.json.JSONObject
import kotlin.math.floor

/** Ordinary offensive NP. Use only verified rates, no assumed overkill or enemy attacks.
 * Formula: https://apps.atlasacademy.io/fgo-docs/deeper/battle/np.html
 * Hundredths are rounded down per hit, then the usable whole percent is rounded down. */
data class PublicNpRefund(val card:NpCard,val rateHundredths:Int,val hits:Int){
    init{require(rateHundredths in 0..10000&&hits in 1..50)}
    fun percent(enemyRates:List<Double?>,alive:List<Int>,cardBuff:Double,npGainBuff:Double):Int{
        require(enemyRates.size==alive.size)
        val factor=when(card){NpCard.ARTS->3.0;NpCard.QUICK->1.0;NpCard.BUSTER->0.0}
        var amount=0L
        for(i in alive.indices){
            if(alive[i]<=0)continue
            val rate=enemyRates[i]?.takeIf{it.isFinite()&&it in 0.0..5.0}?:continue
            val perHit=floor(rateHundredths*factor*(1+cardBuff.coerceIn(0.0,400.0)/100)*rate*(1+npGainBuff.coerceIn(0.0,400.0)/100)).toLong()
            amount+=perHit*hits
        }
        return (amount/100).coerceIn(0,300).toInt()
    }
    companion object{
        fun from(np:JSONObject,card:NpCard,level:Int):PublicNpRefund?{
            val values=np.optJSONObject("npGain")?.optJSONArray("np")?:return null
            val rate=values.optInt(level-1,-1).takeIf{it in 0..10000}?:return null
            val dist=np.optJSONArray("npDistribution")?:return null
            if(dist.length() !in 1..50)return null
            val parts=(0 until dist.length()).map{dist.optInt(it,-1)}
            if(parts.any{it<0}||parts.sum()!=100)return null
            return PublicNpRefund(card,rate,parts.size)
        }
    }
}
