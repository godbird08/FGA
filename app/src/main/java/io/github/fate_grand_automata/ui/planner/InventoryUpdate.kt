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
        require(sr.all{it.size in 5..6}&&er.all{it.size in 3..4}){"列数不正"}
        require(sr.map{it[0]}.distinct().size==sr.size&&er.map{it[0]}.distinct().size==er.size){"同じ名前の更新が重複"}
        for(f in sr){
            val name=f[0];val a=sv[name]
            fun num(i:Int,previous:Int?)=if(f[i]=="?")previous else f[i].toInt()
            val level=requireNotNull(num(1,a?.level)){"新規騎のLvが必要："+name}
            val np=requireNotNull(num(2,a?.np)){"新規騎の宝具Lvが必要："+name}
            val skills=if(f[3]=="?")a?.skills?:"?/?/?" else f[3].split('/').also{require(it.size==3)}.mapIndexed{i,s->if(s=="?")a?.skills?.split('/')?.get(i)?:"?" else s}.joinToString("/")
            val details=f.getOrNull(5)?.let{InventoryDetails.servant(it,a?.details?:ServantDetails())}?:a?.details?:ServantDetails()
            val changedSkills=a!=null&&(skills!=a.skills||details.skillIds!=a.details.skillIds)
            val changedAppend=a!=null&&details.appendLevels!=a.details.appendLevels
            val next=OwnedAttacker(name,level,np,skills,if(changedSkills)null else a?.self,num(4,if(changedAppend)null else a?.append),if(changedSkills)null else a?.target,a?.lowerDamage?:List(3){null},if(changedSkills)null else a?.party,details)
            if(next!=a){
                report+=name+"："+(a?.let{"Lv "+it.level+" / 宝具 "+it.np+" / "+it.skills+" / 装填 "+(it.append?:"?") }?:"新規")+" → Lv "+level+" / 宝具 "+np+" / "+skills+" / 装填 "+(next.append?:"?")+(if(changedSkills)"（NP効果は再確認）" else "")+(if(a?.details!=details)" / 追加情報 "+details.encode() else "")
                sv[name]=next
            }
        }
        for(f in er){
            val name=f[0];val a=eq[name]
            val initial=if(f[1]=="?")a?.initial?:0 else f[1].toInt()
            val count=if(f[2]=="?")requireNotNull(a?.count){"新規礼装の枚数が必要："+name} else f[2].toInt()
            if(count==0){
                require(a!=null){"未登録の礼装は削除できません："+name}
                report+=name+"：所持 "+a.count+"枚 → 0枚（登録から削除）"
                eq.remove(name)
                continue
            }
            val details=f.getOrNull(3)?.let{InventoryDetails.ce(it,a?.details?:CeDetails())}?:a?.details?:CeDetails()
            require(a!=null||f[1]!="?"||details.id!=null){"新規礼装は公開IDまたは初期NPが必要："+name}
            // The integrated planner resolves initial NP from the public CE ID and LB.
            // In the old manual planner, reset stale charge after a limit-break change.
            val safeInitial=if(a!=null&&a.details.lb!=details.lb&&f[1]=="?")0 else initial
            val next=OwnedCe(name,safeInitial,count,details)
            if(next!=a){report+=name+"："+(a?.let{"初期NP "+it.initial+" / "+it.count+"枚"}?:"新規")+" → 初期NP "+safeInitial+" / "+count+"枚"+(if(a?.details!=details)" / 追加情報 "+details.encode() else "");eq[name]=next}
        }
        if(report.isEmpty())return InventoryDiff(roster,ce,emptyList())
        require(sv.size<=PartySearch.MAX_SERVANTS&&eq.size<=PartySearch.MAX_CE){"所持データ登録上限（500騎・1000種）を超えています"}
        val out=sv.values.joinToString("\n"){a->PlannerText.formatRoster(a.copy(lowerDamage=List(3){null}))}
        val outCe=eq.values.joinToString("\n",transform=PlannerText::formatCe)
        PlannerText.roster(out);PlannerText.ce(outCe)
        return InventoryDiff(out,outCe,report)
    }
}
