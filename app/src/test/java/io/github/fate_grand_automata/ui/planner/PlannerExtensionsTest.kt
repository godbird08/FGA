package io.github.fate_grand_automata.ui.planner

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFails

class PlannerExtensionsTest {
    @Test fun uniformLevels() {
        assertEquals(listOf(30,32,34,36,38,40,42,44,46,50),(1..10).map{ChaldeaUniform.attackUp(it)})
        assertFails{ChaldeaUniform.attackUp(0)}
    }
    @Test fun instantEnhancementAddsAttackBuff() {
        val x=DamageInput(10000,600.0,NpCard.BUSTER,1.0,1.5,1.0,0.0,20.0,0.0,0.0,0.0,0.0,1.0,0,20000)
        assertEquals(NpDamage.calculate(x.copy(attackBuff=70.0)),ChaldeaUniform.withInstantEnhancement(x,10))
    }
    @Test fun repeatWithOneSupportAndMasterBuff() {
        val a=listOf(RepeatActor("A",100,100,true),RepeatActor("B",0,100,false),RepeatActor("C",0,100,true))
        val q=QuestWaves("test",listOf(listOf(100,100),listOf(100,100),listOf(200)))
        val z=RepeatCell(0,0,null,null)
        val turns=listOf(listOf(RepeatCell(0,60,120,170),z,z),
            listOf(RepeatCell(40,50,120,170),z,z),listOf(RepeatCell(50,0,180,250),z,z))
        val p=RepeatNpPlanner.search(a,q,turns).single()
        assertEquals(listOf(0,0,0),p.attackers);assertEquals(2,p.masterWave)
        assertTrue(RepeatNpPlanner.search(a,q,turns.mapIndexed{i,w->if(i==1)listOf(w[0].copy(charge=39),z,z)else w}).isEmpty())
    }
    @Test fun singleTargetCannotClearSeveralEnemies() {
        val a=listOf(RepeatActor("A",100,100,false),RepeatActor("B",0,100,true),RepeatActor("C",0,100,true))
        val q=QuestWaves("test",List(3){listOf(100,100)})
        val z=RepeatCell(0,0,null,null)
        assertTrue(RepeatNpPlanner.search(a,q,List(3){listOf(RepeatCell(100,100,1000,2000),z,z)}).isEmpty())
    }
    @Test fun masterCannotBeUsedTwice() {
        val a=listOf(RepeatActor("A",100,100,true),RepeatActor("B",0,100,true),RepeatActor("C",0,100,true))
        val z=RepeatCell(0,0,null,null)
        assertTrue(RepeatNpPlanner.search(a,QuestWaves("test",List(3){listOf(100)}),
            List(3){listOf(RepeatCell(100,100,90,120),z,z)}).isEmpty())
    }
    @Test fun liveQuestSearchWhenEnabled() {
        if(System.getenv("FGA_ATLAS_FIXTURES")==null)return
        val hits=QuestLookup.search("宝物庫の扉を開け")
        assertTrue(hits.isNotEmpty(),"Public quest search returned no results")
        println("Search hits: "+hits.size+" / "+hits.take(30).joinToString("; "){ "${it.id}/${it.phase} ${it.name} ${it.afterClear}" })
        val current=QuestLookup.ranked(hits,"宝物庫の扉を開け",System.currentTimeMillis()/1000)
        val known=runCatching{QuestLookup.latestWithEnemies()}.getOrDefault(emptyList()).map{it.id to it.phase}.toSet()
        val eligible=(current.filter{(it.id to it.phase) in known}+current).distinctBy{it.id to it.phase}.take(12)
        val failures=mutableListOf<String>()
        val phase=eligible.firstNotNullOfOrNull{h->runCatching{
            val raw=QuestLookup.phaseRaw(h)
            val first=org.json.JSONObject(raw).getJSONArray("stages").getJSONObject(0).getJSONArray("enemies").getJSONObject(0)
            println("Public enemy keys: "+first.keys().asSequence().toList().sorted())
            println("Public enemy NP fields: "+listOf("tdRate","serverMod","enemyScript","enemyInfo","svt").joinToString(" | "){k->k+":"+(first.opt(k)?.toString()?:"null").take(1200)})
            QuestLookup.parsePhase(raw,h)
        }.onFailure{failures+="ID "+h.id+"/"+h.phase+": "+it.message}.getOrNull()}
        println("Phase attempts: "+failures.joinToString("; "))
        assertTrue(phase!=null,"No readable 3-Wave quest: "+failures.joinToString("; "))
        assertTrue(phase!!.enemies.isNotEmpty())
        assertTrue(phase.enemies.all{it.npRate!=null},"Public enemy NP rate missing")
        println("Parsed public enemy NP rates: "+phase.enemies.map{it.npRate})
    }
    @Test fun currentRepeatableFirst(){
        val old=QuestLookup.Hit(1,1,"A","","",40,"free","repeatLast",100)
        val live=old.copy(id=2,afterClear="resetInterval",closedAt=1000)
        assertEquals(live,QuestLookup.ranked(listOf(old,live),"A",500).first())
        assertTrue(QuestLookup.phaseUrl(1,1,"a&b").endsWith("?hash=a%26b"))
    }
    @Test fun queryAndPhaseIdentity() {
        assertTrue(QuestLookup.searchUrl("A&B").endsWith("A%26B"))
        assertFails{QuestLookup.searchUrl(" ")}
        val hits=QuestLookup.parseSearch("""[{"id":1,"phase":2,"name":"試験","consumeType":"ap","consume":40,"spotName":"場所"}]""")
        assertEquals(40,hits.single().ap)
        val raw="""{"id":1,"phase":2,"name":"試験","stages":[{"wave":1,"enemies":[{"hp":1}]},{"wave":2,"enemies":[{"hp":2}]},{"wave":3,"enemies":[{"hp":3}]}]}"""
        assertTrue(QuestLookup.parsePhase(raw,hits.single()).text.contains("ID:1 Phase:2"))
        assertFails{QuestLookup.parsePhase(raw,hits.single().copy(phase=1))}
    }
}
