package io.github.fate_grand_automata.ui.planner
import kotlin.test.*
class ExtendedTurnPlannerTest{
    private val a=listOf(RepeatActor("A",100,100,true),RepeatActor("B",100,100,true),RepeatActor("C",100,100,true))
    private val q=QuestWaves("Q",listOf(listOf(100),listOf(100),listOf(100)))
    private fun opt(id:String,w:Int,i:Int?,damage:Int,once:String?=null)=TurnOption(id,w,id,i,listOf(damage),List(3){0},List(3){0},once)
    @Test fun fourTurnsWhenNpInsufficient(){
        val opts=listOf(opt("A",1,0,90),opt("cards",1,null,10),opt("B",2,1,100),opt("C",3,2,100))
        assertNull(ExtendedTurnPlanner.search(q,a,opts,3).steps)
        val r=ExtendedTurnPlanner.search(q,a,opts)
        assertEquals(4,r.steps?.size)
        assertEquals(listOf(1,1,2,3),r.steps?.map{it.wave})
    }
    @Test fun sharedResourceCannotRepeat(){
        val opts=listOf(opt("A",1,0,100,"same"),opt("B",2,1,100,"same"),opt("C",3,2,100))
        assertNull(ExtendedTurnPlanner.search(q,a,opts).steps)
    }
    @Test fun singleTargetCannotHitSeveral(){
        val quest=q.copy(hp=listOf(listOf(10,10),listOf(100),listOf(100)))
        val opts=listOf(TurnOption("A",1,"A",0,listOf(10,10),List(3){0},List(3){0}),opt("B",2,1,100),opt("C",3,2,100))
        assertNull(ExtendedTurnPlanner.search(quest,a.toMutableList().also{it[0]=it[0].copy(allEnemyNp=false)},opts).steps)
    }
}
