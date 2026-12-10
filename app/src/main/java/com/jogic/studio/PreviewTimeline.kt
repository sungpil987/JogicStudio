package com.jogic.studio

/** One project clock, independent of source-media trim offsets. */
internal class PreviewTimeline(private val durations:List<Long>) {
    init { require(durations.isNotEmpty() && durations.all { it>0 }) }
    val total=durations.sum()
    data class Point(val index:Int,val localMs:Long)
    fun start(index:Int):Long=durations.take(index).sum()
    fun global(index:Int,localMs:Long):Long=start(index)+localMs.coerceIn(0,durations[index])
    fun locate(position:Long):Point {
        var remaining=position.coerceIn(0,total)
        for(i in durations.indices) {
            if(remaining<durations[i] || i==durations.lastIndex) return Point(i,remaining.coerceIn(0,durations[i]))
            remaining-=durations[i]
        }
        error("Empty preview timeline")
    }
}
