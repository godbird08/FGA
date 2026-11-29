package io.github.fate_grand_automata.ui.planner

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertTrue

class AtlasChargeReferenceTest {
    private val fixture = """{"id":1,"name":"架空","skills":[
      {"id":11,"num":1,"functions":[{"funcType":"gainNp","funcTargetType":"self","funcTargetTeam":"player","svals":[{"Rate":1000,"Value":2000},{"Rate":1000,"Value":3000}]}]},
      {"id":99,"num":1,"functions":[]},
      {"id":12,"num":2,"functions":[{"funcType":"gainNp","funcTargetType":"ptAll","funcTargetTeam":"player","svals":[{"Rate":1000,"Value":2000}]}]},
      {"id":13,"num":3,"functions":[{"funcType":"gainNp","funcTargetType":"ptOne","funcTargetTeam":"player","svals":[{"Rate":1000,"Value":5000}]}]}
    ]}"""
    @Test fun selectVersionsAndChargeTypes() {
        val r=AtlasChargeReference.inspect(fixture,listOf(2,1,1),listOf(11L,12L,13L))
        assertEquals(30,r.self)
        assertEquals(20,r.party)
        assertEquals(50,r.target)
        assertTrue(r.omitted.isEmpty())
        assertEquals(0,AtlasChargeReference.inspect(fixture,listOf(1,1,1),listOf(99L,12L,13L)).self)
        assertFails { AtlasChargeReference.inspect(fixture,listOf(1,1,1),listOf(12L,11L,13L)) }
    }
    @Test fun transferRequiresMatchingNameAndLevels() {
        val ref=AtlasChargeReference.inspect(fixture,listOf(2,1,1),listOf(11L,12L,13L))
        assertTrue(ref.canTransfer)
        val input="架空|90|1|2/1/1|?|10|?|10|20|30\n別人|90|1|1/1/1|0|0|0|1|2|3"
        val result=PlannerText.roster(PlannerText.applyChargeReference(input,ref))
        assertEquals(30,result[0].self)
        assertEquals(10,result[0].append)
        assertEquals(50,result[0].target)
        assertEquals(20,result[0].party)
        assertTrue(result.all { it.lowerDamage.all { x -> x == null } })
        assertFails { PlannerText.applyChargeReference(input.replace("2/1/1","1/1/1"),ref) }
        assertFails { PlannerText.applyChargeReference(input.replace("架空","違う"),ref) }
    }
    @Test fun enemyChargeBarIsNotPlayerNp(){
        val root=org.json.JSONObject(fixture)
        val fs=root.getJSONArray("skills").getJSONObject(0).getJSONArray("functions")
        fs.put(org.json.JSONObject("""{"funcType":"hastenNpturn","funcTargetType":"self","funcTargetTeam":"enemy","svals":[{"Rate":1000,"Value":2}]}"""))
        val r=AtlasChargeReference.inspect(root.toString(),listOf(2,1,1),listOf(11L,12L,13L))
        assertEquals(30,r.self)
        assertTrue(r.canTransfer)
        fs.put(org.json.JSONObject("""{"funcType":"hastenNpturn","funcTargetType":"self","funcTargetTeam":"player","svals":[{"Rate":1000,"Value":2}]}"""))
        assertTrue(!AtlasChargeReference.inspect(root.toString(),listOf(2,1,1),listOf(11L,12L,13L)).canTransfer)
    }
    @Test fun partyExceptSelfIsNotTransferredAsPartyWide(){
        val root=org.json.JSONObject(fixture)
        val f=root.getJSONArray("skills").getJSONObject(2).getJSONArray("functions").getJSONObject(0)
        f.put("funcTargetType","ptOther")
        val ref=AtlasChargeReference.inspect(root.toString(),listOf(2,1,1),listOf(11L,12L,13L))
        assertEquals(20,ref.other)
        assertEquals(0,ref.party)
        assertTrue(ref.canPlan)
        assertTrue(!ref.canTransfer)
    }
    @Test fun uncertainEffectsAreNotCounted() {
        val r=AtlasChargeReference.inspect(fixture.replace("\"Rate\":1000","\"Rate\":500"),listOf(2,1,1),listOf(11L,12L,13L))
        assertEquals(0,r.self)
        assertEquals(0,r.party)
        assertEquals(0,r.target)
        assertEquals(3,r.omitted.size)
        assertTrue(!r.canTransfer)
    }
}
