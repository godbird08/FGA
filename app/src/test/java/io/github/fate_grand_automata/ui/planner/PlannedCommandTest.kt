package io.github.fate_grand_automata.ui.planner

import io.github.fate_grand_automata.scripts.models.AutoSkillCommand
import io.github.fate_grand_automata.scripts.models.AutoSkillAction
import io.github.fate_grand_automata.scripts.models.ServantTarget
import kotlin.test.*

class PlannedCommandTest {
    @Test fun encodesPositionsTargetsAndTurns(){
        val turns=listOf(PlannedTurn(1,listOf(PlannedSkill(1,2,0)),0),
            PlannedTurn(1,listOf(PlannedSkill(0,3)),0),PlannedTurn(2,emptyList(),1),PlannedTurn(3,emptyList(),2))
        val cmd=PlannedCommand.encode(turns)
        assertEquals("e14,c4,#,5,#,6",cmd)
        val parsed=AutoSkillCommand.parse(cmd)
        assertEquals(listOf(2,1,1),parsed.stages.map{it.size})
        val action=parsed.stages[0][0][0] as AutoSkillAction.ServantSkill
        assertEquals(listOf(ServantTarget.A),action.targets)
        assertTrue(PlannedCommand.isValid(cmd))
    }
    @Test fun masterSkillUsesExistingCommandFormat(){
        val cmd=PlannedCommand.encode(listOf(PlannedTurn(1,listOf(PlannedSkill(3,2,0)),0),PlannedTurn(2,emptyList(),0),PlannedTurn(3,emptyList(),0)))
        assertEquals("k14,#,4,#,4",cmd)
        val a=AutoSkillCommand.parse(cmd).stages[0][0][0] as AutoSkillAction.MasterSkill
        assertEquals(ServantTarget.A,a.target)
    }
    @Test fun acceptsRepeatedActionsAcrossTurns(){
        assertTrue(PlannedCommand.isValid("a4,#,5,#,a6"))
    }
    @Test fun rejectsInvalidOrRepeatedActions(){
        for(cmd in listOf("","aa4,#,5,#,6","o14,#,5,#,6","4,#,5","4,#,5,#,jj6","45,#,5,#,6"))
            assertFalse(PlannedCommand.isValid(cmd),cmd)
    }
}
