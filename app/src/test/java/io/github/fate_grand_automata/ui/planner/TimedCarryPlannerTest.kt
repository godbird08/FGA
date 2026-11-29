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
    @Test fun naturalCooldownAllowsReuseOnlyWhenReady(){
        val q=QuestWaves("Q",listOf(listOf(300),listOf(100),listOf(200)))
        val damage=List(3){listOf(100)}
        val sk=listOf(TimedCarrySkill("S1",100,emptyList(),cooldown=5),TimedCarrySkill("S2",100,emptyList()),TimedCarrySkill("S3",100,emptyList()),TimedCarrySkill("S4",100,emptyList()))
        assertNull(TimedCarryPlanner.search(q,damage,100,sk).sequence)
        val p=TimedCarryPlanner.search(q,damage,100,sk+TimedCarrySkill("S5",100,emptyList())).sequence
        assertEquals(6,p?.turns?.size)
        val r=TimedCarryPlanner.search(q,damage,100,sk.mapIndexed{i,s->if(i==0)s.copy(cooldown=4)else s}+TimedCarrySkill("S5",0,listOf(BasicBuff(1,"self","upDropnp",10.0,1)))).sequence
        assertEquals(6,r?.turns?.size)
    }
    @Test fun cardBuffMatchesOnlyItsColor(){
        val d=List(3){listOf(80)}
        val skills=listOf(TimedCarrySkill("S1",100,emptyList()),TimedCarrySkill("S2",100,emptyList()),TimedCarrySkill("S3",0,listOf(BasicBuff(3,"self","cardArts",30.0,3))))
        assertNotNull(TimedCarryPlanner.search(q,d,100,skills,card=NpCard.ARTS).sequence)
        assertNull(TimedCarryPlanner.search(q,d,100,skills,card=NpCard.QUICK).sequence)
    }
    @Test fun parserRejectsConditional(){
        val raw="""{"skills":[{"id":1,"num":1,"functions":[{"funcType":"addStateShort","funcTargetTeam":"playerAndEnemy","funcTargetType":"self","buffs":[{"type":"upAtk","tvals":[],"vals":[{"id":3004,"name":"buffPositiveEffect"},{"id":3027,"name":"buffAtkUp"}]}],"svals":[{"Rate":1000,"Value":300,"Turn":3,"Count":-1}]}]}]}"""
        val a=OwnedAttacker("A",1,1,"1/1/1",0,0,0,List(3){null})
        assertEquals(30.0,BasicBuffReference.inspect(a,org.json.JSONObject(raw)).single().percent)

        assertTrue(BasicBuffReference.inspect(a,org.json.JSONObject(raw.replace("\"tvals\":[]","\"tvals\":[1]"))).isEmpty())
        val x=org.json.JSONObject(raw)
        val fs=x.getJSONArray("skills").getJSONObject(0).getJSONArray("functions")
        val buff=fs.getJSONObject(0).getJSONArray("buffs").getJSONObject(0)
        buff.put("script",org.json.JSONObject("""{"ProgressSelfTurn":1}"""))
        assertEquals(30.0,BasicBuffReference.inspect(a,x).single().percent)
        buff.getJSONObject("script").put("UnknownCondition",1)
        assertTrue(BasicBuffReference.inspect(a,x).isEmpty())
        buff.put("script",org.json.JSONObject("""{"ProgressSelfTurn":1}"""))
        fs.put(org.json.JSONObject("""{"funcType":"addState","funcTargetType":"self","funcTargetTeam":"playerAndEnemy","buffs":[{"type":"donotNoble"}]}"""))
        assertTrue(BasicBuffReference.inspect(a,x).isEmpty())
    }
}
