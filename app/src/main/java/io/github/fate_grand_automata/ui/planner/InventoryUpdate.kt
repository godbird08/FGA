package io.github.fate_grand_automata.ui.planner

data class InventoryDiff(val roster:String,val ce:String,val changes:List<String>)
/** Exact name/variant only. Question mark keeps old data. Changed inputs invalidate damage. */
object InventoryUpdate {
    private fun rows(raw:String)=raw.lineSequence().map{it.trim()}.filter{it.isNotEmpty()&&!it.startsWith("#")}.map{it.split('|').map(String::trim)}.toList()
    fun preview(roster:String,ce:String,servantPatch:String,cePatch:String):InventoryDiff {
        require(servantPatch.length+cePatch.length<=100_000)
        val old=PlannerText.roster(roster)
        val oldCe=PlannerText.ce(ce)
        require(old.map{it.name}.distinct().size==old.size && oldCe.map{it.name}.distinct().size==oldCe.size)
        val sv=old.associateBy{it.name}.toMutableMap()
        val eq=oldCe.associateBy{it.name}.toMutableMap()
        val report=mutableListOf<String>()
        val sr=rows(servantPatch);val er=rows(cePatch)
        require(sr.all{it.size==5}&&er.all{it.size==3}){"列数不正"}
        require(sr.map{it[0]}.distinct().size==sr.size&&er.map{it[0]}.distinct().size==er.size){"同じ名前の更新が重複"}
        for(f in sr){
            val name=f[0];val a=sv[name]
            fun num(i:Int,previous:Int?)=if(f[i]=="?")previous else f[i].toInt()
            val level=requireNotNull(num(1,a?.level)){"新規騎のLvが必要："+name}
            val np=requireNotNull(num(2,a?.np)){"新規騎の宝具Lvが必要："+name}
            val skills=if(f[3]=="?")a?.skills?:"?/?/?" else f[3].split('/').also{require(it.size==3)}.mapIndexed{i,s->if(s=="?")a?.skills?.split('/')?.get(i)?:"?" else s}.joinToString("/")
            val changedSkills=a!=null&&skills!=a.skills
            val next=OwnedAttacker(name,level,np,skills,if(changedSkills)null else a?.self,num(4,a?.append),if(changedSkills)null else a?.target,a?.lowerDamage?:List(3){null},if(changedSkills)null else a?.party)
            if(next!=a){
                report+=name+"："+(a?.let{"Lv "+it.level+" / 宝具 "+it.np+" / "+it.skills+" / 装填 "+(it.append?:"?") }?:"新規")+" → Lv "+level+" / 宝具 "+np+" / "+skills+" / 装填 "+(next.append?:"?")+(if(changedSkills)"（NP効果は再確認）" else "")
                sv[name]=next
            }
        }
        for(f in er){
            val name=f[0];val a=eq[name]
            val initial=if(f[1]=="?")requireNotNull(a?.initial){"新規礼装の初期NPが必要："+name} else f[1].toInt()
            val count=if(f[2]=="?")requireNotNull(a?.count){"新規礼装の枚数が必要："+name} else f[2].toInt()
            if(count==0){
                require(a!=null){"未登録の礼装は削除できません："+name}
                report+=name+"：所持 "+a.count+"枚 → 0枚（登録から削除）"
                eq.remove(name)
                continue
            }
            val next=OwnedCe(name,initial,count)
            if(next!=a){report+=name+"："+(a?.let{"初期NP "+it.initial+" / "+it.count+"枚"}?:"新規")+" → 初期NP "+initial+" / "+count+"枚";eq[name]=next}
        }
        if(report.isEmpty())return InventoryDiff(roster,ce,emptyList())
        require(sv.size<=PartySearch.MAX_SERVANTS&&eq.size<=PartySearch.MAX_CE){"所持データ登録上限（500騎・1000種）を超えています"}
        fun n(x:Int?)=x?.toString()?:"?"
        val out=sv.values.joinToString("\n"){a->listOf(a.name,a.level,a.np,a.skills,n(a.self),n(a.append),n(a.target),"?","?","?",n(a.party)).joinToString("|")}
        val outCe=eq.values.joinToString("\n"){a->a.name+"|"+a.initial+"|"+a.count}
        PlannerText.roster(out);PlannerText.ce(outCe)
        return InventoryDiff(out,outCe,report)
    }
}
