package com.jogic.studio

/** Timing lives inside the current clips, so audio trims and the per-card clip limit are unchanged. */
internal object PicksMotion {
    val BACKGROUND=0xff141414.toInt()
    const val HOLD_MS=1200L
    const val REVEAL_MS=420L
    const val SWIPE_MS=440L
    data class Frame(val index:Int,val localMs:Long,val titleProgress:Float,val reveal:Float,val swipe:Float)
    private fun ease(x:Float):Float { val t=x.coerceIn(0f,1f);return t*t*(3-2*t) }
    fun introEnd(duration:Long)=minOf(HOLD_MS+REVEAL_MS,duration/2)
    fun frame(durations:List<Long>,index:Int,localMs:Long):Frame {
        val length=durations[index]
        val local=localMs.coerceIn(0L,length)
        val end=introEnd(length)
        val hold=minOf(HOLD_MS,end*3/4)
        val reveal=if(index!=0)1f else ease((local-hold).toFloat()/(end-hold).coerceAtLeast(1))
        val swipeLength=minOf(SWIPE_MS,length/3).coerceAtLeast(1)
        val swipe=if(index==durations.lastIndex)0f else ease((local-(length-swipeLength)).toFloat()/swipeLength)
        return Frame(index,local,reveal,reveal,swipe)
    }
}
