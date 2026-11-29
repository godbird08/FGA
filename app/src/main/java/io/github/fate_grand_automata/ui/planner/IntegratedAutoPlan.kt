package io.github.fate_grand_automata.ui.planner

import org.json.JSONArray
import org.json.JSONObject

/** Read-only, conservative BASE damage estimates. No game commands, no account access.
 * The model intentionally omits buffs, refund, passive/conditional effects and gimmicks. */
object IntegratedAutoPlan {
    data class Reference(val attacker:OwnedAttacker,val baseAtk:Int,val clazz:String,val attribute:String,
        val card:NpCard,val multiplier:Double,val charge:ChargeReference,val buffs:List<BasicBuff> = emptyList(),val classData:ClassReference?=null,val refund:PublicNpRefund?=null,val singleTarget:Boolean=false,val specialTrait:Int?=null,val specialMultiplier:Double=1.0)
    data class ClassReference(val attack:Map<String,Int>,val relation:Map<String,Map<String,Int>>){
        fun rate(c:String):Double?=attack[c]?.takeIf{it in 100..2000}?.div(1000.0)
        fun affinity(a:String,e:String):Double?=relation[a]?.get(e)?.takeIf{it in 0..5000}?.div(1000.0)
        fun supports(c:String)=rate(c)!=null&&relation[c]?.isNotEmpty()==true
    }
    data class Catalog(val servants:List<JSONObject>,val equipment:List<JSONObject>,val generated:Long,val classData:ClassReference?=null,val mysticCodes:List<JSONObject> = emptyList())
    private fun intMap(x:JSONObject)=x.keys().asSequence().mapNotNull{k->(x.opt(k) as? Number)?.toInt()?.let{k to it}}.toMap()
    private fun classReference(x:JSONObject):ClassReference{
        val rows=x.getJSONObject("relation")
        val ref=ClassReference(intMap(x.getJSONObject("attack")),rows.keys().asSequence().associateWith{k->intMap(rows.getJSONObject(k))})
        require(ref.rate("saber")==1.0&&ref.affinity("saber","lancer")==2.0&&ref.affinity("berserker","foreigner")==0.5){"公開クラス相性データ不整合"}
        return ref
    }
    data class Candidate(val plan:SlotPlan,val margin:Long?,val turns:Int=3,val bonus:Int=plan.rearBond)
    data class Result(val candidates:List<Candidate>,val examined:Int,val limited:Boolean,val notes:List<String>)
    private fun objects(a:JSONArray)=List(a.length()){a.getJSONObject(it)}
    fun catalog(raw:String):Catalog{
        require(raw.length<=45_000_000)
        val x=JSONObject(raw);require(x.getInt("version")==1)
        return Catalog(objects(x.getJSONArray("servants")),objects(x.getJSONArray("equipment")),x.getLong("generated"),x.optJSONObject("classes")?.let{classReference(it)},x.optJSONArray("mysticCodes")?.let{objects(it)}?:emptyList())
    }
    private fun exact(entries:List<JSONObject>,name:String,id:Long?):JSONObject? =
        entries.singleOrNull{if(id!=null)it.optLong("id")==id else it.optString("name")==name}
    private fun cost(x:JSONObject?)=x?.optInt("cost",-1)?.takeIf{it in 0..30}
    private fun growth(x:JSONObject,lv:Int):Int?{
        val a=x.optJSONArray("atkGrowth")?:return null
        if(a.optInt(0,-1)!=x.optInt("atkBase",-2))return null
        return a.optInt(lv-1,-1).takeIf{it>=0}
    }
    private val classes=setOf("saber","archer","lancer","rider","caster","assassin","berserker")
    private val strengths=mapOf("saber" to "lancer","lancer" to "archer","archer" to "saber","rider" to "caster","caster" to "assassin","assassin" to "rider")
    fun affinity(a:String,e:String):Double?{
        if(a !in classes||e !in classes)return null
        if(a=="berserker")return 1.5
        if(e=="berserker")return 2.0
        return if(strengths[a]==e)2.0 else if(strengths[e]==a)0.5 else 1.0
    }
    fun attribute(a:String,e:String):Double?{
        val aa=if(a=="man")"human" else a
        val ee=if(e=="man")"human" else e
        if(aa !in setOf("human","earth","sky","star","beast")||ee !in setOf("human","earth","sky","star","beast"))return null
        val strong=mapOf("human" to "sky","sky" to "earth","earth" to "human","star" to "beast","beast" to "star")
        return if(strong[aa]==ee)1.1 else if(strong[ee]==aa)0.9 else 1.0
    }
    fun chargeReference(a:OwnedAttacker,x:JSONObject):ChargeReference{
        require(x.optString("name")==a.name){"名前不一致"}
        val levels=a.skills.split('/').map{it.toIntOrNull()?.takeIf{n->n in 1..10}}
        require(levels.size==3){"スキルLv形式不一致"}
        val skills=objects(x.getJSONArray("skills"))
        val effects=mutableListOf<ChargeEffect>();val omitted=mutableListOf<String>()
        val cooldowns=MutableList<Int?>(3){null};val usable=mutableSetOf<Int>()
        for(n in 1..3){
            val level=levels[n-1]
            val chosen=a.details.skillIds[n-1]
            val variants=skills.filter{it.optInt("num")==n&&(chosen==null||it.optLong("id")==chosen)}.distinctBy{it.getLong("id")}
            val skill=variants.singleOrNull()
            if(level==null||skill==null){omitted+="S$n: Lv/強化状態未確定";continue}
            val fs=objects(skill.getJSONArray("functions"))
            val parsed=AtlasChargeReference.inspectSkill(skill,n,level)
            val buffs=BasicBuffReference.inspect(a,x,setOf(n))
            if(!PlannerSkillSafety.usable(fs)||parsed.omitted.isNotEmpty()||
                (fs.any{it.optString("funcTargetType")=="ptOne"&&it.optString("funcTargetTeam")!="enemy"}&&
                 parsed.effects.none{it.target=="ptOne"}&&buffs.none{it.target=="ptOne"})||
                (parsed.effects.isNotEmpty()&&parsed.effects.none{it.target=="ptOne"}&&buffs.any{it.target=="ptOne"})){
                omitted+="S$n: 未対応/対象選択あり（使用しない）";continue
            }
            effects+=parsed.effects;cooldowns[n-1]=parsed.cooldown;usable+=n
        }
        return ChargeReference(a.name,effects,omitted,levels.map{it?:1},cooldowns,usable)
    }
    fun reference(a:OwnedAttacker,x:JSONObject,classData:ClassReference?=null):Reference{
        require(x.optString("name")==a.name){"名前不一致"}
        val clazz=x.getString("className");require(classData?.supports(clazz)?: (clazz in classes)){"未対応クラス"}
        val attr=x.getString("attribute");require(attribute(attr,attr)!=null){"属性不明"}
        val atk=requireNotNull(growth(x,a.level)){"ATK成長値なし"}
        val ref=chargeReference(a,x)
        val nps=objects(x.getJSONArray("noblePhantasms")).filter{a.details.npId==null||it.optLong("id")==a.details.npId}.distinctBy{it.getLong("id")}
        require(nps.size==1){"宝具強化・再臨状態未確定"}
        val np=nps.single()
        // Atlas compact/public exports may use numeric card IDs; live nice responses use names.
        // NiceCard.json: 1=Arts, 2=Buster, 3=Quick. Reject unknown values rather than guess.
        val card=when(np.optString("card").lowercase(java.util.Locale.ROOT)){
            "1","arts"->NpCard.ARTS
            "2","buster"->NpCard.BUSTER
            "3","quick"->NpCard.QUICK
            else->error("宝具カード種別未対応")
        }
        val fs=objects(np.getJSONArray("functions"))
        val damaging=fs.filter{it.optString("funcType").startsWith("damageNp")}
        require(damaging.size==1){"通常攻撃宝具以外"}
        val f=damaging.single()
        require(f.optString("funcType") in setOf("damageNp","damageNpPierce","damageNpIndividual")&&f.optString("funcTargetType") in setOf("enemyAll","enemy")&&f.optString("funcTargetTeam") in setOf("enemy","playerAndEnemy")){"通常攻撃宝具以外"}
        val v=f.getJSONArray("svals").getJSONObject(a.np-1)
        require(v.optInt("Rate",-1)==1000&&v.optInt("Value",-1)>0){"倍率不明"}
        val traitNp=f.optString("funcType")=="damageNpIndividual"
        val fields=setOf("Rate","Value","Turn","Count")+(if(traitNp)setOf("Target","Correction")else emptySet())
        require(v.keys().asSequence().toSet().all{it in fields}){"特殊宝具倍率"}
        val trait=if(traitNp)v.optInt("Target",-1).also{require(it>0){"特攻対象不明"}}else null
        val special=if(traitNp)v.optInt("Correction",-1).also{require(it in 1000..5000){"特攻倍率不明"}}/1000.0 else 1.0
        require(listOf("functvals","funcquestTvals","funcGroup").none{(f.optJSONArray(it)?.length()?:0)>0}){"条件付き宝具"}
        require(fs.none{it.optString("funcType") in setOf("withdraw","replaceMember","transformServant","changeServant","movePosition","moveToLastSubmember","swapFieldPosition")}){"退場・交代宝具"}
        val append=a.append?:a.details.appendLevels.getOrNull(1)?.let{if(it==0)0 else if(it==10)20 else 9+it}
        return Reference(a.copy(self=ref.self.coerceAtMost(100),party=ref.party.coerceAtMost(100),target=ref.planTarget.coerceAtMost(100),other=ref.other.coerceAtMost(100),append=append?:0,lowerDamage=List(3){null},details=a.details.copy(cost=a.details.cost?:cost(x))),
            atk+(a.details.fouAtk?:0),clazz,attr,card,v.getInt("Value")/10.0,ref,BasicBuffReference.inspect(a,x,ref.usableSlots),classData,PublicNpRefund.from(np,card,a.np),f.optString("funcTargetType")=="enemy",trait,special)
    }
    fun damage(r:Reference,ce:OwnedCe,enemies:List<AtlasImport.EnemyReference>):List<Int>?{
        // Single-target NPs can only be used without an explicit enemy target when exactly one enemy exists.
        if(r.singleTarget&&enemies.size!=1)return null
        val classAtk=if(r.classData!=null)r.classData.rate(r.clazz)?:return null else when(r.clazz){"archer"->0.95;"lancer"->1.05;"caster","assassin"->0.9;"berserker"->1.1;else->1.0}
        return enemies.map{e->
            val enemy=e.clazz?:return null
            val aff=(if(r.classData!=null)r.classData.affinity(r.clazz,enemy) else affinity(r.clazz,enemy))?:return null
            val attr=attribute(r.attribute,e.attribute?:return null)?:return null
            NpDamage.calculate(DamageInput(r.baseAtk+(ce.details.atk?:0),r.multiplier,r.card,classAtk,aff,attr,ce.publicEffects?.card(r.card)?:0.0,ce.publicEffects?.attack?:0.0,0.0,ce.publicEffects?.npDamage?:0.0,0.0,0.0,if(r.specialTrait!=null&&e.traits?.contains(r.specialTrait)==true)r.specialMultiplier else 1.0,0,e.hp)).low.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        }
    }
    fun margin(r:Reference,ce:OwnedCe,enemies:List<AtlasImport.EnemyReference>):Long? =
        damage(r,ce,enemies)?.zip(enemies)?.minOfOrNull{(d,e)->d.toLong()-e.hp}
    fun search(owned:List<OwnedAttacker>,ces:List<OwnedCe>,quest:QuestWaves,enemies:List<AtlasImport.EnemyReference>,
               catalog:Catalog,cap:Int,bondMembers:List<BondMember>,bondEquipment:List<BondEquipment>,event:String="",bondFirst:Boolean=false,friends:List<FriendSupportSpec> = emptyList(),mystic:MysticCodeSpec?=null):Result{
        require(cap in 1..200)
        require((1..3).all{w->enemies.filter{it.wave==w}.map{it.hp}==quest.hp[w-1]}){"公開敵情報とHPが一致しません"}
        val notes=mutableListOf<String>()
        val allMembers=owned.mapNotNull{a->
            val c=a.details.cost?:cost(exact(catalog.servants,a.name,a.details.id))?:bondMembers.singleOrNull{it.name==a.name}?.cost
            c?.let{BondMember(a.name,it,bondMembers.singleOrNull{b->b.name==a.name}?.priority?:0)}
        }
        val allCe=ces.mapNotNull{c->
            val x=exact(catalog.equipment,c.name,c.details.id)
            val extra=bondEquipment.singleOrNull{it.name==c.name}
            val cost=c.details.cost?:cost(x)?:extra?.cost?:return@mapNotNull null
            val publicAtk=x?.let{growth(it,c.details.level?:1)}
            val atk=publicAtk?:c.details.atk?:0
            val effect=x?.let{CeReference.inspect(it,c.details.lb)}
            if(effect==null)notes+=c.name+"：公開礼装効果なし（保存値を使用）"
            else{
                if(c.initial!=effect.initialNp)notes+=c.name+"：初期NPを公開参照から "+effect.initialNp+"% に試算"
                if(effect.notes.isNotEmpty())notes+=c.name+"："+effect.notes.take(3).joinToString(" / ")
            }
            c.copy(initial=effect?.initialNp?:c.initial,details=c.details.copy(cost=cost,atk=atk),publicEffects=effect)
        }
        val equipment=allCe.map{c->val b=bondEquipment.singleOrNull{it.name==c.name};BondEquipment(c.name,c.details.cost!!,b?.bonus?:0,c.count,if(event.isBlank())0 else b?.eventDrop?:0)}
        val drops=equipment.associate{it.name to it.eventDrop}
        val references=owned.mapNotNull{a->
            val x=exact(catalog.servants,a.name,a.details.id)
            val r=runCatching{reference(a,requireNotNull(x){"公開名/ID未一致"},catalog.classData)}.getOrElse{
                notes+=a.name+"："+it.message.orEmpty();null
            }
            r?.charge?.omitted?.takeIf{it.isNotEmpty()}?.let{notes+=a.name+"："+it.joinToString(" / ")}
            r?.let{v->allMembers.singleOrNull{it.name==a.name}?.let{v.copy(attacker=v.attacker.copy(details=v.attacker.details.copy(cost=it.cost)))}}
        }
        if(references.isEmpty()||allCe.isEmpty())return Result(emptyList(),0,false,notes+listOf("計算対応の攻撃役・礼装が不足"))
        val support=owned.mapNotNull{a->
            val x=exact(catalog.servants,a.name,a.details.id)?:return@mapNotNull null
            val m=allMembers.singleOrNull{it.name==a.name}?:return@mapNotNull null
            runCatching{val ref=chargeReference(a,x);CarrySupport(a.name,m.cost,ref,BasicBuffReference.inspect(a,x,ref.usableSlots))}.getOrNull()
        }
        val borrowed=friends.take(10).mapNotNull{f->
            runCatching{f.asSupport(requireNotNull(exact(catalog.servants,f.name,f.id)))}.getOrElse{notes+="フレンド "+f.name+"："+it.message.orEmpty();null}
        }
        val master=mystic?.let{m->runCatching{m.support(requireNotNull(exact(catalog.mysticCodes,m.name,m.id)))}.getOrElse{notes+="魔術礼装："+it.message.orEmpty();null}}
        val carry=IntegratedCarrySearch.find(references,allCe,quest,enemies,support+borrowed,allMembers,equipment,cap,event,bondFirst,master,mystic)
        val joint=IntegratedJointSearch.find(references,allCe,quest,enemies,support+borrowed,allMembers,equipment,cap,event,bondFirst,master,mystic)
        val repeatCandidates=carry.candidates+joint.candidates
        if(references.size<3)return Result(repeatCandidates.sortedBy{it.turns}.take(5),carry.examined+joint.examined,carry.limited||joint.limited,notes+listOf("各1宝具の攻撃役3騎不足。連射・複数攻撃役候補を評価"))
        val ranked=references.sortedByDescending{it.baseAtk*it.multiplier*it.card.factor+1000*((it.attacker.self?:0)+(it.attacker.party?:0))}
        val selected=ranked.take(60)
        val equip=allCe.sortedWith(compareByDescending<OwnedCe>{drops[it.name]?:0}.thenByDescending{it.initial}.thenByDescending{it.details.atk?:0}.thenBy{it.details.cost}).take(60)
        val matrix=mutableMapOf<EquipDamageKey,Int>()
        for(r in selected)for(c in equip)for(w in 1..3){
            val m=margin(r,c,enemies.filter{it.wave==w})?:continue
            val hp=quest.hp[w-1].maxOrNull()!!
            matrix[EquipDamageKey(r.attacker.name,c.name,w)]=(hp.toLong()+m).coerceIn(0,Int.MAX_VALUE.toLong()).toInt()
        }
        if(matrix.isEmpty())return Result(repeatCandidates.sortedBy{it.turns}.take(5),carry.examined+joint.examined,carry.limited||joint.limited,notes+"敵クラス・属性が対応外")
        val search=PartySearch.search(selected.map{it.attacker},equip,quest,eventDrops=drops,damageByEquip=matrix,frontCost={a,c->
            a.indices.all{i->EquipDamageKey(a[i].name,c[i].name,i+1) in matrix} &&
            a.sumOf{it.details.cost!!}+c.sumOf{it.details.cost!!}<=cap
        })
        val result=search.options.mapNotNull{o->
            val front=o.attackers.sumOf{it.details.cost!!}+o.ces.sumOf{it.details.cost!!}
            val rear=BondPlanning.rear(o.attackers.map{it.name}.toSet(),o.ces.groupingBy{it.name}.eachCount(),allMembers,equipment,cap-front,preferBondBonus=bondFirst,preferEvent=event.isNotBlank())?:return@mapNotNull null
            val members=o.attackers.mapIndexed{i,a->SlotMember(a.name,o.ces[i].name)}+
                rear.members.mapIndexed{i,a->SlotMember(a.name,rear.equipment.getOrNull(i)?.name.orEmpty())}+SlotMember("フレンド（後衛）","要確認",true)
            val steps=mutableListOf<String>()
            val plannedSkills=mutableListOf<PlannedSkill>()
            o.attackers.forEachIndexed{i,a->
                val r=selected.first{it.attacker.name==a.name}
                r.charge.effects.filter{it.percent>0}.groupBy{it.skill}.forEach{(s,ef)->
                    val targetIndex=if(ef.any{it.target=="ptOne"})o.np.targets[i]else null
                    val target=targetIndex?.let{o.attackers[it].name}
                    plannedSkills+=PlannedSkill(i,s,targetIndex)
                    steps+="W1 "+a.name+" スキル"+s+(target?.let{" → "+it}?:"")+"（NP "+ef.joinToString{it.target+"+"+it.percent+"%"}+"）"
                }
            }
            o.attackers.forEachIndexed{i,a->steps+="W"+(i+1)+" "+a.name+" 宝具（計算NP "+o.np.totals[i]+"%）"}
            Candidate(SlotPlan(quest.name,members,3,front+rear.cost,event,rear.eventDrop+o.ces.sumOf{drops[it.name]?:0},rear.bonus,emptyList(),System.currentTimeMillis(),
                steps,"通常攻撃宝具（単体は敵1体Waveのみ）・即時NPの基本火力試算。バフ・ギミック・実戦未確認。",
                PlannedCommand.encode((1..3).map{w->PlannedTurn(w,if(w==1)plannedSkills else emptyList(),w-1)})),o.minMargin)
        }.sortedWith(compareByDescending<Candidate>{it.plan.drop}.thenByDescending{it.plan.rearBond}.thenByDescending{it.margin?:Long.MIN_VALUE})
        val combined=(result+repeatCandidates).sortedWith(compareBy<Candidate>{it.turns}.thenByDescending{it.plan.drop}.thenByDescending{if(bondFirst)it.bonus.toLong() else it.margin?:Long.MIN_VALUE}.thenBy{it.plan.steps.size})
        return Result(combined.take(5),search.examined+carry.examined+joint.examined,search.truncated||carry.limited||joint.limited||selected.size<references.size||equip.size<allCe.size,notes+listOf("計算対象 "+selected.size+"騎 / "+equip.size+"礼装（コスト確認 "+allMembers.size+"騎）"))
    }
}
