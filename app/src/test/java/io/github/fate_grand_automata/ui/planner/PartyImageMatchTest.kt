package io.github.fate_grand_automata.ui.planner

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PartyImageMatchTest {
    @Test fun identicalAndAmbiguous() {
        val a=IntArray(PartyImageMatch.SIZE){0x112233}
        val b=IntArray(PartyImageMatch.SIZE){0xffffff}
        val r=PartyImageMatch.rank(a,mapOf("1" to a,"2" to b))
        assertEquals("1",PartyImageMatch.likely(r)?.name)
        assertEquals(0.0,r[0].distance)
        assertNull(PartyImageMatch.likely(PartyImageMatch.rank(a,mapOf("1" to a,"3" to a))))
        assertNull(PartyImageMatch.likely(PartyImageMatch.rank(a,mapOf("2" to b))))
    }
}
