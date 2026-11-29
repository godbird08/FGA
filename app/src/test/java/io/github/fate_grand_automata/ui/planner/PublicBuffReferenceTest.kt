package io.github.fate_grand_automata.ui.planner
import org.json.JSONObject
import kotlin.test.*
class PublicBuffReferenceTest {
    @Test fun publicCardSchema(){
        val b=JSONObject("""{"type":"upCommandall","buffGroup":0,"tvals":[{"id":5000,"name":"canBeInBattle"},{"id":4001,"name":"cardArts"}],"ckSelfIndv":[{"id":4001,"name":"cardArts"}],"ckOpIndv":[],"script":{},"vals":[{"id":3004,"name":"buffPositiveEffect"},{"id":3006,"name":"buffIncreaseDamage"},{"id":3092,"name":"artsBuff"}]}""")
        assertEquals("cardArts",PublicBuffReference.kind(b))
        b.getJSONArray("ckSelfIndv").getJSONObject(0).put("id",4003)
        assertNull(PublicBuffReference.kind(b))
    }
    @Test fun npGainIsNotImmediateCharge(){
        val b=JSONObject("""{"type":"upDropnp","buffGroup":0,"vals":[{"id":3004,"name":"buffPositiveEffect"},{"id":3084,"name":"unknown"}],"tvals":[],"ckSelfIndv":[],"ckOpIndv":[]}""")
        assertEquals("upDropnp",PublicBuffReference.kind(b))
        b.put("buffGroup",2)
        assertNull(PublicBuffReference.kind(b))
    }
}
