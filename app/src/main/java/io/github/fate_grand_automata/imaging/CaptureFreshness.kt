package io.github.fate_grand_automata.imaging

/** Receipt-age guard for reused frames; not evidence of the current screen's contents. */
class CaptureFreshness(private val maxAgeMs:Long){
    init{require(maxAgeMs>0)}
    private var last:Long?=null
    fun received(now:Long){require(now>=0);last=now}
    fun canReuse(now:Long):Boolean=last?.let{now>=it&&now-it<=maxAgeMs}?:false
}
