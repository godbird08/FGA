package io.github.fate_grand_automata.ui.planner

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BondPlanningTest {
    @Test fun excludesFrontAndUsedCopies(){
        val result=BondPlanning.rear(setOf("A"),mapOf("CE" to 1),listOf(BondMember("A",1,100),BondMember("B",4,80),BondMember("C",4,60)),listOf(BondEquipment("CE",5,10,2)),13)!!
        assertEquals(setOf("B","C"),result.members.map{it.name}.toSet())
        assertEquals(1,result.equipment.size)
        assertEquals(13,result.cost)
    }
    @Test fun honorsCostAndPriority(){
        val m=listOf(BondMember("A",10,100),BondMember("B",4,40),BondMember("C",4,30))
        assertNull(BondPlanning.rear(emptySet(),emptyMap(),m,emptyList(),7))
        val result=BondPlanning.rear(emptySet(),emptyMap(),m,listOf(BondEquipment("CE",2,5,2)),12)!!
        assertEquals(70,result.priority)
        assertEquals(10,result.bonus)
        assertTrue(result.cost<=12)
    }
}
