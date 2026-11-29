package io.github.fate_grand_automata.ui.planner
import org.json.JSONArray
import org.json.JSONObject

data class SlotMember(val name:String,val ce:String,val support:Boolean=false,val svtId:Long?=null,val skillIds:List<Long> = emptyList(),val skillLevels:List<Int> = emptyList()){
    init{require(name.isNotBlank()&&name.length<=300&&ce.length<=300);require(svtId==null||svtId>0);require(skillIds.isEmpty()||skillIds.size==3&&skillIds.all{it>0});require(skillLevels.isEmpty()||skillLevels.size==3&&skillLevels.all{it in 1..10})}
}
data class SlotPlan(val quest:String,val members:List<SlotMember>,val unknownDamage:Int,val cost:Int,
                    val event:String,val drop:Int,val rearBond:Int,val targets:List<String>,val created:Long,val steps:List<String> = emptyList(),val model:String = "",val command:String = "",val mystic:MysticCodeSpec?=null){
    init{
        require(quest.isNotBlank()&&quest.length<=500&&members.size==6)
        require(members.count{it.support}==1)
        require(members.filterNot{it.support}.map{it.name}.distinct().size==5)
        require(unknownDamage in 0..3&&cost in 0..200&&drop in 0..600&&rearBond in 0..300)
        require(command.isEmpty()||PlannedCommand.isValid(command))
        require(steps.size<=60&&steps.all{it.length<=1000}&&model.length<=1000)
        require(event.length<=300&&targets.size<=3&&targets.all{it.length<=700}&&created>0)
    }
    fun checklist(slot:Int):List<String>{
        require(slot in 1..15)
        return listOf("PARTY "+slot+"・クエスト "+quest)+members.mapIndexed{i,m->
            (if(i<3)"前衛 " else "後衛 ")+(i%3+1)+"："+(if(m.support)"【フレンド】" else "")+m.name+" / "+m.ce.ifBlank{"礼装なし"}+(if(m.skillLevels.isNotEmpty())" / スキル "+m.skillLevels.joinToString("/")+" / ID "+m.skillIds.joinToString("/") else "")
        }+listOf("編成コスト "+cost,mystic?.let{"魔術礼装："+it.name+" Lv."+it.level+" / スキル・宝具順を確認"}?:"魔術礼装・スキル・宝具順を別途確認")
    }
}
object SlotPlanCodec{
    fun encode(p:SlotPlan):String=JSONObject().apply{
        put("version",1);put("quest",p.quest);put("unknownDamage",p.unknownDamage);put("cost",p.cost)
        put("event",p.event);put("drop",p.drop);put("rearBond",p.rearBond);put("created",p.created)
        put("targets",JSONArray(p.targets));put("steps",JSONArray(p.steps));put("model",p.model);put("command",p.command);put("mystic",p.mystic?.encode()?:JSONObject.NULL)
        put("members",JSONArray(p.members.map{m->JSONObject().put("name",m.name).put("ce",m.ce).put("support",m.support).put("svtId",m.svtId?:JSONObject.NULL).put("skillIds",JSONArray(m.skillIds)).put("skillLevels",JSONArray(m.skillLevels))}))
    }.toString()
    fun decode(raw:String):SlotPlan{
        require(raw.length<=30_000)
        val x=JSONObject(raw);require(x.getInt("version")==1)
        val a=x.getJSONArray("members");val t=x.getJSONArray("targets");val s=x.optJSONArray("steps")?:JSONArray()
        require(a.length()==6&&t.length()<=3)
        return SlotPlan(x.getString("quest"),(0 until a.length()).map{i->a.getJSONObject(i).let{SlotMember(it.getString("name"),it.getString("ce"),it.getBoolean("support"),it.optLong("svtId",-1).takeIf{v->v>0},it.optJSONArray("skillIds")?.let{a->List(a.length()){j->a.getLong(j)}}?:emptyList(),it.optJSONArray("skillLevels")?.let{a->List(a.length()){j->a.getInt(j)}}?:emptyList())}},
            x.getInt("unknownDamage"),x.getInt("cost"),x.getString("event"),x.getInt("drop"),x.getInt("rearBond"),
            (0 until t.length()).map{t.getString(it)},x.getLong("created"),(0 until s.length()).map{s.getString(it)},x.optString("model"),x.optString("command"),if(x.isNull("mystic"))null else MysticCodeSpec.decode(x.getString("mystic")))
    }
}
