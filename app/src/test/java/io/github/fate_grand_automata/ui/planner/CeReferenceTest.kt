package io.github.fate_grand_automata.ui.planner

import org.json.JSONObject
import kotlin.test.*

class CeReferenceTest {
    private fun ce()=JSONObject("""{"id":1,"skills":[
        {"num":1,"type":"passive","priority":1,"condLimitCount":0,"condQuestId":0,"condQuestPhase":0,"condLv":0,"skillSvts":[{"svtId":1,"num":1,"condLimitCount":0,"condQuestId":0,"condQuestPhase":0,"condLv":0,"eventId":0}],"functions":[{"funcType":"gainNp","funcTargetType":"self","funcTargetTeam":"player","svals":[{"Rate":1000,"Value":8000}]}]},
        {"num":1,"type":"passive","priority":2,"condLimitCount":4,"condQuestId":0,"condQuestPhase":0,"condLv":0,"skillSvts":[{"svtId":1,"num":1,"condLimitCount":4,"condQuestId":0,"condQuestPhase":0,"condLv":0,"eventId":0}],"functions":[{"funcType":"gainNp","funcTargetType":"self","funcTargetTeam":"player","svals":[{"Rate":1000,"Value":10000}]}]}
    ]}""")
    @Test fun selectsOneLimitBreakVersion(){
        assertEquals(80,CeReference.inspect(ce(),0)?.initialNp)
        assertEquals(80,CeReference.inspect(ce(),3)?.initialNp)
        assertEquals(100,CeReference.inspect(ce(),4)?.initialNp)
        assertEquals(80,CeReference.inspect(ce(),null)?.initialNp)
    }
    @Test fun eventOnlyChargeIsNotIncluded(){
        val x=ce()
        x.getJSONArray("skills").getJSONObject(1).getJSONArray("skillSvts").getJSONObject(0).put("eventId",123)
        assertEquals(80,CeReference.inspect(x,4)?.initialNp)
    }
}
