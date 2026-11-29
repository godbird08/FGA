package io.github.fate_grand_automata.ui.planner

/** Two owned attackers plus one support. One NP per turn; fixed front positions.
 * A bounded beam is a heuristic, never proof that a quest cannot be cleared. */
object JointPartyPlanner {
    data class Attacker(val name:String,val initial:Int,val card:NpCard,val damage:List<List<Int>?>,
        val effects:CeEffects=CeEffects(),val refund:PublicNpRefund?=null)
    data class Skill(val actor:Int,val slot:Int,val label:String,val charges:List<ChargeEffect>,val buffs:List<BasicBuff>,val cooldown:Int?=null)
    data class Turn(val wave:Int,val actions:List<PlannedSkill>,val npActor:Int,val np:Int,val refund:Int)
    data class Result(val turns:List<Turn>?,val margin:Long?,val limited:Boolean)
    private data class Node(val wave:Int,val hp:List<Int>,val np:List<Int>,val used:List<Int>,val targets:List<Int?>,val turns:List<Turn>,val margin:Long)
    private data class Option(val np:List<Int>,val used:List<Int>,val targets:List<Int?>,val actions:List<PlannedSkill>)
    private data class Key(val wave:Int,val hp:List<Int>,val np:List<Int>,val used:List<Int>,val targets:List<Int?>)
    private fun applies(effect:String,source:Int,target:Int?,member:Int)=when(effect){
        "self"->source==member
        "ptAll"->true
        "ptOther"->source!=member
        "ptOne"->target==member
        else->false
    }
    fun search(q:QuestWaves,attackers:List<Attacker>,skills:List<Skill>,rates:List<List<Double?>>,budget:Int=45_000):Result{
        require(attackers.size==2&&skills.size<=12&&budget in 100..100_000)
        require(rates.size==3&&rates.indices.all{rates[it].size==q.hp[it].size})
        require(attackers.all{a->a.initial in 0..300&&a.damage.size==3&&a.damage.indices.all{w->a.damage[w]==null||a.damage[w]!!.size==q.hp[w].size}})
        require(skills.all{it.actor in 0..3&&it.slot in 1..3}&&skills.map{it.actor to it.slot}.distinct().size==skills.size)
        var beam=listOf(Node(0,q.hp[0],attackers.map{it.initial},List(skills.size){-1},List(skills.size){null},emptyList(),Long.MAX_VALUE))
        var visited=0;var limited=false
        for(t in 0 until 6){
            val next=linkedMapOf<Key,Node>();val winners=mutableListOf<Node>()
            for(n in beam){
                for(actor in attackers.indices){
                    val a=attackers[actor]
                    val base=a.damage[n.wave]?:continue
                    fun active(o:Option,kind:String)=skills.indices.sumOf{i->
                        val used=o.used[i]
                        if(used<0)0.0 else skills[i].buffs.filter{b->b.type==kind&&t-used<b.turns&&applies(b.target,skills[i].actor,o.targets[i],actor)}.sumOf{it.percent}
                    }
                    fun damage(o:Option):List<Int>{
                        val attack=a.effects.attack;val power=a.effects.npDamage;val card=a.effects.card(a.card)
                        val factor=(1+(attack+active(o,"upAtk")).coerceAtMost(400.0)/100)/(1+attack/100)*
                            (1+(power+active(o,"upNpdamage")).coerceAtMost(500.0)/100)/(1+power/100)*
                            (1+(card+active(o,PublicBuffReference.cardKind(a.card))).coerceAtMost(400.0)/100)/(1+card/100)
                        return base.map{(it*factor).toLong().coerceIn(0,Int.MAX_VALUE.toLong()).toInt()}
                    }
                    fun refund(o:Option)=a.refund?.percent(rates[n.wave],n.hp,a.effects.card(a.card)+active(o,PublicBuffReference.cardKind(a.card)),a.effects.npGain+active(o,"upDropnp"))?:0
                    fun score(o:Option):Double{
                        val d=damage(o)
                        val ratio=n.hp.indices.filter{n.hp[it]>0}.minOfOrNull{i->d[i].toDouble()/n.hp[i]}?:0.0
                        val ready=o.np[actor]>=100
                        val clear=ratio>=1.0
                        return (if(ready)10000.0 else o.np[actor]*60.0)+(if(clear)3000.0 else ratio.coerceAtMost(1.0)*2000)+
                            (if(ready)refund(o)*5.0 else 0.0)+o.np[1-actor].coerceAtMost(100)*3.0-o.actions.size*180.0
                    }
                    var options=listOf(Option(n.np,n.used,n.targets,emptyList()))
                    for(i in skills.indices){
                        val sk=skills[i];val last=n.used[i]
                        if(last>=0&&(sk.cooldown==null||t-last<sk.cooldown))continue
                        val targeted=sk.charges.any{it.target=="ptOne"}||sk.buffs.any{it.target=="ptOne"}
                        val choices:List<Int?> = if(targeted)listOf(actor,1-actor) else listOf(null)
                        val expanded=ArrayList<Option>(options.size*(choices.size+1))
                        for(o in options){
                            expanded+=o
                            for(target in choices){
                                if(++visited>budget)return best(winners,true)
                                val np=o.np.mapIndexed{member,v->(v+sk.charges.filter{applies(it.target,sk.actor,target,member)}.sumOf{it.percent}).coerceAtMost(300)}
                                val affects=sk.buffs.any{b->attackers.indices.any{applies(b.target,sk.actor,target,it)}}
                                if(np==o.np&&!affects)continue
                                expanded+=Option(np,o.used.toMutableList().also{it[i]=t},o.targets.toMutableList().also{it[i]=target},o.actions+PlannedSkill(sk.actor,sk.slot,target))
                            }
                        }
                        if(expanded.size>32)limited=true
                        val ranked=expanded.map{it to score(it)}.sortedByDescending{it.second}.map{it.first}
                        // Retain the no-skill path and paths that save skills for later waves.
                        val cheap=expanded.sortedWith(compareBy<Option>{it.actions.size}.thenByDescending{it.np[actor]})
                        options=(ranked.take(24)+cheap.take(8)).distinct()
                    }
                    val ready=options.filter{it.np[actor]>=100}.map{it to score(it)}.sortedByDescending{it.second}.map{it.first}.take(12)
                    for(o in ready){
                        val d=damage(o)
                        val hp=n.hp.mapIndexed{i,v->(v-d[i]).coerceAtLeast(0)}
                        if(hp==n.hp)continue
                        val clear=hp.all{it==0}
                        val wave=n.wave+if(clear)1 else 0
                        val margin=if(clear)minOf(n.margin,n.hp.indices.filter{n.hp[it]>0}.minOf{d[it].toLong()-n.hp[it]})else n.margin
                        val ret=refund(o)
                        val after=o.np.toMutableList().also{it[actor]=ret}
                        val turn=Turn(n.wave+1,o.actions,actor,o.np[actor],ret)
                        val candidate=Node(wave,if(wave==3)emptyList()else if(clear)q.hp[wave]else hp,after,o.used,o.targets,n.turns+turn,margin)
                        if(wave==3)winners+=candidate else next.putIfAbsent(Key(wave,candidate.hp,after,o.used,o.targets),candidate)
                    }
                }
            }
            if(winners.isNotEmpty())return best(winners,limited)
            val ranked=next.values.sortedWith(compareByDescending<Node>{it.wave}.thenBy{it.hp.sumOf{h->h.toLong()}}.thenByDescending{it.np.sum()}.thenBy{it.turns.sumOf{turn->turn.actions.size}})
            if(ranked.size>20)limited=true
            beam=ranked.take(20)
            if(beam.isEmpty())break
        }
        return Result(null,null,limited)
    }
    private fun best(wins:List<Node>,limited:Boolean):Result{
        val n=wins.sortedWith(compareBy<Node>{it.turns.size}.thenBy{it.turns.sumOf{t->t.actions.size}}.thenByDescending{it.margin}).firstOrNull()
        return Result(n?.turns,n?.margin,limited)
    }
}
