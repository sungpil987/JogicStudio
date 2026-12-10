package com.jogic.studio

/** Source-video time is independent from the project's local playback clock. */
internal object VideoTrim {
    const val MIN_MS=1000L
    fun maxStart(sourceMs:Long)=(sourceMs-MIN_MS).coerceAtLeast(0)
    fun start(sourceMs:Long,requested:Long)=requested.coerceIn(0L,maxStart(sourceMs))
    fun length(sourceMs:Long,startMs:Long,requested:Long)=
        requested.coerceIn(MIN_MS,(sourceMs-startMs).coerceAtLeast(MIN_MS))
}
internal val TemplateCard.videoSourceMs:Long get()=if(sourceMs>0)sourceMs else durationMs+videoTrimStartMs
internal fun TemplateCard.withVideoTrimStart(requested:Long):TemplateCard {
    val source=videoSourceMs
    val start=VideoTrim.start(source,requested)
    val desired=if(videoTrimStartMs+durationMs==source) source-start else durationMs
    return copy(sourceMs=source,videoTrimStartMs=start,durationMs=VideoTrim.length(source,start,desired))
}
internal fun TemplateCard.withVideoTrimLength(requested:Long)=copy(durationMs=VideoTrim.length(videoSourceMs,videoTrimStartMs,requested))
