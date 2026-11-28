package io.github.fate_grand_automata.ui.planner

/** Local visual similarity, not identity verification. Same screen, crop and orientation required. */
object PartyImageMatch {
    const val WIDTH=96
    const val HEIGHT=48
    const val SIZE=WIDTH*HEIGHT
    fun distance(a:IntArray,b:IntArray):Double {
        require(a.size==SIZE && b.size==SIZE)
        var sum=0L
        for(i in a.indices){
            val x=a[i];val y=b[i]
            sum+=kotlin.math.abs((x shr 16 and 255)-(y shr 16 and 255))
            sum+=kotlin.math.abs((x shr 8 and 255)-(y shr 8 and 255))
            sum+=kotlin.math.abs((x and 255)-(y and 255))
        }
        return sum/(SIZE*3*255.0)
    }
    data class Candidate(val name:String,val distance:Double)
    fun rank(input:IntArray,refs:Map<String,IntArray>):List<Candidate> =
        refs.map{Candidate(it.key,distance(input,it.value))}.sortedBy{it.distance}
    /** Thresholds are provisional and never authorize game actions. */
    fun likely(ranked:List<Candidate>):Candidate? {
        val best=ranked.firstOrNull()?:return null
        if(best.distance>0.035)return null
        if(ranked.size>1 && ranked[1].distance-best.distance<0.015)return null
        return best
    }
}
