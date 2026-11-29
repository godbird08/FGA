package io.github.fate_grand_automata.ui.planner

object IntegratedJointSearch{
    data class Result(val candidates:List<IntegratedAutoPlan.Candidate>,val examined:Int,val limited:Boolean)
    private data class Attack(val r:IntegratedAutoPlan.Reference,val ce:OwnedCe,val damage:List<List<Int>?>,val ratio:List<Double>)
    private data class Attempt(val a:Attack,val b:Attack,val support:CarrySupport,val cost:Int,val score:Double)
    fun find(refs:List<IntegratedAutoPlan.Reference>,ces:List<OwnedCe>,q:QuestWaves,enemies:List<AtlasImport.EnemyReference>,supports:List<CarrySupport>,
        members:List<BondMember>,equipment:List<BondEquipment>,cap:Int,event:String,bondFirst:Boolean,master:CarrySupport?,mystic:MysticCodeSpec?):Result{
        if(refs.size<2||ces.sumOf{it.count}<2)return Result(emptyList(),0,false)
        val drops=equipment.associate{it.name to it.eventDrop}
        val waves=(1..3).map{w->enemies.filter{it.wave==w}}
        val rates=waves.map{w->w.map{it.npRate}}
        val topCe=(ces.sortedWith(compareByDescending<OwnedCe>{it.initial}.thenByDescending{it.details.atk?:0}).take(4)+
            ces.sortedByDescending{(it.publicEffects?.npDamage?:0.0)+(it.publicEffects?.attack?:0.0)+(it.details.atk?:0)/100.0}.take(2)).distinct()
        val all=refs.flatMap{r->topCe.map{c->
            val d=waves.map{IntegratedAutoPlan.damage(r,c,it)}
            Attack(r,c,d,d.mapIndexed{w,x->x?.zip(q.hp[w])?.minOf{(v,h)->v.toDouble()/h}?:0.0})
        }}
        val bestNames=(0..2).flatMap{w->all.sortedByDescending{it.ratio[w]}.distinctBy{it.r.attacker.name}.take(4).map{it.r.attacker.name}}.toSet()
        val pool=all.filter{it.r.attacker.name in bestNames}
        val supportPool=supports.sortedByDescending{s->s.charge.effects.filter{it.target!="self"}.sumOf{it.percent}+
            s.buffs.filter{it.target!="self"}.sumOf{it.percent}/2}.let{(it.filter{v->v.friend!=null}.take(2)+it.filter{v->v.friend==null}.take(5)).distinct()}
        val attempts=mutableListOf<Attempt>()
        var examined=0
        for(i in pool.indices)for(j in i+1 until pool.size){
            val a=pool[i];val b=pool[j]
            if(a.r.attacker.name==b.r.attacker.name||a.ce.name==b.ce.name&&a.ce.count<2)continue
            val coverage=(0..2).map{maxOf(a.ratio[it],b.ratio[it])}
            if(coverage.any{it<=0})continue
            for(s in supportPool){
                if(s.name==a.r.attacker.name||s.name==b.r.attacker.name)continue
                val cost=a.r.attacker.details.cost!!+b.r.attacker.details.cost!!+a.ce.details.cost!!+b.ce.details.cost!!+s.cost
                if(cost>cap)continue
                val score=coverage.minOrNull()!!.coerceAtMost(3.0)*100+
                    coverage.sumOf{it.coerceAtMost(3.0)}*10+(a.ce.initial+b.ce.initial+s.charge.planTarget+s.charge.party+s.charge.other)*0.2+
                    s.buffs.sumOf{it.percent}*0.1
                attempts+=Attempt(a,b,s,cost,score);examined++
            }
        }
        val ranked=attempts.sortedByDescending{it.score}
        val leaders=ranked.distinctBy{setOf(it.a.r.attacker.name,it.b.r.attacker.name)}
        val selected=(leaders.take(12)+ranked.take(12)).distinct()
        var limited=selected.size<attempts.size||bestNames.size<refs.size||topCe.size<ces.size
        val out=mutableListOf<IntegratedAutoPlan.Candidate>()
        for(at in selected){
            val (a,b,s,cost)=at
            val actors=listOf(a.r.attacker.name,b.r.attacker.name,s.name,MysticCodeSpec.ACTOR)
            val frontSupports=listOf(CarrySupport(a.r.attacker.name,a.r.attacker.details.cost!!,a.r.charge,a.r.buffs),
                CarrySupport(b.r.attacker.name,b.r.attacker.details.cost!!,b.r.charge,b.r.buffs),s)+listOfNotNull(master)
            val skills=frontSupports.flatMapIndexed{actor,sv->(1..3).mapNotNull{slot->
                val charge=sv.charge.effects.filter{it.skill==slot};val buffs=sv.buffs.filter{it.slot==slot}
                if(charge.isEmpty()&&buffs.isEmpty())null else JointPartyPlanner.Skill(actor,slot,sv.name+" S"+slot,charge,buffs,sv.charge.cooldowns.getOrNull(slot-1))
            }}
            val result=JointPartyPlanner.search(q,listOf(a,b).map{v->JointPartyPlanner.Attacker(v.r.attacker.name,v.ce.initial+(v.r.attacker.append?:0),v.r.card,v.damage,v.ce.publicEffects?:CeEffects(),v.r.refund)},skills,rates)
            limited=limited||result.limited
            val turns=result.turns?:continue
            if(turns.map{it.npActor}.distinct().size<2)continue
            val borrowed=s.friend
            val ownNames=setOf(a.r.attacker.name,b.r.attacker.name)+(if(borrowed==null)setOf(s.name)else emptySet())
            val used=listOf(a.ce,b.ce).groupingBy{it.name}.eachCount()
            val rear=BondPlanning.rear(ownNames,used,members,equipment,cap-cost,slots=if(borrowed!=null)3 else 2,equipmentSlots=3,
                preferBondBonus=bondFirst,preferEvent=event.isNotBlank())?:continue
            val eq=rear.equipment
            val support=if(borrowed!=null)SlotMember(borrowed.name,borrowed.ce.ifBlank{"要確認"},true,borrowed.id,borrowed.skillIds,borrowed.levels)else SlotMember(s.name,eq.firstOrNull()?.name.orEmpty())
            val offset=if(borrowed==null)1 else 0
            val lineup=listOf(SlotMember(a.r.attacker.name,a.ce.name),SlotMember(b.r.attacker.name,b.ce.name),support)+
                rear.members.mapIndexed{i,m->SlotMember(m.name,eq.getOrNull(i+offset)?.name.orEmpty())}+
                (if(borrowed==null)listOf(SlotMember("フレンド（後衛）","要確認",true))else emptyList())
            val steps=turns.flatMapIndexed{i,turn->
                turn.actions.map{act->"T"+(i+1)+" W"+turn.wave+" "+actors[act.actor]+" S"+act.slot+(act.target?.let{" → "+actors[it]}?:"")}+
                    ("T"+(i+1)+" W"+turn.wave+" "+actors[turn.npActor]+" 宝具（NP "+turn.np+"% / 回収 "+turn.refund+"%）")
            }
            if(steps.size>60)continue
            val command=runCatching{PlannedCommand.encode(turns.map{PlannedTurn(it.wave,it.actions,it.npActor)})}.getOrNull()?:continue
            val plan=SlotPlan(q.name,lineup,3,cost+rear.cost,event,rear.eventDrop+listOf(a.ce,b.ce).sumOf{drops[it.name]?:0},
                eq.drop(offset).sumOf{it.bonus},emptyList(),System.currentTimeMillis(),steps,
                "攻撃役2騎＋支援1騎 / 前衛固定・各T宝具1回、NP残量・対象・バフ継続・非オーバーキル回収・自然CTを探索。敵行動・特殊効果は未確認。",command,
                mystic.takeIf{turns.any{turn->turn.actions.any{it.actor==3}}})
            out+=IntegratedAutoPlan.Candidate(plan,result.margin,turns.size,rear.bonus)
        }
        return Result(out.sortedWith(compareBy<IntegratedAutoPlan.Candidate>{it.turns}.thenByDescending{it.plan.drop}.thenByDescending{it.bonus}.thenBy{it.plan.steps.size}).take(5),examined,limited)
    }
}
