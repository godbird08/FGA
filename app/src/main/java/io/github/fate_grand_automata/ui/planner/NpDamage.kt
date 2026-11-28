package io.github.fate_grand_automata.ui.planner

import kotlin.math.floor

/** Offline estimate for an ordinary damaging NP against one enemy. All modifiers are explicit;
 * does not infer traits, skill timing, caps, immunities, hit rounding, or enemy gimmicks. */
enum class NpCard(val factor: Double) { QUICK(0.8), ARTS(1.0), BUSTER(1.5) }
data class DamageInput(
    val atk: Int, val npPercent: Double, val card: NpCard,
    val classAtk: Double, val affinity: Double, val attribute: Double,
    val cardBuff: Double, val attackBuff: Double, val defenseBuff: Double,
    val npBuff: Double, val powerBuff: Double, val specialDefense: Double,
    val npSpecialMultiplier: Double, val flatDamage: Int, val hp: Int
) {
    init {
        require(atk in 1..100_000 && hp in 1..100_000_000 && flatDamage in -1_000_000..1_000_000)
        require(npPercent.isFinite() && npPercent in 0.0..10_000.0)
        require(classAtk.isFinite() && classAtk in 0.1..2.0)
        require(affinity.isFinite() && affinity in 0.0..5.0)
        require(attribute.isFinite() && attribute in 0.1..2.0)
        require(npSpecialMultiplier.isFinite() && npSpecialMultiplier in 1.0..10.0)
        require(listOf(cardBuff,attackBuff,defenseBuff,npBuff,powerBuff,specialDefense).all { it.isFinite() && it in -1000.0..1000.0 })
    }
}
data class DamageEstimate(val low: Long, val nominal: Long, val high: Long, val hp: Int) {
    val estimatedMargin get() = low - hp
}
object NpDamage {
    fun calculate(x: DamageInput): DamageEstimate {
        val base = x.atk * (x.npPercent / 100.0) * x.card.factor *
            (1 + x.cardBuff / 100).coerceAtLeast(0.0) * x.classAtk * x.affinity * x.attribute * 0.23 *
            (1 + (x.attackBuff - x.defenseBuff) / 100).coerceAtLeast(0.0) *
            (1 - x.specialDefense / 100).coerceAtLeast(0.0) *
            (1 + (x.npBuff + x.powerBuff) / 100).coerceAtLeast(0.0) * x.npSpecialMultiplier
        fun damage(random: Double): Long = floor((base * random + x.flatDamage).coerceAtLeast(0.0)).toLong()
        return DamageEstimate(damage(0.900),damage(1.000),damage(1.099),x.hp)
    }
}
