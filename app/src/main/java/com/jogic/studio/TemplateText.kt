package com.jogic.studio

import org.json.JSONObject

/** Stable IDs distinguish separate pieces of text even when they share typography. */
internal enum class TextSlot(val label:String,val cardSpecific:Boolean=false,val fixed:Boolean=true,val layer:CustomLayer?=null) {
    BRAND("상단 브랜드 문구",layer=CustomLayer.BRAND),
    TITLE("메인 제목",fixed=false,layer=CustomLayer.TITLE),
    HEADER_META("상단 회차 문구"),
    FOOTER("하단 문구",layer=CustomLayer.META),
    MARK("순위 / A·B 문구",true),
    CENTER("가운데 VS 문구"),
    PROMPT("하단 질문 문구"),
    BADGE("포인트 문구",layer=CustomLayer.BADGE),
    TRACK("곡 제목 / 영상 이름",true,false,CustomLayer.TRACK),
    ARTIST("아티스트 / 출처",true,false,CustomLayer.ARTIST),
    DETAIL("설명 / 가사",true,false,CustomLayer.DETAIL)
}

internal fun TemplateStyle.editableTextSlots():List<TextSlot> = when(this) {
    TemplateStyle.PICKS,TemplateStyle.VINYL_PICKS,TemplateStyle.COLLECTION -> listOf(TextSlot.BRAND,TextSlot.HEADER_META,TextSlot.TITLE,TextSlot.FOOTER,TextSlot.MARK,TextSlot.TRACK,TextSlot.ARTIST,TextSlot.DETAIL)
    TemplateStyle.VS -> listOf(TextSlot.BRAND,TextSlot.HEADER_META,TextSlot.TITLE,TextSlot.CENTER,TextSlot.PROMPT,TextSlot.MARK,TextSlot.TRACK,TextSlot.ARTIST,TextSlot.DETAIL)
    TemplateStyle.VIDEO,TemplateStyle.VIDEO_CINEMA -> listOf(TextSlot.BRAND,TextSlot.TITLE,TextSlot.FOOTER,TextSlot.TRACK,TextSlot.ARTIST,TextSlot.DETAIL)
    TemplateStyle.CUSTOM,TemplateStyle.VIDEO_CUSTOM -> listOf(TextSlot.BRAND,TextSlot.TITLE,TextSlot.BADGE,TextSlot.FOOTER,TextSlot.TRACK,TextSlot.ARTIST,TextSlot.DETAIL)
    else -> emptyList() // VINYL retains its 3.19 settings; retired styles retain legacy renderers.
}

internal data class SlotSettings(val values:Map<TextSlot,String> = emptyMap(),val hidden:Set<TextSlot> = emptySet(),val shown:Set<TextSlot> = emptySet()) {
    fun withValue(slot:TextSlot,value:String?)=copy(values=if(value==null)values-slot else values+(slot to value))
    fun withVisibility(slot:TextSlot,visible:Boolean)=copy(hidden=if(visible)hidden-slot else hidden+slot,shown=if(visible)shown+slot else shown-slot)
    fun json()=JSONObject().apply {
        put("values",JSONObject().apply { values.forEach { (slot,value)->put(slot.name,value) } })
        put("hidden",JSONObject().apply { hidden.forEach { put(it.name,true) } })
        put("shown",JSONObject().apply { shown.forEach { put(it.name,true) } })
    }
    companion object {
        fun read(j:JSONObject?):SlotSettings {
            val values=j?.optJSONObject("values")
            val hidden=j?.optJSONObject("hidden")
            val shown=j?.optJSONObject("shown")
            return SlotSettings(TextSlot.entries.mapNotNull { slot->
                if(values!=null && values.has(slot.name) && !values.isNull(slot.name)) slot to values.optString(slot.name) else null
            }.toMap(),TextSlot.entries.filter { hidden?.optBoolean(it.name)==true }.toSet(),TextSlot.entries.filter { shown?.optBoolean(it.name)==true }.toSet())
        }
    }
}

