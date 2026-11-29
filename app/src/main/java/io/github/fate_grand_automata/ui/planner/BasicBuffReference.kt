package io.github.fate_grand_automata.ui.planner
import org.json.JSONObject

data class BasicBuff(val slot:Int,val target:String,val type:String,val percent:Double,val turns:Int){
    init{require(slot in 1..3&&target in setOf("self","ptAll","ptOne","ptOther")&&type in PublicBuffReference.kinds&&percent in 0.0..100.0&&turns in 1..6)}
}
/** Only simple positive timed effects. Conditional/card/trait-specific effects are not inferred. */
object BasicBuffReference{
    private fun empty(x:JSONObject,key:String)=!x.has(key)||x.isNull(key)||x.optJSONArray(key)?.length()==0||x.optJSONObject(key)?.length()==0
    fun inspect(a:OwnedAttacker,x:JSONObject,slots:Set<Int> = (1..3).toSet()):List<BasicBuff>{
        val skills=x.optJSONArray("skills")?:return emptyList()
        val levels=a.skills.split('/').map{it.toIntOrNull()?.takeIf{n->n in 1..10}};if(levels.size!=3)return emptyList()
        val out=mutableListOf<BasicBuff>()
        for(n in 1..3){
            if(n !in slots)continue
            val level=levels[n-1]?:continue
            val id=a.details.skillIds[n-1]
            val matches=(0 until skills.length()).map{skills.getJSONObject(it)}.filter{it.optInt("num")==n&&(id==null||it.optLong("id")==id)}.distinctBy{it.optLong("id")}
            val s=matches.singleOrNull()?:continue
            if(runCatching{AtlasChargeReference.inspectSkill(s,n,level).omitted.isEmpty()}.getOrDefault(false)==false)continue
            val fs=s.optJSONArray("functions")?:continue
            val functions=(0 until fs.length()).map{fs.getJSONObject(it)}
            // Do not model skills with known resource loss, party changes or transformations.
            if(!PlannerSkillSafety.usable(functions))continue
            if(functions.any{it.optString("funcType").contains("Np",true)&&it.optString("funcType")!="gainNp"&&!PlannerSkillSafety.isEnemyCharge(it)})continue
            val before=out.size
            for(f in functions){
                if(f.optString("funcType") !in setOf("addState","addStateShort")||f.optString("funcTargetTeam") !in setOf("player","playerAndEnemy"))continue
                val target=f.optString("funcTargetType");if(target !in setOf("self","ptAll","ptOne","ptOther"))continue
                if(!listOf("functvals","funcquestTvals","funcGroup").all{empty(f,it)})continue
                val buffs=f.optJSONArray("buffs")?:continue
                if(buffs.length()!=1)continue
                val type=PublicBuffReference.kind(buffs.getJSONObject(0))?:continue
                val v=f.optJSONArray("svals")?.optJSONObject(level-1)?:continue
                if(v.keys().asSequence().any{it !in setOf("Rate","Value","Turn","Count")})continue
                val raw=v.optInt("Value",-1);val turns=v.optInt("Turn",-1)
                if(v.optInt("Rate",-1)!=1000||v.optInt("Count",0)!=-1||raw !in 1..1000||turns !in 1..6)continue
                out+=BasicBuff(n,target,type,raw/10.0,turns)
            }
            // Do not emit a skill without its required target selection.
            if(functions.any{it.optString("funcTargetType")=="ptOne"&&it.optString("funcTargetTeam")!="enemy"}&&out.drop(before).none{it.target=="ptOne"}&&functions.none{it.optString("funcType")=="gainNp"&&it.optString("funcTargetType")=="ptOne"&&it.optString("funcTargetTeam")=="player"}){
                while(out.size>before)out.removeAt(out.lastIndex)
            }
        }
        return out
    }
}
data class TimedCarrySkill(val label:String,val charge:Int,val buffs:List<BasicBuff>,val actor:String?=null,val slot:Int?=null,val target:String?=null,val cooldown:Int?=null){
    init{require(cooldown==null||cooldown in 1..20);require(label.isNotBlank()&&charge in 0..300&&(charge>0||buffs.isNotEmpty()))}
}
data class TimedCarryResult(val sequence:CarrySequence?,val limited:Boolean)
/** Beam search of a single-carry NP-only model. Known natural cooldowns may recur; unknown cooldowns remain single-use. No assumed cooldown reduction. */
object TimedCarryPlanner{
    private data class Node(val wave:Int,val hp:List<Int>,val usedAt:List<Int>,val steps:List<CarryTurn>,val margin:Long,val np:Int)
    private data class Key(val wave:Int,val hp:List<Int>,val usedAt:List<Int>,val np:Int)
    fun search(q:QuestWaves,base:List<List<Int>>,initial:Int,skills:List<TimedCarrySkill>,budget:Int=8192,baseAtkBuff:Double=0.0,baseNpBuff:Double=0.0,card:NpCard?=null,baseCardBuff:Double=0.0,refund:PublicNpRefund?=null,enemyRates:List<List<Double?>>?=null,baseGainBuff:Double=0.0):TimedCarryResult{
        require(skills.size<=12&&initial in 0..300&&budget in 1..32768)
        require(base.size==3&&base.indices.all{base[it].size==q.hp[it].size&&base[it].all{d->d>=0}})
        val total=skills.sumOf{it.charge}+initial
        val canRefund=refund!=null&&enemyRates!=null
        val canReuse=skills.any{it.cooldown!=null&&it.cooldown<=5}
        val dynamic=canRefund||canReuse
        if(canRefund)require(enemyRates!!.size==3&&enemyRates.indices.all{enemyRates[it].size==q.hp[it].size})
        if(!dynamic&&total<300)return TimedCarryResult(null,false)
        val full=(1 shl skills.size)-1
        var beam=listOf(Node(0,q.hp.first(),List(skills.size){-1},emptyList(),Long.MAX_VALUE,initial))
        var visited=0;var limited=false
        for(turn in 0 until if(dynamic)6 else minOf(6,total/100)){
            val next=linkedMapOf<Key,Node>();val wins=mutableListOf<Node>()
            for(n in beam){
                val used=n.usedAt.indices.filter{i->n.usedAt[i]>=0&&(skills[i].cooldown==null||turn-n.usedAt[i]<skills[i].cooldown!!)}.sumOf{1 shl it}
                val remaining=full xor used
                val before=n.np
                var sub=remaining
                while(true){
                    if(++visited>budget)return TimedCarryResult(wins.minByOrNull{it.steps.sumOf{s->s.charges.size}}?.let{CarrySequence(it.steps,it.margin)},true)
                    val chosen=skills.indices.filter{(sub and (1 shl it))!=0}
                    val np=before+chosen.sumOf{skills[it].charge}
                    if(np>=100){
                        val usedAt=n.usedAt.mapIndexed{i,v->if(i in chosen)turn else v}
                        val active=skills.flatMapIndexed{i,s->s.buffs.filter{usedAt[i]>=0&&turn-usedAt[i]<it.turns}}
                        val atk=active.filter{it.type=="upAtk"}.sumOf{it.percent}
                        val power=active.filter{it.type=="upNpdamage"}.sumOf{it.percent}
                        val atkFactor=(1+(baseAtkBuff+atk).coerceAtMost(400.0)/100)/(1+baseAtkBuff/100)
                        val npFactor=(1+(baseNpBuff+power).coerceAtMost(500.0)/100)/(1+baseNpBuff/100)
                        val cardPower=active.filter{card!=null&&it.type==PublicBuffReference.cardKind(card)}.sumOf{it.percent}
                        val cardFactor=(1+(baseCardBuff+cardPower).coerceAtMost(400.0)/100)/(1+baseCardBuff/100)
                        val damage=base[n.wave].map{(it*atkFactor*npFactor*cardFactor).toLong().coerceAtMost(Int.MAX_VALUE.toLong()).toInt()}
                        val hp=n.hp.mapIndexed{i,h->(h-damage[i]).coerceAtLeast(0)}
                        val clear=hp.all{it==0}
                        val wave=if(clear)n.wave+1 else n.wave
                        val margin=if(clear)minOf(n.margin,n.hp.indices.filter{n.hp[it]>0}.minOf{damage[it].toLong()-n.hp[it]})else n.margin
                        val gain=active.filter{it.type=="upDropnp"}.sumOf{it.percent}
                        val returned=if(canRefund)refund!!.percent(enemyRates!![n.wave],n.hp,baseCardBuff+cardPower,baseGainBuff+gain)else 0
                        val step=CarryTurn(n.wave+1,chosen.map{i->
                            val s=skills[i]
                            CarryCharge(s.label+(if(s.buffs.isEmpty())"" else " / "+s.buffs.joinToString{PublicBuffReference.label(it.type)+"+"+it.percent+"% "+it.turns+"T"}),s.charge,s.actor,s.slot,s.target)
                        },np,returned)
                        val candidate=Node(wave,if(wave==3)emptyList()else if(clear)q.hp[wave]else hp,usedAt,n.steps+step,margin,returned)
                        if(wave==3)wins+=candidate else {
                            val left=skills.indices.filter{usedAt[it]<0}.sumOf{skills[it].charge}
                            if(canReuse||(canRefund&&left+returned>=100)||(!dynamic&&left>=100*(3-wave)))next.putIfAbsent(Key(wave,candidate.hp,usedAt,returned),candidate)
                        }
                    }
                    if(sub==0)break
                    sub=(sub-1) and remaining
                }
            }
            if(wins.isNotEmpty()){
                val win=wins.sortedWith(compareBy<Node>{it.steps.sumOf{s->s.charges.size}}.thenByDescending{it.margin}).first()
                return TimedCarryResult(CarrySequence(win.steps,win.margin),limited)
            }
            val sorted=next.values.sortedWith(compareByDescending<Node>{it.wave}.thenBy{it.hp.sumOf{h->h.toLong()}}.thenByDescending{n->n.np+skills.indices.filter{n.usedAt[it]<0}.sumOf{skills[it].charge}})
            if(sorted.size>24)limited=true
            beam=sorted.take(24)
            if(beam.isEmpty())break
        }
        return TimedCarryResult(null,limited)
    }
}
