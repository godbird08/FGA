package io.github.fate_grand_automata.ui.planner

import org.json.JSONArray
import org.json.JSONObject

/** Selected owned Mystic Code; only verified, deterministic positive effects are modeled. */
data class MysticCodeSpec(val id:Long,val name:String,val level:Int){
    init{require(id>0&&name.isNotBlank()&&name.length<=300&&level in 1..10)}
    fun encode()=JSONObject().put("id",id).put("name",name).put("level",level).toString()
    fun support(x:JSONObject):CarrySupport{
        require(x.optLong("id")==id&&x.optString("name")==name&&level<=x.optInt("maxLv",10))
        val raw=x.getJSONArray("skills");require(raw.length()==3)
        val skills=JSONArray()
        val ids=(0..2).map{i->
            val s=JSONObject(raw.getJSONObject(i).toString()).put("num",i+1)
            // Master buffs use 5000 (500%) for deterministic success, in addition to 1000.
            val functions=s.getJSONArray("functions")
            for(j in 0 until functions.length()){
                val f=functions.getJSONObject(j)
                if(f.optString("funcType") in setOf("addState","addStateShort")){
                    val vals=f.optJSONArray("svals")?:continue
                    for(k in 0 until vals.length()){
                        val v=vals.getJSONObject(k)
                        if(v.optInt("Rate")==5000)v.put("Rate",1000)
                    }
                }
            }
            skills.put(s);s.getLong("id")
        }
        val root=JSONObject().put("id",id).put("name",name).put("skills",skills)
        val a=OwnedAttacker(name,1,1,List(3){level}.joinToString("/"),null,null,null,List(3){null},details=ServantDetails(skillIds=ids))
        val charge=IntegratedAutoPlan.chargeReference(a,root)
        val buffs=BasicBuffReference.inspect(a,root,charge.usableSlots)
        return CarrySupport(ACTOR,0,charge.copy(effects=charge.effects.filter{it.target in setOf("ptAll","ptOne")}),buffs.filter{it.target in setOf("ptAll","ptOne")})
    }
    companion object{
        const val ACTOR="魔術礼装"
        fun decode(raw:String):MysticCodeSpec{
            require(raw.length<=2000)
            val x=JSONObject(raw)
            return MysticCodeSpec(x.getLong("id"),x.getString("name"),x.getInt("level"))
        }
    }
}
