package io.github.fate_grand_automata.ui.planner
import kotlin.test.*
class CarrySequencePlannerTest{
    private val q=QuestWaves("Q",List(3){listOf(100)})
    @Test fun reserveChargeAcrossWaves(){
        val c=listOf(CarryCharge("A",100),CarryCharge("B",60),CarryCharge("C",40))
        val r=CarrySequencePlanner.search(q,List(3){listOf(100)},100,c)!!
        assertEquals(3,r.turns.size);assertEquals(3,r.turns.flatMap{it.charges}.distinct().size)
        assertNull(CarrySequencePlanner.search(q,List(3){listOf(100)},100,c.dropLast(1)))
    }
    @Test fun fourTurnsFromExtraNp(){
        val d=listOf(listOf(60),listOf(100),listOf(100))
        val c=(1..3).map{CarryCharge("S"+it,100)}
        val r=CarrySequencePlanner.search(q,d,100,c)!!
        assertEquals(listOf(1,1,2,3),r.turns.map{it.wave})
        assertNull(CarrySequencePlanner.search(q,d,100,c.take(2)))
        assertEquals(1.1,IntegratedAutoPlan.attribute("human","sky"))
    }
}
