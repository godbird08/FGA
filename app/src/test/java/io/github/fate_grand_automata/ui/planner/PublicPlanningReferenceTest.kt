package io.github.fate_grand_automata.ui.planner
import java.io.File
import kotlin.test.*

class PublicPlanningReferenceTest {
    @Test fun liveCatalogWhenBundled(){
        val path=System.getenv("FGA_PUBLIC_REFERENCE")?:return
        val c=IntegratedAutoPlan.catalog(File(path).readText())
        assertTrue(c.servants.size>=100);assertTrue(c.equipment.size>=100)
        assertTrue(c.mysticCodes.size>=10)
        val mage=c.mysticCodes.single{it.optLong("id")==30L}
        val master=MysticCodeSpec(30,mage.getString("name"),1).support(mage)
        assertTrue(master.charge.effects.any{it.skill==2&&it.target=="ptOne"&&it.percent==20})
        val combat=c.mysticCodes.single{it.optLong("id")==20L}
        val combatRef=MysticCodeSpec(20,combat.getString("name"),1).support(combat)
        assertTrue(combatRef.buffs.any{it.slot==1&&it.type=="upAtk"&&it.percent==20.0})
        assertFalse(combatRef.charge.usableSlots.contains(3))
        val matrix=assertNotNull(c.classData,"Public class matrix missing")
        assertEquals(1.5,matrix.affinity("alterEgo","caster"))
        assertNull(matrix.affinity("alterEgo","not_a_class"))
        fun ce(id:Long,lb:Int)=assertNotNull(CeReference.inspect(c.equipment.single{it.optLong("id")==id},lb))
        assertEquals(80,ce(9400340,0).initialNp)
        assertEquals(100,ce(9400340,4).initialNp)
        assertEquals(30,ce(9400180,0).initialNp)
        assertEquals(50,ce(9400180,4).initialNp)
        assertEquals(60.0,ce(9400480,0).npDamage)
        assertEquals(80.0,ce(9400480,4).npDamage)
        println("Live CE limit-break reference: Kaleidoscope 80/100, Dragon Meridian 30/50, Black Grail 60/80")
        var usable=0
        var extraUsable=0
        val omissions=mutableMapOf<String,Int>()
        val buffSchemas=mutableMapOf<String,Int>()
        var known=0
        var buffCount=0
        var cardCount=0
        var gainCount=0
        val reasons=mutableMapOf<String,Int>()
        c.servants.forEach{x->
            val skills=x.optJSONArray("skills")?:return@forEach
            val ids=(1..3).map{n->(0 until skills.length()).map{skills.getJSONObject(it)}.firstOrNull{it.optInt("num")==n}?.optLong("id")}
            if(ids.any{it==null||it<=0})return@forEach
            val np=x.optJSONArray("noblePhantasms")?.optJSONObject(0)?.optLong("id")?:return@forEach
            if(np<=0)return@forEach
            val a=OwnedAttacker(x.getString("name"),1,1,"1/1/1",null,0,null,List(3){null},details=ServantDetails(skillIds=ids,npId=np))
            known++
            runCatching{IntegratedAutoPlan.reference(a,x,matrix)}.onSuccess{r->
                usable++
                if(r.clazz !in setOf("saber","archer","lancer","rider","caster","assassin","berserker"))extraUsable++
            }.onFailure{e->
                val reason=e.message?:e.javaClass.simpleName
                reasons[reason]=(reasons[reason]?:0)+1
            }
            val buffs=BasicBuffReference.inspect(a,x)
            buffCount+=buffs.size
            cardCount+=buffs.count{it.type.startsWith("card")}
            gainCount+=buffs.count{it.type=="upDropnp"}
            runCatching{AtlasChargeReference.inspect(x.toString(),listOf(1,1,1),ids.filterNotNull())}.getOrNull()?.omitted?.forEach{o->
                val key=o.substringAfter(": ")
                omissions[key]=(omissions[key]?:0)+1
            }
            for(i in 0 until skills.length()){
                val fs=skills.optJSONObject(i)?.optJSONArray("functions")?:continue
                for(j in 0 until fs.length()){
                    val f=fs.getJSONObject(j);val b=f.optJSONArray("buffs")?.optJSONObject(0)?:continue
                    if(b.optString("type") !in setOf("upAtk","upNpdamage"))continue
                    val key=listOf(f.optString("funcTargetType"),f.optString("funcTargetTeam"),b.optString("vals"),b.optString("script"),f.optJSONArray("svals")?.optJSONObject(0)?.keys()?.asSequence()?.sorted()?.toList().toString()).joinToString(" | ")
                    buffSchemas[key]=(buffSchemas[key]?:0)+1
                }
            }
        }
        println("Public catalog reference accepted "+usable+" / "+known+" sample configurations")
        println("Recognized timed buff effects: $buffCount; exclusions: $reasons")
        println("Extra class accepted: $extraUsable")
        println("NP omissions: "+omissions.entries.sortedByDescending{it.value}.take(25))
        println("Timed buff schemas: "+buffSchemas.entries.sortedByDescending{it.value}.take(12))
        assertTrue(usable>38,"NP compatibility regression: $usable, $reasons")
        assertTrue(buffCount>0,"No timed buffs recognized from public catalog")
        println("Card buffs: $cardCount, NP gain buffs: $gainCount")
        assertTrue(cardCount>0&&gainCount>0,"Public card/NP gain schema regression")
    }
}
