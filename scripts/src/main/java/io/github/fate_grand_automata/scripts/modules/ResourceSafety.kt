package io.github.fate_grand_automata.scripts.modules
import io.github.fate_grand_automata.scripts.enums.RefillResourceEnum
object ResourceSafety {
    /** Never initiate premium-currency AP refill, including a mixed fallback list. */
    fun allowsRefill(resources:Iterable<RefillResourceEnum>):Boolean = RefillResourceEnum.SQ !in resources
}
