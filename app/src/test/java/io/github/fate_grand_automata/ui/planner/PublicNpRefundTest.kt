package io.github.fate_grand_automata.ui.planner
import org.json.JSONObject
import kotlin.test.*
class PublicNpRefundTest{
    @Test fun noUnknownRateOrDeadEnemyRefund(){
        val r=PublicNpRefund(NpCard.ARTS,50,4)
        assertEquals(6,r.percent(listOf(1.0,null,1.2),listOf(100,100,0),0.0,0.0))
        assertEquals(13,r.percent(listOf(1.0),listOf(100),50.0,50.0))
        assertEquals(0,r.copy(card=NpCard.BUSTER).percent(listOf(1.0),listOf(100),50.0,50.0))
    }
    @Test fun actualNpFieldSchema(){
        val np=JSONObject("""{"npGain":{"np":[86,86,86,86,86]},"npDistribution":[16,33,51]}""")
        assertEquals(PublicNpRefund(NpCard.ARTS,86,3),PublicNpRefund.from(np,NpCard.ARTS,5))
        np.put("npDistribution",org.json.JSONArray("[16,33]"))
        assertNull(PublicNpRefund.from(np,NpCard.ARTS,1))
    }
    @Test fun refundMakesThreeTurnsPossible(){
        val q=QuestWaves("Q",List(3){listOf(100,100,100)})
        val d=List(3){listOf(100,100,100)}
        val skills=listOf(TimedCarrySkill("S1",40,emptyList()),TimedCarrySkill("S2",40,emptyList()))
        val r=PublicNpRefund(NpCard.ARTS,100,7)
        assertNull(TimedCarryPlanner.search(q,d,100,skills).sequence)
        val p=TimedCarryPlanner.search(q,d,100,skills,refund=r,enemyRates=List(3){listOf(1.0,1.0,1.0)})
        assertEquals(3,p.sequence?.turns?.size)
        assertEquals(63,p.sequence?.turns?.first()?.refund)
    }
    @Test fun publicEnemyRateIsFromServerModNotClass(){
        val enemy="""{"hp":100,"name":"Door","svt":{"className":"caster","attribute":"sky"},"serverMod":{"tdRate":1200,"tdAttackRate":800},"traits":[{"id":200}]}"""
        val stages=(1..3).joinToString(","){"""{"wave":$it,"enemies":[$enemy]}"""}
        val q=AtlasImport.quest("""{"name":"Q","id":1,"phase":1,"stages":[$stages]}""")
        assertEquals(listOf(1.2,1.2,1.2),q.enemies.map{it.npRate})
        val unknown=enemy.replace("\"tdRate\":1200,","")
        val missing=(1..3).joinToString(","){"""{"wave":$it,"enemies":[$unknown]}"""}
        assertTrue(AtlasImport.quest("""{"name":"Q","id":1,"phase":1,"stages":[$missing]}""").enemies.all{it.npRate==null})
    }
    @Test fun enemyReferenceRoundTrip(){
        val a=listOf(AtlasImport.EnemyReference(1,"A",100,"caster","earth",listOf(1,2),1.2))
        assertEquals(a,EnemyReferenceText.decode(EnemyReferenceText.encode(a)))
        assertNull(EnemyReferenceText.decode("""[{"wave":1,"name":"A","hp":100}]""").single().npRate)
    }
}
