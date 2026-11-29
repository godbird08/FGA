package io.github.fate_grand_automata.ui.planner
import java.text.Normalizer

/** Exact existing name and uniquely labelled fields only; never a confirmed update. */
object InventoryOcrCandidate {
    private fun compact(s:String)=Normalizer.normalize(s,Normalizer.Form.NFKC).replace(Regex("\\s+"),"")
    data class Candidate(val name:String,val level:Int?,val np:Int?,val skills:String?){
        fun patch()=listOf(name,level?.toString()?:"?",np?.toString()?:"?",skills?:"?","?").joinToString("|")
    }
    fun servant(raw:String,knownNames:List<String>):Candidate?{
        if(raw.length>10_000)return null
        val lines=raw.lineSequence().map(::compact).filter{it.isNotBlank()}.toList()
        val names=knownNames.filter{n->lines.any{it==compact(n)}}
        if(names.size!=1)return null
        fun unique(regex:Regex,range:IntRange):Int?{
            val hits=lines.mapNotNull{regex.matchEntire(it)?.groupValues?.get(1)?.toIntOrNull()}.distinct()
            return hits.singleOrNull()?.takeIf{it in range}
        }
        val level=unique(Regex("(?:Lv[.]?|レベル)[:：]?([0-9]{1,3})(?:/[0-9]{1,3})?",RegexOption.IGNORE_CASE),1..120)
        val np=unique(Regex("宝具(?:Lv[.]?|レベル)[:：]?([1-5])",RegexOption.IGNORE_CASE),1..5)
        val skill=lines.mapNotNull{Regex("スキル(?:Lv[.]?|レベル)[:：]?((?:10|[1-9])/(?:10|[1-9])/(?:10|[1-9]))",RegexOption.IGNORE_CASE).matchEntire(it)?.groupValues?.get(1)}.distinct().singleOrNull()
        if(level==null&&np==null&&skill==null)return null
        return Candidate(names.single(),level,np,skill)
    }
}
