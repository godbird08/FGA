package io.github.fate_grand_automata.ui.planner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails

class SlotPlanTest {
    private val plan=SlotPlan("test",listOf("A","B","C","D","E").map{SlotMember(it,"CE")}+SlotMember("Support","",true),1,100,"",0,10,listOf("A → B"),1)
    @Test fun roundTrip(){assertEquals(plan,SlotPlanCodec.decode(SlotPlanCodec.encode(plan)));assertEquals(9,plan.checklist(15).size)}
    @Test fun invalidSlotOrParty(){assertFails{plan.checklist(0)};assertEquals(true,plan.copy(members=plan.members.reversed()).members.first().support);assertFails{plan.copy(members=plan.members.map{it.copy(support=false)})};assertFails{plan.copy(members=plan.members.toMutableList().also{it[1]=it[0]})}}
}
