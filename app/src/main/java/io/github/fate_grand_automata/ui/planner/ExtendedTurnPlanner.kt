package io.github.fate_grand_automata.ui.planner

/** Offline lower-bound planning for a fixed lineup; inputs are verified, complete turn estimates. */
data class TurnOption(val id:String,val wave:Int,val label:String,val attacker:Int?,
    val damage:List<Int>,val charge:List<Int>,val gain:List<Int>,val once:String?=null){
    init{
        require(id.isNotBlank()&&label.isNotBlank()&&wave in 1..3)
        require(attacker==null||attacker in 0..2)
        require(damage.size in 1..6&&damage.all{it>=0})
        require(charge.size==3&&gain.size==3&&(charge+gain).all{it in 0..300})
        require(once==null||once.isNotBlank())
    }
}
data class ExtendedStep(val wave:Int,val label:String,val npBefore:List<Int>,val remaining:List<Int>)
data class ExtendedResult(val steps:List<ExtendedStep>?,val visited:Int,val truncated:Boolean)
object ExtendedTurnPlanner{
    private data class Node(val wave:Int,val hp:List<Int>,val np:List<Int>,val used:Set<String>,val steps:List<ExtendedStep>)
    private data class Key(val wave:Int,val hp:List<Int>,val np:List<Int>,val used:Set<String>)
    fun search(quest:QuestWaves,actors:List<RepeatActor>,actions:List<TurnOption>,maxTurns:Int=6,budget:Int=25000):ExtendedResult{
        require(actors.size==3&&actors.map{it.name}.distinct().size==3&&maxTurns in 3..6&&budget in 1..25000)
        require(actions.size in 1..120&&actions.map{it.id}.distinct().size==actions.size)
        require(actions.all{it.damage.size==quest.hp[it.wave-1].size})
        val queue=ArrayDeque<Node>()
        queue.add(Node(0,quest.hp.first(),actors.map{it.initial},emptySet(),emptyList()))
        val seen=hashSetOf<Key>()
        var visited=0
        while(queue.isNotEmpty()){
            if(visited>=budget)return ExtendedResult(null,visited,true)
            val n=queue.removeFirst();visited++
            if(n.wave==3)return ExtendedResult(n.steps,visited,false)
            if(n.steps.size>=maxTurns)continue
            if(!seen.add(Key(n.wave,n.hp,n.np,n.used)))continue
            for(a in actions.filter{it.wave==n.wave+1}){
                if(a.once!=null&&a.once in n.used)continue
                val before=n.np.mapIndexed{i,v->minOf(actors[i].cap,v+a.charge[i])}
                val attacker=a.attacker
                if(attacker!=null&&before[attacker]<100)continue
                if(attacker!=null&&!actors[attacker].allEnemyNp&&n.hp.indices.count{n.hp[it]>0&&a.damage[it]>0}>1)continue
                val after=before.mapIndexed{i,v->minOf(actors[i].cap,(if(i==attacker)0 else v)+a.gain[i])}
                val hp=n.hp.mapIndexed{i,v->(v-a.damage[i]).coerceAtLeast(0)}
                val w=if(hp.all{it==0})n.wave+1 else n.wave
                val used=if(a.once==null)n.used else n.used+a.once
                if(queue.size>=budget)return ExtendedResult(null,visited,true)
                queue.add(Node(w,if(w==3)emptyList() else if(w!=n.wave)quest.hp[w] else hp,after,used,
                    n.steps+ExtendedStep(n.wave+1,a.label,before,hp)))
            }
        }
        return ExtendedResult(null,visited,false)
    }
    fun parse(raw:String):List<TurnOption> = raw.lineSequence().filter{it.isNotBlank()&&!it.trimStart().startsWith("#")}.mapIndexed{i,line->
        val f=line.split('|').map{it.trim()};require(f.size==7){"7列が必要"}
        fun numbers(s:String)=s.split(',').map{it.trim().toInt()}
        TurnOption(i.toString(),f[0].toInt(),f[1],if(f[2]=="通常")null else f[2].toInt()-1,numbers(f[3]),numbers(f[4]),numbers(f[5]),f[6].takeIf{it!="-"&&it.isNotBlank()})
    }.toList()
}
