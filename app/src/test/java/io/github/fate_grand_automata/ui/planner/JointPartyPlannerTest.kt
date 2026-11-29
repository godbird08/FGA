package io.github.fate_grand_automata.ui.planner
import kotlin.test.*
class JointPartyPlannerTest{
    @Test fun twoAttackersRetainIndividualNpAndChooseWave(){
        val q=QuestWaves("Q",List(3){listOf(100)})
        val a=JointPartyPlanner.Attacker("A",100,NpCard.BUSTER,listOf(listOf(150),listOf(150),null))
        val b=JointPartyPlanner.Attacker("B",100,NpCard.ARTS,listOf(null,null,listOf(150)))
        val skills=listOf(JointPartyPlanner.Skill(2,1,"support",listOf(ChargeEffect(1,1,"ptOne",100)),emptyList()))
        val result=JointPartyPlanner.search(q,listOf(a,b),skills,List(3){listOf(1.0)})
        val turns=assertNotNull(result.turns)
        assertEquals(listOf(0,0,1),turns.map{it.npActor})
        assertEquals(listOf(1,2,3),turns.map{it.wave})
        assertEquals(listOf(PlannedSkill(2,1,0)),turns.flatMap{it.actions})
        assertTrue(PlannedCommand.isValid(PlannedCommand.encode(turns.map{PlannedTurn(it.wave,it.actions,it.npActor)})))
    }
    @Test fun chargeToOtherDoesNotChargeActor(){
        val q=QuestWaves("Q",List(3){listOf(100)})
        val a=JointPartyPlanner.Attacker("A",100,NpCard.BUSTER,listOf(listOf(150),listOf(150),null))
        val b=JointPartyPlanner.Attacker("B",100,NpCard.BUSTER,listOf(null,null,listOf(150)))
        val skill=JointPartyPlanner.Skill(0,1,"A",listOf(ChargeEffect(1,1,"ptOther",100)),emptyList())
        assertNull(JointPartyPlanner.search(q,listOf(a,b),listOf(skill),List(3){listOf(null)}).turns)
    }
}
