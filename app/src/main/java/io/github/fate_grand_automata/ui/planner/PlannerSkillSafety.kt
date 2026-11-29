package io.github.fate_grand_automata.ui.planner

import org.json.JSONObject

/** Shared guard for skills represented as simple charge/timed buffs. Unsupported effects are
 * excluded rather than counting positive effects from a skill that can invalidate the plan. */
object PlannerSkillSafety {
    private val partyTargets=setOf("self","ptAll","ptOne","ptOther")
    private val forbidden=setOf("lossNp","lossMultiplyNp","lossHp","lossHpPer","lossHpSafe","lossHpPerSafe",
        "withdraw","replaceMember","transformServant","changeServant","shiftServant","movePosition",
        "moveToLastSubmember","swapFieldPosition","instantDeath","forceInstantDeath","callServant",
        "resurrection","revival","ptShuffle","fixCommandcard","releaseState","subState","moveState",
        "shortenBuffturn","shortenBuffcount","forceAllBuffNoact")
    private val negativeTypes=setOf("donotNoble","donotAct","donotSkill","donotGainnp","reduceNp",
        "downAtk","downNpdamage","downCommandatk","downCommandall","downDropnp","downGiveNp",
        "downFuncgainNp","overwriteBattleclass","overwriteClassrelatioAtk","overwriteClassRelation",
        "tdTypeChange","tdTypeChangeArts","tdTypeChangeBuster","tdTypeChangeQuick","limitMaxNp",
        "buffConvert","deadFunction","skillRankUp","overwriteSvtCardType","overwriteSubattribute")
    fun isEnemyCharge(f:JSONObject):Boolean{
        if(f.optString("funcType") !in setOf("hastenNpturn","delayNpturn"))return false
        val target=f.optString("funcTargetType")
        return f.optString("funcTargetTeam")=="enemy"||target in setOf("enemy","enemyAll","enemyOther")
    }
    fun usable(functions:List<JSONObject>):Boolean{
        for(f in functions){
            val type=f.optString("funcType")
            val team=f.optString("funcTargetTeam")
            val target=f.optString("funcTargetType")
            if(team=="enemy" && target in partyTargets)continue
            if(type in forbidden)return false
            if(target in partyTargets){
                val buffs=f.optJSONArray("buffs")?:continue
                for(i in 0 until buffs.length()){
                    val b=buffs.optJSONObject(i)?:return false
                    if(b.optString("type") in negativeTypes)return false
                    val tags=b.optJSONArray("vals")?:continue
                    if((0 until tags.length()).any{j->tags.optJSONObject(j)?.optString("name")=="buffNegativeEffect"})return false
                }
            }
        }
        return true
    }
}
