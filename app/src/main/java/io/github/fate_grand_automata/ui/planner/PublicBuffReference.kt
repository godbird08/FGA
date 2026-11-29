package io.github.fate_grand_automata.ui.planner

import org.json.JSONObject

/** Match the public schema, never infer trait-conditional effects from their descriptions. */
object PublicBuffReference {
    val kinds=setOf("upAtk","upNpdamage","cardArts","cardBuster","cardQuick","upDropnp")
    fun cardKind(card:NpCard)=when(card){NpCard.ARTS->"cardArts";NpCard.BUSTER->"cardBuster";NpCard.QUICK->"cardQuick"}
    fun label(kind:String)=when(kind){"upAtk"->"攻撃";"upNpdamage"->"宝具威力";"upDropnp"->"NP獲得量";"cardArts"->"Arts";"cardBuster"->"Buster";"cardQuick"->"Quick";else->kind}
    private fun traits(b:JSONObject,key:String):Map<Int,String>?{
        if(!b.has(key)||b.isNull(key))return emptyMap()
        val a=b.optJSONArray(key)?:return null
        val m=linkedMapOf<Int,String>()
        for(i in 0 until a.length()){
            val x=a.optJSONObject(i)?:return null
            val id=x.optInt("id",0);val name=x.optString("name")
            if(id<=0||name.isBlank()||x.optBoolean("negative")||m.put(id,name)!=null)return null
        }
        return m
    }
    fun kind(b:JSONObject):String?{
        if(b.optInt("buffGroup",0)!=0)return null
        if(b.has("script")&&!b.isNull("script")){
            val s=b.optJSONObject("script")?:return null
            if(s.length()!=0&&(s.keys().asSequence().toSet()!=setOf("ProgressSelfTurn")||s.optInt("ProgressSelfTurn",-1)!=1))return null
        }
        val t=traits(b,"tvals")?:return null
        val self=traits(b,"ckSelfIndv")?:return null
        if(traits(b,"ckOpIndv")?.isEmpty()!=true)return null
        val tags=traits(b,"vals")?:return null
        val base=mapOf(3004 to "buffPositiveEffect",3006 to "buffIncreaseDamage")
        val type=b.optString("type")
        val allowed=when(type){
            "upAtk"->base+(3027 to "buffAtkUp")
            "upNpdamage"->base+(3030 to "buffNpDamageUp")
            "upDropnp"->mapOf(3004 to "buffPositiveEffect",3084 to "unknown")
            "upCommandall"->{
                val card=mapOf(4001 to "cardArts",4002 to "cardBuster",4003 to "cardQuick").entries.singleOrNull{self==mapOf(it.key to it.value)}?:return null
                if(t!=mapOf(5000 to "canBeInBattle",card.key to card.value))return null
                val tag=when(card.key){4001->3092 to "artsBuff";4002->3093 to "busterBuff";else->3094 to "quickBuff"}
                if(tags[tag.first]!=tag.second||tags.any{(k,v)->(base+tag)[k]!=v})return null
                return card.value
            }
            else->return null
        }
        if(t.isNotEmpty()||self.isNotEmpty()||tags.any{(k,v)->allowed[k]!=v})return null
        return type
    }
}
