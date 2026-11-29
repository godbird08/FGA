package io.github.fate_grand_automata.ui.planner

/** Offline arithmetic only. Assumes three distinct attackers, one NP each, no swap/refund. */
data class NpInput(val name: String, val initial: Int, val self: Int, val append: Int, val target: Int, val party: Int = 0,val other:Int=0) {
    init {
        require(name.isNotBlank())
        require(listOf(initial, self, append, target, party,other).all { it in 0..100 })
    }
}
data class NpCheckResult(val totals: List<Int>, val targets: List<Int?>) {
    val feasible: Boolean get() = totals.all { it >= 100 }
}
object NpCheck {
    fun calculate(inputs: List<NpInput>): NpCheckResult {
        require(inputs.size == 3 && inputs.map { it.name.trim() }.distinct().size == 3)
        val partyCharge = inputs.sumOf { it.party }
        val otherCharge=inputs.sumOf{it.other}
        val totals = inputs.map { it.initial + it.self + it.append + partyCharge + otherCharge-it.other }.toMutableList()
        val targets = MutableList<Int?>(3) { null }
        var best: NpCheckResult? = null
        var bestScore = Int.MIN_VALUE
        fun visit(i: Int) {
            if (i == inputs.size) {
                val score = totals.count { it >= 100 } * 1000 + totals.sumOf { minOf(it, 100) }
                if (score > bestScore) {
                    bestScore = score
                    best = NpCheckResult(totals.toList(), targets.toList())
                }
                return
            }
            val charge = inputs[i].target
            if (charge == 0) { visit(i + 1); return }
            for (j in totals.indices) {
                targets[i] = j
                totals[j] += charge
                visit(i + 1)
                totals[j] -= charge
            }
            targets[i] = null
        }
        visit(0)
        return checkNotNull(best)
    }
}
