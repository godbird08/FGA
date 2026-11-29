package io.github.fate_grand_automata.ui.planner
import kotlin.test.*
class TimedCarryPlannerTest{
    private val q=QuestWaves("Q",List(3){listOf(100)})
    @Test fun threeTurnBuffMustPersist(){
        val d=List(3){listOf(60)}
        val charge=listOf(TimedCarrySkill("S1",100,emptyList()),TimedCarrySkill("S2",100,emptyList()))
        val buff=TimedCarrySkill("S3",0,listOf(BasicBuff(3,"self","upAtk",100.0,3)))
        val r=TimedCarryPlanner.search(q,d,100,charge+buff)
        assertEquals(3,r.sequence?.turns?.size)
        val short=buff.copy(buffs=listOf(BasicBuff(3,"self","upAtk",100.0,1)))
        assertNull(TimedCarryPlanner.search(q,d,100,charge+short).sequence)
    }
    @Test fun parserRejectsConditional(){
        val raw="""{"skills":[{"id":1,"num":1,"functions":[{"funcType":"addState","funcTargetTeam":"playerAndEnemy","funcTargetType":"self","buffs":[{"type":"upAtk","tvals":[],"vals":[{"id":3004,"name":"buffPositiveEffect"},{"id":3027,"name":"buffAtkUp"}]}],"svals":[{"Rate":1000,"Value":300,"Turn":3,"Count":-1}]}]}]}"""
        val a=OwnedAttacker("A",1,1,"1/1/1",0,0,0,List(3){null})
        assertEquals(30.0,BasicBuffReference.inspect(a,org.json.JSONObject(raw)).single().percent)
        assertTrue(BasicBuffReference.inspect(a,org.json.JSONObject(raw.replace("\"tvals\":[]","\"tvals\":[1]"))).isEmpty())
    }
}
