package io.github.fate_grand_automata.ui.planner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertFails

class InventoryUpdateTest {
    private val roster="A|90|1|9/9/6|30|20|0|300|300|300|0\nB|80|2|10/10/10|50|0|0|100|100|100|0"
    private val ce="CE通常|50|2\nCE凸|60|1"
    @Test fun partialUpdateKeepsOtherFields(){
        val d=InventoryUpdate.preview(roster,ce,"A|?|2|?/10/?|?","CE通常|?|3")
        val a=PlannerText.roster(d.roster).first()
        assertEquals(90,a.level);assertEquals(2,a.np);assertEquals("9/10/6",a.skills);assertEquals(20,a.append)
        assertNull(a.self);assertNull(a.target);assertNull(a.party)
        assertEquals(listOf(null,null,null),PlannerText.roster(d.roster).last().lowerDamage)
        assertEquals(3,PlannerText.ce(d.ce).first().count);assertEquals(1,PlannerText.ce(d.ce).last().count)
        assertEquals(2,d.changes.size)
    }
    @Test fun noChangeRetainsDamage(){
        assertEquals(roster,InventoryUpdate.preview(roster,ce,"A|?|?|?|?","").roster)
    }
    @Test fun newDataRequiresKnownFields(){
        assertFails{InventoryUpdate.preview(roster,ce,"C|?|1|?|?","")}
        assertFails{InventoryUpdate.preview(roster,ce,"","new|?|1")}
        val public=InventoryUpdate.preview(roster,ce,"","new|?|1|9400340,?,4,20,?,?")
        assertEquals(0,PlannerText.ce(public.ce).last().initial)
        assertEquals(9400340L,PlannerText.ce(public.ce).last().details.id)
    }
}
