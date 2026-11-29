package io.github.fate_grand_automata.ui.planner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFails
class EventDamageMatrixTest {
    private val a=listOf("A","B","C").map{OwnedAttacker(it,90,1,"10/10/10",100,0,0,List(3){50},0)}
    private val c=listOf(OwnedCe("特効",0,3),OwnedCe("通常",0,3))
    private val q=QuestWaves("event",List(3){listOf(100,10)})
    @Test fun exactEnemyCoverageAndEquip(){
        val raw="A|特効|1|120,10\nB|特効|2|100,15\nC|特効|3|100,10"
        val matrix=EventDamageMatrix.parse(raw,a,c,q)
        assertEquals(100,matrix[EquipDamageKey("A","特効",1)])
        val r=PartySearch.search(a,c,q,damageByEquip=matrix)
        assertTrue(r.options.isNotEmpty())
        assertTrue(r.options.all{it.ces.all{ce->ce.name=="特効"}})
        assertTrue(PartySearch.search(a,c,q).options.isEmpty())
        assertTrue(PartySearch.search(a,c,q,damageByEquip=matrix,frontCost={_,_->false}).options.isEmpty())
    }
    @Test fun weakerEnemyStillMustDie(){
        val m=EventDamageMatrix.parse("A|特効|1|300,9",a,c,q)
        assertEquals(99,m[EquipDamageKey("A","特効",1)])
        assertFails{EventDamageMatrix.parse("A|特効|1|300",a,c,q)}
    }
}
