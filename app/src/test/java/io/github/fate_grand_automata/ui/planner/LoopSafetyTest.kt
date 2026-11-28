package io.github.fate_grand_automata.ui.planner

import io.github.fate_grand_automata.scripts.modules.LoopSafety
import kotlin.test.*

class LoopSafetyTest {
    @Test fun boundedAndReset(){
        val s=LoopSafety()
        repeat(3){assertTrue(s.allowRetry())}
        assertFalse(s.allowRetry())
        assertFalse(s.allowRetry())
        s.recognizedOtherScreen()
        assertTrue(s.allowRetry())
        assertFalse(LoopSafety(0).allowRetry())
        assertFails { LoopSafety(-1) }
    }
}
