package io.github.fate_grand_automata.ui.planner

/** Read-only reference. Never assumes a skill version is owned or an effect is unconditional. */
data class RawSkillEffect(val type: String, val target: String, val team: String,
    val value: Int?, val rate: Int?, val turns: Int?, val count: Int?,
    val buffs: List<String>, val extraFields: Set<String>, val conditions: Boolean)
data class SkillEffectReference(val label: String, val percent: Double?, val turns: Int?,
    val target: String, val review: Boolean)
object SkillReference {
    private val targets = setOf("self", "ptOne", "ptAll", "ptOther")
    private val known = mapOf("upAtk" to "攻撃力アップ", "upNpdamage" to "宝具威力アップ",
        "upCommandatk" to "カード性能アップ（色の確認が必要）", "upDamage" to "威力アップ（条件確認）",
        "upDropnp" to "NP獲得量アップ", "downDefence" to "防御力ダウン")
    private val referenceDamageTypes = setOf("damageNp", "damageNpPierce", "damageNpIndividual", "damageNpAndOrCheckIndividuality", "damageNpStateIndividual", "damageNpStateIndividualFix", "damageNpIndividualSum", "damageNpRare", "damageNpSafe", "damageNpHpratioHigh", "damageNpHpratioLow", "damageNpCounter", "damageNpBattlePointPhase")
    fun inspect(e: RawSkillEffect): SkillEffectReference {
        val label = when (e.type) {
            "gainNp" -> "NPチャージ"
            "damageNp" -> "宝具ダメージ倍率"
            "addState", "addStateShort" -> e.buffs.joinToString(" / ") { known[it] ?: it }.ifBlank { e.type }
            else -> if (e.type in referenceDamageTypes) "宝具ダメージ倍率（特殊形式: ${e.type}）" else e.type
        }
        val supported = e.type == "gainNp" || e.type in setOf("damageNp", "damageNpPierce", "damageNpIndividual", "damageNpAndOrCheckIndividuality") ||
            (e.type in setOf("addState", "addStateShort") && e.buffs.size == 1 && e.buffs[0] in known)
        val percent = if (supported) e.value?.div(if (e.type == "gainNp") 100.0 else 10.0) else null
        val review = e.type != "gainNp" || e.rate != 1000 || e.team != "player" || e.target !in targets ||
            e.conditions || e.extraFields.isNotEmpty() || e.buffs.isNotEmpty() || percent == null || percent !in 0.0..100.0 ||
            (e.turns != null && e.turns != 0) || (e.count != null && e.count != 0)
        return SkillEffectReference(label, percent, e.turns, e.target, review)
    }
}
