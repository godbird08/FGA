package io.github.fate_grand_automata.ui.planner

import org.json.JSONObject
import org.json.JSONArray

/** User-selected hypothetical friend support; never infer availability from the public catalog. */
data class FriendSupportSpec(val id:Long,val name:String,val levels:List<Int>,val skillIds:List<Long>,val ce:String=""){
    init{require(id>0&&name.isNotBlank()&&name.length<=300&&levels.size==3&&levels.all{it in 1..10}&&skillIds.size==3&&skillIds.all{it>0}&&skillIds.distinct().size==3&&ce.length<=300)}
    fun encode()=JSONObject().put("id",id).put("name",name).put("levels",JSONArray(levels)).put("skills",JSONArray(skillIds)).put("ce",ce).toString()
    fun asSupport(x:JSONObject):CarrySupport{
        require(x.optLong("id")==id&&x.optString("name")==name)
        val a=OwnedAttacker(name,1,1,levels.joinToString("/"),null,null,null,List(3){null},details=ServantDetails(id=id,skillIds=skillIds))
        val charge=IntegratedAutoPlan.chargeReference(a,x)
        return CarrySupport("フレンド: "+name,0,charge,BasicBuffReference.inspect(a,x,charge.usableSlots),this)
    }
    companion object{
        fun decode(raw:String):FriendSupportSpec{
            require(raw.length<=4000)
            val x=JSONObject(raw);val l=x.getJSONArray("levels");val s=x.getJSONArray("skills")
            require(l.length()==3&&s.length()==3)
            return FriendSupportSpec(x.getLong("id"),x.getString("name"),List(3){l.getInt(it)},List(3){s.getLong(it)},x.optString("ce"))
        }
    }
}
