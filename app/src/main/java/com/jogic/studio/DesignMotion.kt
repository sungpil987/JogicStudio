package com.jogic.studio

/** Active templates share a single project clock. Retired templates remain compatible. */
internal val TemplateStyle.usesPageMotion get()=availableForNew && !isVideo
internal val TemplateStyle.usesDesignMotion get()=availableForNew

internal fun TemplateDraft.motionBackground():Int=when(style) {
    TemplateStyle.VINYL -> 0xffeedcc3.toInt()
    TemplateStyle.VIDEO_CINEMA -> 0xffe8e0ce.toInt()
    TemplateStyle.CUSTOM,TemplateStyle.VIDEO_CUSTOM -> custom.background
    TemplateStyle.VS -> 0xff171717.toInt()
    TemplateStyle.VIDEO -> 0xff101010.toInt()
    else -> PicksMotion.BACKGROUND
}
internal fun TemplateDraft.motionTitleText(index:Int=0)=if(style==TemplateStyle.VINYL)vinylRenderedText(index,TextRole.TITLE) else renderedSlot(index,TextSlot.TITLE)
internal fun TemplateDraft.motionFrame(index:Int,localMs:Long):PicksMotion.Frame {
    val frame=PicksMotion.frame(cards.map { it.durationMs },index,localMs)
    // An intentionally hidden title must not leave the user looking at an empty intro.
    return if(motionTitleText(index).isBlank()) frame.copy(titleProgress=1f,reveal=1f) else frame
}
internal fun TemplateDraft.waveCard(index:Int):TemplateCard {
    val card=cards[index]
    return if(style.isVideo)card.copy(audio=if(card.videoHasAudio)card.video else "",startMs=card.videoTrimStartMs,fadeInMs=0L,fadeOutMs=0L) else card
}
internal fun TemplateDraft.coverWindow(index:Int):VideoGeometry.Window?=when(style) {
    TemplateStyle.PICKS -> VideoGeometry.Window(65f,480f,840f,840f)
    TemplateStyle.VS -> VideoGeometry.Window(65f+index*440f,557f,413f,413f)
    TemplateStyle.VINYL -> VinylGeometry.forSleeve(vinylSleeve).let { if(!vinylSleeve)null else VideoGeometry.Window(it.sleeveX,it.sleeveY,it.sleeveSize,it.sleeveSize) }
    TemplateStyle.CUSTOM -> custom.box(CustomLayer.COVER).let { if(it.visible)VideoGeometry.window(it) else null }
    else -> null
}
internal fun TemplateDraft.progressWindow():VideoGeometry.Window?=when(style) {
    TemplateStyle.PICKS -> VideoGeometry.Window(65f,1680f,840f,8f)
    TemplateStyle.VS -> VideoGeometry.Window(65f,1787f,840f,8f)
    TemplateStyle.VINYL -> VideoGeometry.Window(65f,VinylWaveLayout.BASELINE,840f,8f)
    TemplateStyle.VIDEO,TemplateStyle.VIDEO_CINEMA -> VideoGeometry.Window(65f,1810f,950f,8f)
    TemplateStyle.CUSTOM,TemplateStyle.VIDEO_CUSTOM -> custom.box(CustomLayer.PROGRESS).let {
        if(it.visible)VideoGeometry.Window(it.left,it.top+it.height/2f-4f,it.width,8f) else null
    }
    else -> null
}
