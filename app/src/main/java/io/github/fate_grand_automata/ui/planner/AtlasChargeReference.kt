package io.github.fate_grand_automata.ui.planner

import org.json.JSONObject

/** Explicitly chosen skill versions only. A read-only reference, not proof of owned upgrades. */
data class ChargeEffect(val skill: Int, val skillId: Long, val target: String, val percent: Int)
data class ChargeReference(val name: String, val effects: List<ChargeEffect>, val omitted: List<String>, val levels: List<Int>,val cooldowns:List<Int?> = List(3){null},val usableSlots:Set<Int> = (1..3).toSet()) {
    val self: Int get() = effects.filter { it.target == "self" }.sumOf { it.percent }
    val party: Int get() = effects.filter { it.target == "ptAll" }.sumOf { it.percent }
    val target: Int? get() = effects.filter { it.target == "ptOne" }.let { if (it.size <= 1) it.sumOf { e -> e.percent } else null }
    val other: Int get() = effects.filter { it.target == "ptOther" }.sumOf { it.percent }
    // Multiple single-target skills may all be assigned to one target in the integrated model.
    val planTarget: Int get() = effects.filter { it.target=="ptOne" }.sumOf{it.percent}
    val canPlan: Boolean get() = omitted.isEmpty() && listOf(self,party,other,planTarget).all{it in 0..100}
    // The old text inventory cannot represent ptOther or multiple target choices.
    val canTransfer: Boolean get() = canPlan && other==0 && target!=null
}
object AtlasChargeReference {
    fun inspect(text: String, levels: List<Int>, ids: List<Long>): ChargeReference {
        require(text.length <= 12_000_000 && levels.size == 3 && levels.all { it in 1..10 })
        require(ids.size == 3 && ids.all { it > 0 } && ids.distinct().size == 3)
        val root = JSONObject(text)
        require(root.getLong("id") > 0)
        val name = root.getString("name")
        val skills = root.getJSONArray("skills")
        require(skills.length() <= 100)
        val effects = mutableListOf<ChargeEffect>()
        val omitted = mutableListOf<String>()
        val cooldowns=mutableListOf<Int?>()
        for (slot in 1..3) {
            val matches = (0 until skills.length()).map { skills.getJSONObject(it) }.filter {
                it.optInt("num") == slot && it.getLong("id") == ids[slot-1]
            }
            require(matches.size == 1) { "スキル $slot のIDが一致しません" }
            val skill = matches.single()
            val result=inspectSkill(skill,slot,levels[slot-1])
            effects+=result.effects
            omitted+=result.omitted
            cooldowns+=result.cooldown
        }
        return ChargeReference(name,effects.toList(),omitted.toList(),levels.toList(),cooldowns.toList())
    }
    data class SkillResult(val effects:List<ChargeEffect>,val omitted:List<String>,val cooldown:Int?)
    fun inspectSkill(skill:JSONObject,slot:Int,level:Int):SkillResult{
        require(slot in 1..3&&level in 1..10)
        val effects=mutableListOf<ChargeEffect>()
        val omitted=mutableListOf<String>()
        val cooldown=skill.optJSONArray("coolDown")?.optInt(level-1,-1)?.takeIf{it in 1..20}
        val fs = skill.getJSONArray("functions")
        require(fs.length() <= 200)
        for (j in 0 until fs.length()) {
            val f = fs.getJSONObject(j)
            val type = f.getString("funcType")
            if (type != "gainNp") {
                // The same skill may have an enemy-only charge-bar counterpart (not NP gauge).
                if (PlannerSkillSafety.isEnemyCharge(f)) continue
                if (type.contains("Np",true)) omitted += "S$slot: $type（未対応）"
                continue
            }
            val v = f.optJSONArray("svals")?.optJSONObject(level-1)
            val target = f.optString("funcTargetType")
            val raw = v?.optInt("Value",-1) ?: -1
            val extra = v?.keys()?.asSequence()?.toSet().orEmpty() - setOf("Value","Rate","Turn","Count")
            val conditional = listOf("functvals","funcquestTvals","funcGroup","buffs").any { key ->
                f.has(key) && !f.isNull(key) && ((f.optJSONArray(key)?.length() ?: -1) != 0)
            }
            if (v == null || raw !in 0..10000 || raw % 100 != 0 ||
                v.optInt("Rate",-1) != 1000 || v.optInt("Turn",0) != 0 || v.optInt("Count",0) != 0 ||
                extra.isNotEmpty() || conditional || f.optString("funcTargetTeam") != "player" ||
                target !in setOf("self","ptAll","ptOne","ptOther")) {
                omitted += "S$slot: $type / $target（条件・対象・数値要確認）"
            } else effects += ChargeEffect(slot,skill.getLong("id"),target,raw/100)
        }
        return SkillResult(effects,omitted,cooldown)
    }
}
