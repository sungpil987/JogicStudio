package com.jogic.studio

/** A collection number is an absolute series position, never a ranking. */
internal data class CollectionSeries(val start:Int=1,val total:Int=100) {
    fun isValid(count:Int)=count in 1..9999 && total in count..9999 && start in 1..(total-count+1)
    fun fit(count:Int):CollectionSeries {
        val n=count.coerceIn(1,9999)
        val goal=total.coerceIn(n,9999)
        return CollectionSeries(start.coerceIn(1,goal-n+1),goal)
    }
    fun number(index:Int)="${start+index}/$total"
    fun last(count:Int)=start+count-1
    fun canAppend(count:Int)=last(count)<total
    fun next(count:Int):CollectionSeries?=if(canAppend(count))copy(start=start+count) else null
    fun range(count:Int)=if(count==1)number(0) else "$start–${last(count)}/$total"
}
internal fun TemplateDraft.cardLabel(index:Int):String=when {
    style==TemplateStyle.COLLECTION -> collection.number(index)
    style.isPicks || style==TemplateStyle.CHART -> "TOP ${cards.size-index}"
    style==TemplateStyle.VS -> if(index==0)"A" else "B"
    else -> "곡 ${index+1}"
}
internal fun TemplateDraft.canAddCard()=style.isPicks ||
    (style!=TemplateStyle.VS && !style.isVideo && cards.size<8 && totalMs<=58000 &&
        (style!=TemplateStyle.COLLECTION || collection.canAppend(cards.size)))

/** Ranked projects have no total duration/card-count cap. Per-song trim is unchanged. */
internal fun TemplateDraft.newCardDuration()=if(style.isPicks)10000L else minOf(10000L,59000L-totalMs)
internal fun TemplateDraft.maxCardDuration(index:Int):Long {
    val card=cards[index]
    val budget=if(style.isPicks)59000L else (59000L-(totalMs-card.durationMs)).coerceAtLeast(1000L)
    val source=if(card.audio.isBlank())59000L else (card.sourceMs-card.startMs).coerceAtLeast(1000L)
    return minOf(budget,source)
}
internal fun TemplateDraft.canExportDuration()=style.isPicks || totalMs<=59000L
/** Keep only neighbors loaded; the next page is ready for the swipe. */
internal fun TemplateDraft.previewCardIndices(index:Int):List<Int> =
    if(style==TemplateStyle.VS)cards.indices.toList()
    else listOf(index,index+1,index-1).filter { it in cards.indices }

/** A new installment preserves series design and never alters the source video's music or cards. */
internal fun TemplateDraft.nextCollectionPart(id:String,episode:String):TemplateDraft? {
    if(style!=TemplateStyle.COLLECTION)return null
    val series=collection.next(cards.size) ?: return null
    return copy(id=id,episode=episode,collection=series,cards=listOf(TemplateCard(durationMs=30000,mediaArea=cards.last().mediaArea)))
}
