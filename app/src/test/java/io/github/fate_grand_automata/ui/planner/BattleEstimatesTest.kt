package io.github.fate_grand_automata.ui.planner

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFails

class BattleEstimatesTest {
    @Test fun refundPerHit() {
        val x=RefundInput(NpCard.ARTS,0.5,0.0,0.0,listOf(RefundEnemy(3,1,1.0),RefundEnemy(3,0,0.8)))
        assertEquals(8.1,NpRefund.estimate(x).noOverkill,0.0001)
        assertEquals(8.85,NpRefund.estimate(x).withSpecifiedOverkill,0.0001)
        assertEquals(0.0,NpRefund.estimate(x.copy(card=NpCard.BUSTER)).noOverkill)
        assertFails{RefundEnemy(3,4,1.0)}
    }
    @Test fun ceComparison() {
        val x=DamageInput(10000,600.0,NpCard.BUSTER,1.0,1.5,1.0,0.0,0.0,0.0,0.0,0.0,0.0,1.0,0,20000)
        val r=CeDamageComparison.compare(x,listOf(CeDamageProfile("A",0,0.0,0.0,0.0,0.0),CeDamageProfile("B",1000,0.0,0.0,20.0,0.0)),10)
        assertEquals("B",r.first().name);assertTrue(r.first().enhanced.low>r.first().normal.low)
    }
    @Test fun questMetadataAndBackup() {
        val raw="""{"id":1,"phase":1,"name":"試験","stages":[{"wave":1,"enemies":[{"hp":10,"name":"敵","svt":{"className":"saber","attribute":"earth","traits":[{"id":100}]}}]},{"wave":2,"enemies":[{"hp":20}]},{"wave":3,"enemies":[{"hp":30}]}]}"""
        val p=AtlasImport.quest(raw)
        assertEquals("saber",p.enemies.first().clazz);assertEquals(listOf(100),p.enemies.first().traits)
        assertEquals(null,p.enemies[1].traits)
        assertTrue(EnemyReferenceText.encode(p.enemies).contains("earth"))
        val b=PlannerBundle("A|1|1|1/1/1|?|?|?|?|?|?\nB|1|1|1/1/1|?|?|?|?|?|?\nC|1|1|1/1/1|?|?|?|?|?|?","CE|0|3","試験\n10\n20\n30")
        assertEquals(b,PlannerBundleText.parse(PlannerBundleText.encode(b)))
    }
}
