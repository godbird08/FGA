package io.github.fate_grand_automata.ui.planner
import kotlin.test.*
class InventoryOcrCandidateTest{
    @Test fun exactAndLabelled(){
        val raw="モルガン\nＬｖ．９０／９０\n宝具Lv2\nスキルLv10/9/8"
        assertEquals("モルガン|90|2|10/9/8|?",InventoryOcrCandidate.servant(raw,listOf("モルガン","A"))?.patch())
        assertNull(InventoryOcrCandidate.servant(raw+"\nA",listOf("モルガン","A")))
        assertNull(InventoryOcrCandidate.servant("モルガン\n90\n10",listOf("モルガン")))
        assertNull(InventoryOcrCandidate.servant("モルガン\nLv90\nLv80",listOf("モルガン")))
    }
}
