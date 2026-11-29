package io.github.fate_grand_automata.ui.planner

data class CarrySupport(val name:String,val cost:Int,val charge:ChargeReference,val buffs:List<BasicBuff> = emptyList(),val friend:FriendSupportSpec?=null)
data class CarryCharge(val label:String,val percent:Int,val actor:String?=null,val slot:Int?=null,val target:String?=null){
    init{require(label.isNotBlank()&&percent in 0..300)}
}
data class CarryTurn(val wave:Int,val charges:List<CarryCharge>,val np:Int,val refund:Int=0)
data class CarrySequence(val turns:List<CarryTurn>,val margin:Long)
/** One attacker; each charge skill used at most once, no refund, no cards, no enemy actions.
 * Damage may take several turns; all enemy HPs are tracked. Pure planning, not game input. */
object CarrySequencePlanner{
    fun search(q:QuestWaves,damage:List<List<Int>>,initial:Int,charges:List<CarryCharge>):CarrySequence?{
        require(damage.size==3&&damage.indices.all{damage[it].size==q.hp[it].size})
        require(initial in 0..300&&charges.size<=12&&damage.flatten().all{it>=0})
        val waves=mutableListOf<Int>()
        var margin=Long.MAX_VALUE
        for(w in 0..2){
            if(damage[w].any{it==0})return null
            val turns=q.hp[w].zip(damage[w]).maxOf{(h,d)->(h.toLong()+d-1)/d}
            if(turns>6||waves.size+turns>6)return null
            repeat(turns.toInt()){waves+=w+1}
            margin=minOf(margin,q.hp[w].zip(damage[w]).minOf{(h,d)->d.toLong()*turns-h})
        }
        val full=(1 shl charges.size)-1
        val sums=IntArray(full+1){m->charges.indices.filter{(m and (1 shl it))!=0}.sumOf{charges[it].percent}}
        if(initial+sums[full]<100*waves.size)return null
        val failed=hashSetOf<Pair<Int,Int>>()
        fun visit(i:Int,remaining:Int,np:Int):List<CarryTurn>?{
            if(i==waves.size)return emptyList()
            if(!failed.add(i to remaining))return null
            val deficit=(100-np).coerceAtLeast(0)
            if(sums[remaining]+np<(waves.size-i)*100)return null
            val choices=mutableListOf<Int>()
            if(deficit==0)choices+=0 else {
                var m=remaining
                while(m!=0){
                    if(sums[m]>=deficit&&charges.indices.all{j->(m and (1 shl j))==0||sums[m]-charges[j].percent<deficit})choices+=m
                    m=(m-1) and remaining
                }
            }
            for(m in choices.sortedWith(compareBy<Int>{sums[it]}.thenBy{Integer.bitCount(it)})){
                val rest=visit(i+1,remaining xor m,0)?:continue
                return listOf(CarryTurn(waves[i],charges.indices.filter{(m and (1 shl it))!=0}.map{charges[it]},np+sums[m]))+rest
            }
            return null
        }
        return visit(0,full,initial)?.let{CarrySequence(it,margin)}
    }
}
object IntegratedCarrySearch{
    data class Result(val candidates:List<IntegratedAutoPlan.Candidate>,val examined:Int,val limited:Boolean)
    private data class Front(val a:OwnedAttacker,val ce:OwnedCe,val x:CarrySupport,val y:CarrySupport,val cost:Int,val sequence:CarrySequence,val timed:Boolean=false)
    private fun charges(s:CarrySupport,carry:String):List<CarryCharge> = s.charge.effects.groupBy{it.skill}.mapNotNull{(slot,effects)->
        val applicable=effects.filter{it.target in setOf("ptOne","ptAll")||(it.target=="self"&&s.name==carry)||(it.target=="ptOther"&&s.name!=carry)}
        val value=applicable.sumOf{it.percent}
        if(value==0)null else CarryCharge(s.name+" S"+slot+(if(effects.any{it.target=="ptOne"})" → "+carry else ""),value,s.name,slot,if(effects.any{it.target=="ptOne"})carry else null)
    }
    private data class Attempt(val a:OwnedAttacker,val ce:OwnedCe,val x:CarrySupport,val y:CarrySupport,val cost:Int,val damage:List<List<Int>>,val skills:List<TimedCarrySkill>,val rank:Double,val card:NpCard,val refund:PublicNpRefund?,val rates:List<List<Double?>>)
    private fun timed(s:CarrySupport,carry:String):List<TimedCarrySkill> = (1..3).mapNotNull{n->
        val effects=s.charge.effects.filter{it.skill==n};val buffs=s.buffs.filter{it.slot==n}
        fun applies(target:String)=target in setOf("ptOne","ptAll")||(target=="self"&&s.name==carry)||(target=="ptOther"&&s.name!=carry)
        val value=effects.filter{applies(it.target)}.sumOf{it.percent};val b=buffs.filter{applies(it.target)}
        if(value==0&&b.isEmpty())null else TimedCarrySkill(s.name+" S"+n+(if(effects.any{it.target=="ptOne"}||buffs.any{it.target=="ptOne"})" → "+carry else ""),value,b,s.name,n,if(effects.any{it.target=="ptOne"}||buffs.any{it.target=="ptOne"})carry else null,s.charge.cooldowns.getOrNull(n-1))
    }
    fun find(refs:List<IntegratedAutoPlan.Reference>,ces:List<OwnedCe>,q:QuestWaves,enemies:List<AtlasImport.EnemyReference>,
             supports:List<CarrySupport>,members:List<BondMember>,equipment:List<BondEquipment>,cap:Int,event:String,bondFirst:Boolean,master:CarrySupport?=null,mystic:MysticCodeSpec?=null):Result{
        val drops=equipment.associate{it.name to it.eventDrop}
        val selected=refs.sortedByDescending{it.baseAtk*it.multiplier*it.card.factor}.take(12)
        val ce=ces.sortedWith(compareByDescending<OwnedCe>{it.initial}.thenByDescending{it.details.atk?:0}.thenByDescending{drops[it.name]?:0}.thenBy{it.details.cost}).take(8)
        val out=mutableListOf<IntegratedAutoPlan.Candidate>()
        val fronts=mutableListOf<Front>()
        val attempts=mutableListOf<Attempt>()
        var examined=0;var limited=selected.size<refs.size||ce.size<ces.size
        for(r in selected){
            val a=r.attacker
            val rates=(1..3).map{w->enemies.filter{it.wave==w}.map{it.npRate}}
            val refund=r.refund?.takeIf{it.card!=NpCard.BUSTER&&it.rateHundredths>0&&rates.flatten().any{v->v!=null&&v>0}}
            val own=CarrySupport(a.name,a.details.cost!!,r.charge,r.buffs)
            val others=supports.filter{it.name!=a.name&&timed(it,a.name).isNotEmpty()}
                .sortedWith(compareByDescending<CarrySupport>{charges(it,a.name).sumOf{c->c.percent}}.thenBy{it.cost})
            if(others.size>10)limited=true
            val pool=(others.filter{it.friend==null}.take(10)+others.filter{it.friend!=null}.take(3)).distinctBy{it.name}
            val pairs=pool.flatMapIndexed{i,x->pool.drop(i+1).filter{y->x.friend==null||y.friend==null}.map{y->x to y}}
                .sortedWith(compareByDescending<Pair<CarrySupport,CarrySupport>>{charges(it.first,a.name).sumOf{c->c.percent}+charges(it.second,a.name).sumOf{c->c.percent}}.thenBy{it.first.cost+it.second.cost})
            val topPairs=(pairs.filter{it.first.friend!=null||it.second.friend!=null}.take(4)+pairs.take(12)).distinct()
            if(pairs.size>topPairs.size)limited=true
            for(c in ce){
                val damage=(1..3).map{w->IntegratedAutoPlan.damage(r,c,enemies.filter{it.wave==w})?:emptyList()}
                if(damage.any{it.isEmpty()})continue
                for((x,y) in topPairs){
                    examined++
                    val front=own.cost+x.cost+y.cost+c.details.cost!!
                    if(front>cap)continue
                    val sequence=CarrySequencePlanner.search(q,damage,c.initial+(a.append?:0),charges(own,a.name)+charges(x,a.name)+charges(y,a.name)+master?.let{charges(it,a.name)}.orEmpty())
                    if(sequence!=null)fronts+=Front(a,c,x,y,front,sequence)
                    if(sequence==null||sequence.turns.size>3){
                        val sk=timed(own,a.name)+timed(x,a.name)+timed(y,a.name)+master?.let{timed(it,a.name)}.orEmpty()
                        if((sk.any{it.buffs.isNotEmpty()}&&sk.sumOf{it.charge}+c.initial+(a.append?:0)>=300)||refund!=null||sk.any{it.cooldown!=null&&it.cooldown<=5}){
                            val rank=damage.indices.minOf{w->damage[w].zip(q.hp[w]).minOf{(d,h)->d.toDouble()/h}}*(1+sk.flatMap{it.buffs}.sumOf{it.percent}/100)
                            attempts+=Attempt(a,c,x,y,front,damage,sk,rank,r.card,refund,rates)
                        }
                    }
                }
            }
        }
        val rankedAttempts=attempts.sortedWith(compareByDescending<Attempt>{it.rank}.thenBy{it.cost})
        val first=rankedAttempts.distinctBy{it.a.name}
        val tryBuff=(first+rankedAttempts.filter{it !in first}).take(24)
        if(tryBuff.size<attempts.size)limited=true
        for(a in tryBuff){
            val r=TimedCarryPlanner.search(q,a.damage,a.ce.initial+(a.a.append?:0),a.skills,budget=if(a.skills.size>9)32768 else 8192,baseAtkBuff=a.ce.publicEffects?.attack?:0.0,baseNpBuff=a.ce.publicEffects?.npDamage?:0.0,card=a.card,baseCardBuff=a.ce.publicEffects?.card(a.card)?:0.0,refund=a.refund,enemyRates=a.rates,baseGainBuff=a.ce.publicEffects?.npGain?:0.0)
            limited=limited||r.limited
            r.sequence?.let{fronts+=Front(a.a,a.ce,a.x,a.y,a.cost,it,true)}
        }
        val ranked=fronts.sortedWith(compareBy<Front>{it.sequence.turns.size}.thenByDescending{drops[it.ce.name]?:0}.thenBy{it.cost}.thenByDescending{it.sequence.margin})
        val leaders=ranked.distinctBy{it.a.name}
        val chosen=(leaders+ranked.filter{it !in leaders}).take(32)
        if(chosen.size<fronts.size)limited=true
        for(f in chosen){
            val (a,c,x,y,front,sequence,timed)=f
                    val ownSupports=listOf(x,y).filter{it.friend==null}
                    val borrowed=listOf(x,y).any{it.friend!=null}
                    val rearSlots=if(borrowed)3 else 2
                    val rear=BondPlanning.rear((listOf(a.name)+ownSupports.map{it.name}).toSet(),mapOf(c.name to 1),members,equipment,cap-front,
                        slots=rearSlots,preferBondBonus=bondFirst,preferEvent=event.isNotBlank(),equipmentSlots=4)?:continue
                    val e=rear.equipment
                    var eqIndex=0
                    val supportMembers=listOf(x,y).map{s->
                        val friend=s.friend
                        if(friend!=null)SlotMember(friend.name,friend.ce.ifBlank{"要確認"},true,friend.id,friend.skillIds,friend.levels)
                        else SlotMember(s.name,e.getOrNull(eqIndex++)?.name.orEmpty())
                    }
                    val lineup=listOf(SlotMember(a.name,c.name))+supportMembers+
                        rear.members.mapIndexed{i,m->SlotMember(m.name,e.getOrNull(i+eqIndex)?.name.orEmpty())}+
                        (if(borrowed)emptyList()else listOf(SlotMember("フレンド（後衛）","要確認",true)))
                    val actors=listOf(a.name,x.name,y.name,MysticCodeSpec.ACTOR)
                    val steps=sequence.turns.flatMapIndexed{i,turn->turn.charges.map{"T"+(i+1)+" W"+turn.wave+" "+it.label+(if(it.percent>0)"（NP+"+it.percent+"%）" else "")}+
                        ("T"+(i+1)+" W"+turn.wave+" "+a.name+" 宝具（計算NP "+turn.np+"% / 回収 "+turn.refund+"%）")}
                    val command=runCatching{PlannedCommand.encode(sequence.turns.map{turn->
                        PlannedTurn(turn.wave,turn.charges.map{charge->PlannedSkill(actors.indexOf(charge.actor),requireNotNull(charge.slot),charge.target?.let{target->actors.indexOf(target)})},0)
                    })}.getOrDefault("")
                    val plan=SlotPlan(q.name,lineup,3,front+rear.cost,event,rear.eventDrop+(drops[c.name]?:0),e.drop(eqIndex).sumOf{it.bonus},emptyList(),System.currentTimeMillis(),steps,
                        (if(borrowed)"フレンド前衛（指定強化版・Lv・実際の借用を確認）。 " else "")+if(timed)"攻撃役1騎＋支援2騎 / 通常攻撃力・宝具威力・カード性能バフの持続を試算。公開敵補正がある場合は非オーバーキルNP回収も試算。自然CT再使用を試算、CT短縮・敵行動・条件付き効果未考慮。" else "攻撃役1騎＋支援2騎 / 即時NPのみ、回収0%、CT再使用なし、敵行動・バフ未考慮の試算。",command,if(sequence.turns.any{turn->turn.charges.any{it.actor==MysticCodeSpec.ACTOR}})mystic else null)
                    out+=IntegratedAutoPlan.Candidate(plan,sequence.margin,sequence.turns.size,rear.bonus)
                    out.sortWith(compareBy<IntegratedAutoPlan.Candidate>{it.turns}.thenByDescending{it.plan.drop}.thenByDescending{it.bonus}.thenBy{it.plan.steps.size})
                    if(out.size>5)out.removeAt(out.lastIndex)
        }
        return Result(out,examined,limited)
    }
}
