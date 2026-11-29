package io.github.fate_grand_automata.ui.planner

import org.json.JSONObject

/** Public passive CE effects; the chosen copy's owned Lv/limit break still comes from inventory.
 * Only unconditional, permanent, self-targeted NP start / attack / NP damage are modeled.
 * Event bonuses, card buffs, HP drain, overcharge and triggered effects are explicitly omitted. */
data class CeEffects(val initialNp:Int=0,val attack:Double=0.0,val npDamage:Double=0.0,val notes:List<String> = emptyList()){
    init{require(initialNp in 0..100 && attack in 0.0..400.0 && npDamage in 0.0..500.0)}
}
object CeReference {
    private fun empty(x:JSONObject,k:String)=!x.has(k)||x.isNull(k)||x.optJSONArray(k)?.length()==0||x.optJSONObject(k)?.length()==0
    private fun eligible(s:JSONObject,lb:Int):Boolean =
        s.optString("type")=="passive" && s.optInt("condLimitCount",-1) in 0..lb &&
        listOf("condQuestId","condQuestPhase","condLv").all{s.optInt(it,-1)==0} &&
        listOf("actIndividuality","extraPassive","skillAdd").all{empty(s,it)}
    fun inspect(x:JSONObject,lb:Int?):CeEffects?{
        val skills=x.optJSONArray("skills")?:return null
        require(lb==null||lb in 0..4)
        val source=(0 until skills.length()).map{skills.getJSONObject(it)}
        fun resolve(limit:Int):CeEffects{
            val notes=mutableListOf<String>()
            val permanent=source.filter{s->
                val bindings=s.optJSONArray("skillSvts")
                if(bindings==null||bindings.length()!=1){notes+="礼装スキルの適用条件未確認";false}
                else{
                    val b=bindings.getJSONObject(0)
                    val event=b.optInt("eventId",-1)
                    if(event!=0){notes+="イベント限定効果は未加算";false}
                    else if(b.optLong("svtId")!=x.optLong("id")||b.optInt("num")!=s.optInt("num")||
                        b.optInt("condLimitCount",-1)!=s.optInt("condLimitCount",-2)||
                        listOf("condQuestId","condQuestPhase","condLv").any{b.optInt(it,-1)!=0}||
                        !empty(b,"releaseConditions")||!empty(b,"script")){
                        notes+="礼装スキルの適用条件未確認";false
                    }else true
                }
            }
            var initial=0;var atk=0.0;var power=0.0
            for((_,versions) in permanent.groupBy{it.optInt("num",-1)}){
                val candidates=versions.filter{eligible(it,limit)}
                val max=candidates.maxOfOrNull{it.optInt("priority",-1)}
                val s=candidates.singleOrNull{it.optInt("priority",-1)==max}
                if(s==null){notes+="礼装スキルの版が未確定";continue}
                val fs=s.optJSONArray("functions")?:continue
                for(i in 0 until fs.length()){
                    val f=fs.getJSONObject(i)
                    val type=f.optString("funcType")
                    val v=f.optJSONArray("svals")?.let{if(it.length()==1)it.optJSONObject(0)else null}
                    val allowed=v!=null&&v.optInt("Rate",-1)==1000&&v.keys().asSequence().all{it in setOf("Rate","Value","Turn","Count")}&&
                        f.optString("funcTargetType")=="self"&&listOf("functvals","funcquestTvals","funcGroup").all{empty(f,it)}
                    if(!allowed||v==null){notes+="条件付き礼装効果: "+type;continue}
                    val value=v.optInt("Value",-1)
                    if(type=="gainNp"&&f.optString("funcTargetTeam")=="player"&&empty(f,"buffs")&&
                        v.optInt("Turn",0)==0&&v.optInt("Count",0)==0&&value in 0..10000&&value%100==0){
                        initial+=value/100;continue
                    }
                    if(type!="addStateShort"||f.optString("funcTargetTeam") !in setOf("player","playerAndEnemy")||
                        v.optInt("Turn",0)!=-1||v.optInt("Count",0)!=-1||value !in 1..1000){
                        notes+="未対応礼装効果: "+type;continue
                    }
                    val buffs=f.optJSONArray("buffs")
                    val b=buffs?.let{if(it.length()==1)it.optJSONObject(0)else null}
                    if(b==null){notes+="礼装バフ未確認";continue}
                    val kind=b.optString("type")
                    val script=b.optJSONObject("script")
                    if(kind !in setOf("upAtk","upNpdamage")||b.optInt("buffGroup",0)!=0||
                        !listOf("tvals","ckSelfIndv","ckOpIndv").all{empty(b,it)}||
                        (!empty(b,"script")&&(script==null||script.keys().asSequence().toSet()!=setOf("ProgressSelfTurn")||script.optInt("ProgressSelfTurn")!=1))){
                        notes+="未対応礼装バフ: "+kind;continue
                    }
                    val tags=b.optJSONArray("vals")
                    if(!empty(b,"vals")&&(tags==null||(0 until tags.length()).any{j->
                        val tag=tags.optJSONObject(j)
                        tag==null||tag.optLong("id")<=0||tag.optString("name") !in setOf("buffPositiveEffect","buffIncreaseDamage","buffAtkUp","buffNpDamageUp")
                    })){notes+="条件付き礼装バフ: "+kind;continue}
                    if(kind=="upAtk")atk+=value/10.0 else power+=value/10.0
                }
            }
            return CeEffects(initial.coerceAtMost(100),atk.coerceAtMost(400.0),power.coerceAtMost(500.0),notes.distinct())
        }
        if(lb!=null)return resolve(lb)
        val a=resolve(0);val b=resolve(4)
        return CeEffects(minOf(a.initialNp,b.initialNp),minOf(a.attack,b.attack),minOf(a.npDamage,b.npDamage),
            (a.notes+b.notes+"凸状態未確定: 未凸/凸の低い値").distinct())
    }
}
