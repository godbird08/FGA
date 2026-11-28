package io.github.fate_grand_automata.scripts.modules

/** Bounds consecutive recognized retry screens in the outer battle loop only. */
class LoopSafety(private val retryLimit:Int=3) {
    init { require(retryLimit in 0..10) }
    private var retries=0
    fun allowRetry():Boolean {
        if(retries>=retryLimit)return false
        retries++
        return true
    }
    fun recognizedOtherScreen(){retries=0}
}
