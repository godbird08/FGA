package io.github.fate_grand_automata.ui.skill_maker
import android.content.Context
import io.github.fate_grand_automata.ui.planner.*
import org.json.JSONObject

/** Read-only visual import from the bundled public catalog. Images are retrieved only
 * on an explicit user request, via the existing bounded local asset cache. */
object PlanningVisualReference{
    fun catalog(context:Context)=context.assets.open("planner_reference.json").bufferedReader().use{IntegratedAutoPlan.catalog(it.readText())}
    fun servant(c:IntegratedAutoPlan.Catalog,name:String,id:Long?)=c.servants.singleOrNull{it.optString("name")==name&&(id==null||it.optLong("id")==id)}
    fun ce(c:IntegratedAutoPlan.Catalog,name:String,id:Long?)=c.equipment.singleOrNull{if(id==null)it.optString("name")==name else it.optLong("id")==id}
    private fun asset(context:Context,url:String):String=if(url.isBlank())"" else runCatching{AtlasVisual.localAsset(context,url)}.getOrDefault("")
    fun portrait(context:Context,x:JSONObject?)=asset(context,x?.optString("portrait").orEmpty())
    fun profile(context:Context,c:IntegratedAutoPlan.Catalog,m:SlotMember,a:OwnedAttacker?,previous:VisualProfile):VisualProfile{
        val owned=a.takeUnless{m.support}
        val x=servant(c,m.name,m.svtId?:owned?.details?.id)
        val old=if(previous.name==m.name)previous else VisualProfile()
        val detail=((if(m.support)"フレンド / "+m.skillLevels.joinToString("/")+" / " else owned?.let{"Lv."+it.level+" / 宝具"+it.np+" / "+it.skills+" / "}.orEmpty())+m.ce).take(200)
        if(x==null)return old.copy(name=m.name.take(100),detail=detail)
        val ar=x.optJSONArray("skills")
        val all=List(ar?.length()?:0){i->ar!!.getJSONObject(i)}
        val skills=(1..3).map{n->
            val id=m.skillIds.getOrNull(n-1)?:owned?.details?.skillIds?.getOrNull(n-1)
            all.filter{it.optInt("num")==n&&(id==null||it.optLong("id")==id)}.distinctBy{it.optLong("id")}.singleOrNull()
        }
        val ns=x.optJSONArray("noblePhantasms")
        val npId=owned?.details?.npId
        val np=List(ns?.length()?:0){i->ns!!.getJSONObject(i)}.filter{npId==null||it.optLong("id")==npId}.distinctBy{it.optLong("id")}.singleOrNull()
        return VisualProfile(m.name.take(100),detail,portrait(context,x).ifBlank{old.portrait},
            skills.mapIndexed{i,v->v?.optString("name")?.take(100)?:"S"+(i+1)+" 強化未確認"},
            skills.map{v->v?.optString("detail")?.take(500)?:"強化状態の確認が必要"},
            skills.map{v->asset(context,v?.optString("icon").orEmpty())},
            np?.optString("name")?.take(100)?:"宝具強化状態未確認",np?.optString("detail")?.take(500).orEmpty(),asset(context,np?.optString("icon").orEmpty()))
    }
}
