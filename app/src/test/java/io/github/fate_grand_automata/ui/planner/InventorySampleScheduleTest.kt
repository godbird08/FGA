package io.github.fate_grand_automata.ui.planner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFails
class InventorySampleScheduleTest {
    @Test fun bounded(){
        assertEquals(listOf(0L),InventorySampleSchedule.positions(500))
        val p=InventorySampleSchedule.positions(1_800_000)
        assertEquals(120,p.size);assertEquals(0L,p.first());assertEquals(1_799_999L,p.last())
        assertTrue(p.zipWithNext().all{it.first<it.second})
        assertFails{InventorySampleSchedule.positions(1_800_001)}
    }
}
