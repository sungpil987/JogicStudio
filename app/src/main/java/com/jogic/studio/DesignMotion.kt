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
internal fun TemplateDraft.coverWindow(index:Int):VideoGeometry.Window? {
    if(style==TemplateStyle.VINYL && !vinylSleeve)return null
    if(style==TemplateStyle.CUSTOM)return if(custom.box(CustomLayer.COVER).visible)baseCoverWindow(index) else null
    return cards[index].mediaArea?.window() ?: baseCoverWindow(index)
}
/** Shared project-wide indicator placement. Unedited wave stays just above the bar. */
internal fun TemplateDraft.defaultProgressBox():LayerBox=when(style) {
    TemplateStyle.VINYL -> LayerBox(6,89,78,2)
    TemplateStyle.CUSTOM,TemplateStyle.VIDEO_CUSTOM -> defaultLayer(CustomLayer.PROGRESS)
    TemplateStyle.VIDEO,TemplateStyle.VIDEO_CINEMA -> LayerBox(6,96,88,2)
    else -> LayerBox(6,96,78,2)
}
internal fun TemplateDraft.indicatorBox(layer:CustomLayer):LayerBox {
    require(layer==CustomLayer.WAVE || layer==CustomLayer.PROGRESS)
    custom.layers[layer]?.let { return it.fit() }
    if(layer==CustomLayer.PROGRESS)return defaultProgressBox()
    val progress=indicatorBox(CustomLayer.PROGRESS)
    val height=if(style==TemplateStyle.VINYL)5 else if(style.isVideo && !style.isCustom)3 else 4
    val gap=if(style==TemplateStyle.VINYL && CustomLayer.PROGRESS !in custom.layers)0 else 1
    return LayerBox(progress.x,(progress.y+progress.h/2-height-gap).coerceAtLeast(0),progress.w,height).fit()
}
internal fun TemplateDraft.withIndicatorBox(layer:CustomLayer,box:LayerBox?)=
    copy(custom=if(box==null)custom.copy(layers=custom.layers-layer) else custom.withBox(layer,box))
internal fun TemplateDraft.progressWindow():VideoGeometry.Window? {
    if(!style.usesDesignMotion)return null
    val box=indicatorBox(CustomLayer.PROGRESS)
    val top=if(style==TemplateStyle.VINYL && CustomLayer.PROGRESS !in custom.layers)VinylWaveLayout.BASELINE else box.top+box.height/2f-4f
    return if(box.visible)VideoGeometry.Window(box.left,top,box.width,8f) else null
}
internal fun TemplateDraft.waveWindow():VideoGeometry.Window? {
    if(!style.usesDesignMotion)return VideoGeometry.Window(65f,1825f,840f,80f)
    val box=indicatorBox(CustomLayer.WAVE)
    return if(box.visible)VideoGeometry.window(box) else null
}

/** Older custom projects sometimes stored the previous bottom-wave placement explicitly. */
internal fun TemplateDraft.migrateIndicatorPlacement():TemplateDraft {
    if(!style.usesDesignMotion)return this
    val wave=custom.layers[CustomLayer.WAVE] ?: return this
    val bar=indicatorBox(CustomLayer.PROGRESS)
    if(wave.y+wave.h<bar.y+bar.h/2)return this
    val height=minOf(wave.h,(bar.y+bar.h/2-1).coerceAtLeast(2))
    return withIndicatorBox(CustomLayer.WAVE,wave.copy(y=(bar.y+bar.h/2-height-1).coerceAtLeast(0),h=height))
}
