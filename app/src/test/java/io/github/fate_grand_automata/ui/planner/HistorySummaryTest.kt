package io.github.fate_grand_automata.ui.planner
import kotlin.test.*
class HistorySummaryTest{
    @Test fun weightedTimeAndFailedSession(){
        val groups=HistorySummary.aggregate(listOf(HistorySession("A",1,10,0,100,1),HistorySession("A",1,0,1,20,0),HistorySession("B",2,0,0,0,0)))
        assertEquals(12.0,groups.first().secondsPerRun)
        assertEquals(300.0,groups.first().runsPerHour)
        assertEquals(1L,groups.first().withdraws)
        assertNull(groups.last().secondsPerRun)
    }
}
