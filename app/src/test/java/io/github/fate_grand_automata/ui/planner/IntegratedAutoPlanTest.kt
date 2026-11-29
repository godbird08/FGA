package io.github.fate_grand_automata.ui.planner
import org.json.JSONObject
import kotlin.test.*
class IntegratedAutoPlanTest{
    private fun sv(name:String,id:Int)=JSONObject("""{"id":$id,"name":"$name","className":"saber","attribute":"man","cost":3,"atkBase":1000,"atkGrowth":[1000],"skills":[{"id":11,"num":1,"functions":[{"funcType":"gainNp","funcTargetType":"self","funcTargetTeam":"player","svals":[{"Rate":1000,"Value":10000}]}]},{"id":12,"num":2,"functions":[]},{"id":13,"num":3,"functions":[]}],"noblePhantasms":[{"id":14,"card":"buster","functions":[{"funcType":"damageNp","funcTargetType":"enemyAll","funcTargetTeam":"playerAndEnemy","svals":[{"Rate":1000,"Value":6000}]}]}]}""")
    @Test fun integratedFromOwnedToSlotAndSteps(){
        val names=listOf("A","B","C","D","E")
        val roster=names.map{OwnedAttacker(it,1,1,"1/1/1",null,0,null,List(3){null})}
        val ce=listOf(OwnedCe("CE",0,3,CeDetails(cost=1,atk=0)))
        val q=QuestWaves("Q",List(3){listOf(100)})
        val enemies=(1..3).map{AtlasImport.EnemyReference(it,"E",100,"lancer","man",null)}
        val cat=IntegratedAutoPlan.Catalog(names.mapIndexed{i,n->sv(n,i+1)},emptyList(),1)
        val r=IntegratedAutoPlan.search(roster,ce,q,enemies,cat,30,emptyList(),emptyList())
        assertTrue(r.candidates.isNotEmpty())
        val plan=r.candidates.first().plan
        assertEquals(6,plan.members.size);assertEquals(6,plan.steps.size)
        assertEquals(plan,SlotPlanCodec.decode(SlotPlanCodec.encode(plan)))
        assertEquals(2.0,IntegratedAutoPlan.affinity("saber","lancer"))
        assertEquals(0.5,IntegratedAutoPlan.affinity("saber","archer"))
        assertFails{IntegratedAutoPlan.reference(roster.first(),sv("wrong",1))}
    }
}
