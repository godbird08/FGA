package io.github.fate_grand_automata.ui.planner
import kotlin.test.*
class LargeInventorySearchTest{
    private val q=QuestWaves("Q",List(3){listOf(100)})
    @Test fun largerPoolAndBound(){
        val roster=(1..60).map{OwnedAttacker("A"+it,90,1,"10/10/10",100,0,0,List(3){200},0)}
        val ce=(1..40).map{OwnedCe("CE"+it,0,3)}
        val r=PartySearch.search(roster,ce,q,budget=500)
        assertTrue(r.options.isNotEmpty());assertTrue(r.truncated);assertEquals(500,r.examined)
        assertTrue(r.options.all{it.attackers.map{a->a.name}.distinct().size==3})
    }
    @Test fun removeSpentEquipment(){
        val r=InventoryUpdate.preview("A|90|1|10/10/10|0|0|0|?|?|?","X|50|1\nY|0|1","","X|?|0")
        assertEquals(listOf("Y"),PlannerText.ce(r.ce).map{it.name})
    }
}
