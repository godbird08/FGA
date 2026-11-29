package io.github.fate_grand_automata.ui.planner
import kotlin.test.*
class InventoryDetailsTest{
    @Test fun legacyAndExtendedRoundTrip(){
        val a=PlannerText.roster("A|90|1|10/10/10|30|20|0|100|100|100|0|12,16,1000,1000,10,0/10/0/0/0,11/12/13,14").single()
        assertEquals(16,a.details.cost);assertEquals(1000,a.details.fouAtk)
        assertEquals(a,PlannerText.roster(PlannerText.formatRoster(a)).single())
        assertEquals(a.details,PlannerText.roster(PlannerText.clearDamage(PlannerText.formatRoster(a))).single().details)
        val c=PlannerText.ce("X|50|1|99,12,4,100,2000,0").single()
        assertEquals(4,c.details.lb);assertEquals(c,PlannerText.ce(PlannerText.formatCe(c)).single())
    }
    @Test fun partialAndInvalidate(){
        val a="A|90|1|10/10/10|30|20|0|100|100|100|0|12,16,1000,1000,10,0/10/0/0/0,11/12/13,14"
        val c="X|50|1|99,12,4,100,2000,0"
        val d=InventoryUpdate.preview(a,c,"A|?|?|?|?|?,?,?, ?,11,?/9/?/?/?,?/22/?,?","")
        val next=PlannerText.roster(d.roster).single()
        assertEquals(11,next.details.bond);assertEquals(16,next.details.cost)
        assertNull(next.append);assertNull(next.self);assertEquals(22L,next.details.skillIds[1])
        assertEquals(listOf(null,null,null),next.lowerDamage)
        val changed=InventoryUpdate.preview(a,c,"","X|?|?|?,?,3,?,?,?")
        assertEquals(3,PlannerText.ce(changed.ce).single().details.lb)
        assertEquals(0,PlannerText.ce(changed.ce).single().initial)
    }
}
