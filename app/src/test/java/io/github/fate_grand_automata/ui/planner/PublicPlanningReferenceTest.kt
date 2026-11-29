package io.github.fate_grand_automata.ui.planner
import java.io.File
import kotlin.test.*

class PublicPlanningReferenceTest {
    @Test fun liveCatalogWhenBundled(){
        val path=System.getenv("FGA_PUBLIC_REFERENCE")?:return
        val c=IntegratedAutoPlan.catalog(File(path).readText())
        assertTrue(c.servants.size>=100);assertTrue(c.equipment.size>=100)
        var usable=0
        var known=0
        var buffCount=0
        val reasons=mutableMapOf<String,Int>()
        c.servants.forEach{x->
            val skills=x.optJSONArray("skills")?:return@forEach
            val ids=(1..3).map{n->(0 until skills.length()).map{skills.getJSONObject(it)}.firstOrNull{it.optInt("num")==n}?.optLong("id")}
            if(ids.any{it==null||it<=0})return@forEach
            val np=x.optJSONArray("noblePhantasms")?.optJSONObject(0)?.optLong("id")?:return@forEach
            if(np<=0)return@forEach
            val a=OwnedAttacker(x.getString("name"),1,1,"1/1/1",null,0,null,List(3){null},details=ServantDetails(skillIds=ids,npId=np))
            known++
            runCatching{IntegratedAutoPlan.reference(a,x)}.onSuccess{usable++}.onFailure{e->
                val reason=e.message?:e.javaClass.simpleName
                reasons[reason]=(reasons[reason]?:0)+1
            }
            buffCount+=BasicBuffReference.inspect(a,x).size
        }
        println("Public catalog reference accepted "+usable+" / "+known+" sample configurations")
        println("Recognized timed buff effects: $buffCount; exclusions: $reasons")
        assertTrue(usable>0,"No supported reference from live catalog: $reasons")
    }
}
