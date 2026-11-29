package io.github.fate_grand_automata.ui.planner
import kotlin.test.*
class QuestCacheCodecTest {
    @Test fun identityAndRoundTrip(){
        val raw="""{"id":1,"phase":2,"name":"試験","stages":[{"wave":1,"enemies":[{"hp":1}]},{"wave":2,"enemies":[{"hp":2}]},{"wave":3,"enemies":[{"hp":3}]}]}"""
        val c=CachedQuest(1,2,"試験",1,raw)
        assertEquals(c,QuestCacheCodec.decode(QuestCacheCodec.encode(c)))
        assertFails{QuestCacheCodec.encode(c.copy(phase=3))}
    }
}
