package io.github.fate_grand_automata.ui.skill_maker
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
class AtlasVisualTest{
    @Test fun variantsAreNotCollapsed(){
        val raw="""{"id":1,"name":"試験","type":"normal","extraAssets":{"faces":{"ascension":{"0":"https://static.atlasacademy.io/JP/Faces/1.png"}}},"skills":[{"id":1,"num":1,"name":"旧","icon":"https://static.atlasacademy.io/JP/SkillIcons/a.png"},{"id":2,"num":1,"name":"新"},{"id":3,"num":2,"name":"B"},{"id":4,"num":3,"name":"C","icon":"https://example.com/x.png"}]}"""
        val v=AtlasVisual.parse(raw)
        assertEquals(4,v.skills.size);assertEquals(2,v.skills.count{it.number==1});assertEquals("",v.skills.last().icon)
        assertEquals("https://static.atlasacademy.io/JP/Faces/1.png",v.portrait)
        assertFails{AtlasVisual.parse(raw.replace("normal","enemy"))}
    }
}
