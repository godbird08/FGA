package io.github.fate_grand_automata.ui.planner
import kotlin.test.Test
import kotlin.test.assertEquals

class EventEfficiencyTest {
    @Test fun rewardCanOutweighTurns(){
        val fast=EventRun("3T",3,60.0,40,20.0,5.0,1)
        val rich=EventRun("4T",4,75.0,40,20.0,5.0,4)
        assertEquals(40.0,rich.perRun)
        assertEquals(rich,EventEfficiency.rank(listOf(fast,rich),true).first())
    }
    @Test fun eventRearRespectsCopiesAndCost(){
        val members=listOf(BondMember("A",4,10),BondMember("B",4,20))
        val e=listOf(BondEquipment("bond",3,20,2),BondEquipment("event",3,0,2,2))
        val r=BondPlanning.rear(emptySet(),mapOf("event" to 1),members,e,14,preferEvent=true)!!
        assertEquals(2,r.eventDrop)
        assertEquals(20,r.bonus)
        assertEquals(14,r.cost)
    }
}
