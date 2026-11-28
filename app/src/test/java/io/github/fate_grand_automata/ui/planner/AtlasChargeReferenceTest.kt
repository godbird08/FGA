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
    @Test fun uncertainEffectsAreNotCounted() {
        val r=AtlasChargeReference.inspect(fixture.replace("\"Rate\":1000","\"Rate\":500"),listOf(2,1,1),listOf(11L,12L,13L))
        assertEquals(0,r.self)
        assertEquals(0,r.party)
        assertEquals(0,r.target)
        assertEquals(3,r.omitted.size)
    }
}