private fun TemplateDraft.slotSettings(index:Int,slot:TextSlot)=if(slot.cardSpecific) cards[index].textSlots else textSlots
internal fun TemplateDraft.slotValue(index:Int,slot:TextSlot):String {
    val card=cards[index]
    // The custom layout's original label fields remain the single source of truth.
    if(style.isCustom) when(slot) {
        TextSlot.BRAND -> return custom.brand
        TextSlot.FOOTER -> return custom.meta
        TextSlot.BADGE -> return custom.badge
        else -> Unit
    }
    return slotSettings(index,slot).values[slot] ?: when(slot) {
        TextSlot.BRAND -> when(style) {
            TemplateStyle.PICKS,TemplateStyle.VINYL_PICKS,TemplateStyle.COLLECTION -> "JOGIC."
            TemplateStyle.VS -> "JOGIC VS"
            TemplateStyle.VIDEO_CINEMA -> "JOGIC / VIDEO ARCHIVE"
            else -> "JOGIC. / VIDEO"
        }
        TextSlot.TITLE -> title.ifBlank { when(style) {
            TemplateStyle.PICKS,TemplateStyle.VINYL_PICKS -> "BEST BEATS."
            TemplateStyle.COLLECTION -> "명곡 ${collection.total}곡 모으기"
            TemplateStyle.VS -> "WHICH ONE?"
            TemplateStyle.CUSTOM,TemplateStyle.VIDEO_CUSTOM -> "YOUR TITLE"
            else -> "ON SCREEN"
        } }
        TextSlot.HEADER_META -> if(style==TemplateStyle.COLLECTION) "RECORD COLLECTION" else if(style.isPicks) "PICKS / $episode" else "ISSUE $episode"
        TextSlot.FOOTER -> if(style==TemplateStyle.COLLECTION) "MUSIC COLLECTION" else if(style.isPicks) "CURATED BY JOGIC" else "JOGIC / $episode"
        TextSlot.MARK -> if(style==TemplateStyle.COLLECTION) collection.number(index) else if(style==TemplateStyle.VS) if(index==0)"A." else "B." else "${(cards.size-index).toString().padStart(2,'0')}."
        TextSlot.CENTER -> "VS"
        TextSlot.PROMPT -> "YOUR PICK?"
        TextSlot.BADGE -> custom.badge
        TextSlot.TRACK -> card.title.ifBlank { when(style) {
            TemplateStyle.PICKS,TemplateStyle.VINYL_PICKS,TemplateStyle.COLLECTION -> "곡 제목"
            TemplateStyle.CUSTOM,TemplateStyle.VIDEO_CUSTOM -> "TRACK NAME"
            else -> ""
        } }
        TextSlot.ARTIST -> card.artist
        TextSlot.DETAIL -> card.detail
    }
}
internal fun TemplateDraft.slotVisible(index:Int,slot:TextSlot):Boolean {
    if(style.isCustom && slot.layer!=null) return custom.box(slot.layer).visible
    val settings=slotSettings(index,slot)
    if(slot in settings.hidden) return false
    if(style.availableForNew && slot in listOf(TextSlot.BRAND,TextSlot.HEADER_META,TextSlot.FOOTER,TextSlot.PROMPT)) {
        return slot in settings.shown || slot in settings.values
    }
    return true
}
internal fun TemplateDraft.renderedSlot(index:Int,slot:TextSlot)=if(slotVisible(index,slot))slotValue(index,slot) else ""

private fun TemplateDraft.withTextCard(index:Int,c:TemplateCard)=copy(cards=cards.mapIndexed { i,old->if(i==index)c else old })
internal fun TemplateDraft.withSlotValue(index:Int,slot:TextSlot,value:String?):TemplateDraft {
    if(style.isCustom) when(slot) {
        TextSlot.BRAND -> return copy(custom=custom.copy(brand=value ?: CustomLayout().brand))
        TextSlot.FOOTER -> return copy(custom=custom.copy(meta=value ?: CustomLayout().meta))
        TextSlot.BADGE -> return copy(custom=custom.copy(badge=value ?: CustomLayout().badge))
        else -> Unit
    }
    val settings=slotSettings(index,slot).withValue(slot,value)
    if(!slot.cardSpecific) return copy(textSlots=settings,title=if(slot==TextSlot.TITLE && value!=null)value else title)
    val c=cards[index]
    return withTextCard(index,c.copy(textSlots=settings,
        title=if(slot==TextSlot.TRACK && value!=null)value else c.title,
        artist=if(slot==TextSlot.ARTIST && value!=null)value else c.artist,
        detail=if(slot==TextSlot.DETAIL && value!=null)value else c.detail))
}
internal fun TemplateDraft.withSlotVisibility(index:Int,slot:TextSlot,visible:Boolean):TemplateDraft {
    if(style.isCustom && slot.layer!=null) return copy(custom=custom.withBox(slot.layer,custom.box(slot.layer).copy(visible=visible)))
    val settings=slotSettings(index,slot).withVisibility(slot,visible)
    return if(slot.cardSpecific)withTextCard(index,cards[index].copy(textSlots=settings)) else copy(textSlots=settings)
}
