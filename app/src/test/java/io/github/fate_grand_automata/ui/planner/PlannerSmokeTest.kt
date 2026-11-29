package io.github.fate_grand_automata.ui.planner

import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.assertEquals
import kotlin.test.assertFails

class PlannerSmokeTest {
    @Test fun npAllocation() {
        val result = NpCheck.calculate(listOf(NpInput("A",80,30,0,20),NpInput("B",80,28,0,0),NpInput("C",50,30,0,0)))
        assertTrue(result.feasible)
        assertEquals(listOf(110,108,100), result.totals)
        assertEquals(listOf(2,null,null),result.targets)
        assertFails { NpInput("A",-1,0,0,0) }
    }
    @Test fun partyWideChargeAndLegacyFormat() {
        val r = NpCheck.calculate(listOf(NpInput("A",50,30,0,0,20), NpInput("B",50,30,0,0), NpInput("C",50,30,0,0)))
        assertTrue(r.feasible)
        assertEquals(listOf(100,100,100),r.totals)
        val old = "A|90|1|10/10/10|30|0|0|?|?|?"
        assertEquals(null,PlannerText.roster(old).single().party)
        assertEquals(20,PlannerText.roster(old+"|20").single().party)
        assertEquals(old+"|20",PlannerText.clearDamage("A|90|1|10/10/10|30|0|0|12|34|56|20"))
        assertFails { PlannerText.roster(old+"|101") }
    }
    @Test fun partyExceptSelfDoesNotChargeActor(){
        val r=NpCheck.calculate(listOf(NpInput("A",80,0,0,0,0,20),NpInput("B",80,0,0,0),NpInput("C",80,0,0,0)))
        assertEquals(listOf(80,100,100),r.totals)
        assertTrue(!r.feasible)
        val q=NpCheck.calculate(listOf(NpInput("A",100,0,0,0,0,20),NpInput("B",80,0,0,0),NpInput("C",80,0,0,0)))
        assertTrue(q.feasible)
    }
    @Test fun damageRange() {
        val x=DamageInput(10000,600.0,NpCard.BUSTER,1.0,1.5,1.0,0.0,0.0,0.0,0.0,0.0,0.0,1.0,0,20000)
        val r=NpDamage.calculate(x)
        assertEquals(31050L,r.nominal)
        assertEquals(27945L,r.low)
        assertEquals(34123L,r.high)
    }
    @Test fun inventoryLimits() {
        val roster=PlannerText.roster("A|90|1|10/10/10|30|0|20|?|?|?\nB|90|1|9/9/6|28|0|0|?|?|?\nC|100|5|10/10/10|30|0|0|?|?|?")
        val q=PlannerText.quest("Example\n10000\n20000\n30000")
        val ce=listOf(OwnedCe("CE80",80,2),OwnedCe("CE50",50,1))
        val r=PartySearch.search(roster,ce,q)
        assertTrue(r.options.isNotEmpty())
        assertTrue(r.options.all{it.unknownDamage==3})
        assertTrue(r.options.all{it.ces.count{c->c.name=="CE80"}<=2})
        assertTrue(PartySearch.search(roster,listOf(OwnedCe("CE80",80,2)),q).options.isEmpty())
    }
    @Test fun atlasFixture() {
        val json = """{"name":"架空のサーヴァント","id":1,"skills":[{"id":11,"num":1,"name":"架空のNP","functions":[{"funcType":"gainNp","funcTargetType":"self","funcTargetTeam":"player","svals":[{"Rate":1000,"Value":3000}]}]}],"noblePhantasms":[{"id":12,"name":"架空の宝具","functions":[{"funcType":"damageNp","funcTargetType":"enemyAll","funcTargetTeam":"enemy","svals":[{"Rate":1000,"Value":6000}]}]}]}"""
        val r=AtlasSkillImport.parse(json,1,1)
        assertTrue(r.entries.any{it.contains("NPチャージ 30.0%")})
        assertTrue(r.entries.any{it.contains("宝具ダメージ倍率 600.0%")})
        assertFails { AtlasSkillImport.parse(json,11,1) }
    }
    @Test fun individualSkillLevels() {
        val json = """{"name":"架空","id":1,"skills":[
          {"id":11,"num":1,"name":"A","functions":[{"funcType":"gainNp","funcTargetType":"self","funcTargetTeam":"player","svals":[{"Rate":1000,"Value":2000},{"Rate":1000,"Value":2100}]}]},
          {"id":12,"num":2,"name":"B","functions":[{"funcType":"gainNp","funcTargetType":"self","funcTargetTeam":"player","svals":[{"Rate":1000,"Value":3000},{"Rate":1000,"Value":3100}]}]},
          {"id":13,"num":3,"name":"C","functions":[{"funcType":"gainNp","funcTargetType":"self","funcTargetTeam":"player","svals":[{"Rate":1000,"Value":4000},{"Rate":1000,"Value":4100}]}]}
        ],"noblePhantasms":[]}"""
        val r = AtlasSkillImport.parse(json, AtlasSkillImport.parseLevels("2/1/2"), 1)
        assertTrue(r.entries.any { it.contains("NPチャージ 21.0%") })
        assertTrue(r.entries.any { it.contains("NPチャージ 30.0%") })
        assertTrue(r.entries.any { it.contains("NPチャージ 41.0%") })
        assertTrue(r.entries.none { it.contains("NPチャージ 31.0%") })
        assertFails { AtlasSkillImport.parseLevels("9/0/6") }
        assertFails { AtlasSkillImport.parseLevels("9/6") }
    }
    @Test fun atlasLiveSamplesIfProvided() {
        val dir=System.getenv("FGA_ATLAS_FIXTURES") ?: return
        for(id in listOf(12,309)){
            val r=AtlasSkillImport.parse(java.io.File(dir,"$id.json").readText(),10,1)
            assertTrue(r.entries.any{it.contains("NPチャージ")})
            assertTrue(r.entries.any{it.contains("宝具ダメージ倍率")})
        }
    }
}
