package io.github.fate_grand_automata.ui.planner
import io.github.fate_grand_automata.imaging.CaptureFreshness
import io.github.fate_grand_automata.scripts.modules.ResourceSafety
import io.github.fate_grand_automata.scripts.enums.RefillResourceEnum
import kotlin.test.*
class CaptureAndResourceSafetyTest {
    @Test fun frameExpiry(){
        val s=CaptureFreshness(30000)
        assertFalse(s.canReuse(1));s.received(100)
        assertTrue(s.canReuse(30100));assertFalse(s.canReuse(30101))
        assertFalse(s.canReuse(99));s.received(30102);assertTrue(s.canReuse(30102))
    }
    @Test fun premiumCurrencyBlocked(){
        assertTrue(ResourceSafety.allowsRefill(emptyList()))
        assertTrue(ResourceSafety.allowsRefill(listOf(RefillResourceEnum.Gold)))
        assertFalse(ResourceSafety.allowsRefill(listOf(RefillResourceEnum.Gold,RefillResourceEnum.SQ)))
    }
}
