package io.github.fate_grand_automata.ui.planner
import org.json.JSONObject
import kotlin.test.*
class IntegratedAutoPlanTest{
    private fun sv(name:String,id:Int)=JSONObject("""{"id":$id,"name":"$name","className":"saber","attribute":"man","cost":3,"atkBase":1000,"atkGrowth":[1000],"skills":[{"id":11,"num":1,"functions":[{"funcType":"gainNp","funcTargetType":"self","funcTargetTeam":"player","svals":[{"Rate":1000,"Value":10000}]}]},{"id":12,"num":2,"functions":[]},{"id":13,"num":3,"functions":[]}],"noblePhantasms":[{"id":14,"card":"buster","functions":[{"funcType":"damageNp","funcTargetType":"enemyAll","funcTargetTeam":"playerAndEnemy","svals":[{"Rate":1000,"Value":6000}]}]}]}""")
    @Test fun traitMultiplierAndPartialSkills(){
        val a=OwnedAttacker("A",1,1,"1/1/1",null,0,null,List(3){null})
        val x=sv("A",1)
        val np=x.getJSONArray("noblePhantasms").getJSONObject(0).getJSONArray("functions").getJSONObject(0)
        np.put("funcType","damageNpIndividual")
        np.getJSONArray("svals").getJSONObject(0).put("Target",2002).put("Correction",1500)
        x.getJSONArray("skills").getJSONObject(1).getJSONArray("functions").put(JSONObject("""{"funcType":"lossNp","funcTargetType":"self","funcTargetTeam":"player"}"""))
        val ref=IntegratedAutoPlan.reference(a,x)
        assertEquals(setOf(1,3),ref.charge.usableSlots)
        assertEquals(100,ref.charge.self)
        assertEquals(2002,ref.specialTrait)
        val ce=OwnedCe("CE",0,1,CeDetails(cost=1,atk=0))
        val base=AtlasImport.EnemyReference(1,"E",100,"lancer","man",null)
        val ordinary=IntegratedAutoPlan.damage(ref,ce,listOf(base))!!.single()
        val special=IntegratedAutoPlan.damage(ref,ce,listOf(base.copy(traits=listOf(2002))))!!.single()
        assertTrue(special>=ordinary*1.49)
    }
    @Test fun acceptsAtlasNumericAndNamedNpCards(){
        val a=OwnedAttacker("A",1,1,"1/1/1",null,0,null,List(3){null})
        for((id,card) in listOf(1 to NpCard.ARTS,2 to NpCard.BUSTER,3 to NpCard.QUICK)){
            val x=sv("A",1)
            val np=x.getJSONArray("noblePhantasms").getJSONObject(0)
            for(raw in listOf<Any>(id,id.toString(),card.name.lowercase())){
                np.put("card",raw)
                assertEquals(card,IntegratedAutoPlan.reference(a,x).card)
            }
        }
        val x=sv("A",1)
        x.getJSONArray("noblePhantasms").getJSONObject(0).put("card",4)
        assertFails{IntegratedAutoPlan.reference(a,x)}
    }
    @Test fun singleTargetOnlyClearsSingleEnemyWave(){
        val a=OwnedAttacker("A",1,1,"1/1/1",null,0,null,List(3){null})
        val x=sv("A",1)
        x.getJSONArray("noblePhantasms").getJSONObject(0).getJSONArray("functions").getJSONObject(0).put("funcTargetType","enemy")
        val r=IntegratedAutoPlan.reference(a,x)
        assertTrue(r.singleTarget)
        val ce=OwnedCe("CE",0,1,CeDetails(cost=1,atk=0))
        val e=AtlasImport.EnemyReference(1,"E",100,"lancer","man",null)
        assertNotNull(IntegratedAutoPlan.damage(r,ce,listOf(e)))
        assertNull(IntegratedAutoPlan.damage(r,ce,listOf(e,e)))
    }
    @Test fun publicClassMatrixAllowsExtraClassesAndRejectsUnknown(){
        val a=OwnedAttacker("A",1,1,"1/1/1",null,0,null,List(3){null})
        val matrix=IntegratedAutoPlan.ClassReference(mapOf("alterEgo" to 1000),mapOf("alterEgo" to mapOf("caster" to 1500)))
        val x=sv("A",1).put("className","alterEgo")
        val r=IntegratedAutoPlan.reference(a,x,matrix)
        assertEquals(1.5,matrix.affinity("alterEgo","caster"))
        assertNull(matrix.affinity("alterEgo","unknown"))
        val ce=OwnedCe("CE",0,1,CeDetails(cost=1,atk=0))
        assertNotNull(IntegratedAutoPlan.damage(r,ce,listOf(AtlasImport.EnemyReference(1,"E",100,"caster","man",null))))
        assertNull(IntegratedAutoPlan.damage(r,ce,listOf(AtlasImport.EnemyReference(1,"E",100,"unknown","man",null))))
        assertFails{IntegratedAutoPlan.reference(a,x)}
    }
    @Test fun borrowedFrontSupportUsesNoOwnedCostOrCe(){
        val names=listOf("A","B","C","D","E")
        val roster=names.map{OwnedAttacker(it,1,1,"1/1/1",null,0,null,List(3){null})}
        val catalog=names.mapIndexed{i,n->sv(n,i+1)}
        val friend=sv("B",2)
        val own=friend.getJSONArray("skills").getJSONObject(0).getJSONArray("functions").getJSONObject(0)
        own.put("funcTargetType","ptOne")
        val ce=listOf(OwnedCe("CE",100,1,CeDetails(cost=1,atk=0)))
        val q=QuestWaves("Q",List(3){listOf(100)})
        val enemies=(1..3).map{AtlasImport.EnemyReference(it,"E",100,"lancer","man",null)}
        val cat=IntegratedAutoPlan.Catalog(catalog.map{if(it.optLong("id")==2L)friend else it},emptyList(),1)
        val spec=FriendSupportSpec(2,"B",listOf(1,1,1),listOf(11L,12L,13L),"external CE")
        assertEquals(spec,FriendSupportSpec.decode(spec.encode()))
        val r=IntegratedAutoPlan.search(roster,ce,q,enemies,cat,16,emptyList(),emptyList(),friends=listOf(spec))
        val plan=r.candidates.first{it.plan.members.take(3).any{m->m.support}}.plan
        assertEquals(16,plan.cost)
        assertEquals("external CE",plan.members.single{it.support}.ce)
        assertEquals(1,plan.members.count{it.ce=="CE"})
        assertTrue(PlannedCommand.isValid(plan.command))
        assertEquals(plan,SlotPlanCodec.decode(SlotPlanCodec.encode(plan)))
    }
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
        assertTrue(PlannedCommand.isValid(plan.command))
        assertEquals(plan,SlotPlanCodec.decode(SlotPlanCodec.encode(plan)))
        assertEquals(2.0,IntegratedAutoPlan.affinity("saber","lancer"))
        assertEquals(0.5,IntegratedAutoPlan.affinity("saber","archer"))
        assertFails{IntegratedAutoPlan.reference(roster.first(),sv("wrong",1))}
    }
}
