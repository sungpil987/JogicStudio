package com.jogic.studio

import org.json.JSONObject

/** Null/missing overrides preserve the original dynamic template text; empty overrides are intentional. */
internal data class VinylTextSettings(
    val overrides:Map<TextRole,String> = emptyMap(),
    val hidden:Set<TextRole> = emptySet(),val shown:Set<TextRole> = emptySet()
) {
    fun withValue(role:TextRole,value:String?)=copy(overrides=if(value==null) overrides-role else overrides+(role to value))
    fun withVisibility(role:TextRole,visible:Boolean)=copy(hidden=if(visible) hidden-role else hidden+role,shown=if(visible)shown+role else shown-role)
    fun json()=JSONObject().apply {
        val values=JSONObject()
        overrides.forEach { (role,value) -> values.put(role.name,value) }
        put("values",values)
        val visibility=JSONObject()
        hidden.forEach { visibility.put(it.name,true) }
        put("hidden",visibility)
        put("shown",JSONObject().apply { shown.forEach { put(it.name,true) } })
    }
    companion object {
        fun read(j:JSONObject?):VinylTextSettings {
            val values=j?.optJSONObject("values")
            val hidden=j?.optJSONObject("hidden")
            val shown=j?.optJSONObject("shown")
            return VinylTextSettings(
                TextRole.entries.mapNotNull { role ->
                    if(values!=null && values.has(role.name) && !values.isNull(role.name)) role to values.optString(role.name) else null
                }.toMap(),
                TextRole.entries.filter { hidden?.optBoolean(it.name)==true }.toSet(),TextRole.entries.filter { shown?.optBoolean(it.name)==true }.toSet()
            )
        }
    }
}

internal fun TextRole.isVinylProjectText()=this==TextRole.BRAND || this==TextRole.TITLE || this==TextRole.META
internal fun TemplateDraft.vinylSettings(index:Int,role:TextRole)=if(role.isVinylProjectText()) vinylText else cards[index].vinylText
internal fun TemplateDraft.vinylTextValue(index:Int,role:TextRole):String {
    val card=cards[index]
    return vinylSettings(index,role).overrides[role] ?: when(role) {
        TextRole.BRAND -> "JOGIC / RECORD CLUB"
        TextRole.TITLE -> title.ifBlank { "ON THE RECORD" }
        TextRole.ACCENT -> "SIDE A  /  ${(index+1).toString().padStart(2,'0')}"
        TextRole.TRACK -> card.title.ifBlank { "ALBUM TITLE" }
        TextRole.ARTIST -> card.artist
        TextRole.DETAIL -> card.detail
        TextRole.META -> "COLLECTION  /  $episode"
    }
}
internal fun TemplateDraft.vinylTextVisible(index:Int,role:TextRole):Boolean {
    val settings=vinylSettings(index,role)
    return role !in settings.hidden && (role !in listOf(TextRole.BRAND,TextRole.META) || role in settings.shown || role in settings.overrides)
}
internal fun TemplateDraft.vinylRenderedText(index:Int,role:TextRole)=if(vinylTextVisible(index,role)) vinylTextValue(index,role) else ""

private fun TemplateDraft.withVinylCard(index:Int,card:TemplateCard)=copy(cards=cards.mapIndexed { i,old -> if(i==index) card else old })

internal fun TemplateDraft.withVinylText(index:Int,role:TextRole,value:String?):TemplateDraft {
    val settings=vinylSettings(index,role).withValue(role,value)
    if(role.isVinylProjectText()) {
        return copy(vinylText=settings,title=if(role==TextRole.TITLE && value!=null) value else title)
    }
    val card=cards[index]
    return withVinylCard(index,card.copy(vinylText=settings,
        title=if(role==TextRole.TRACK && value!=null) value else card.title,
        artist=if(role==TextRole.ARTIST && value!=null) value else card.artist,
        detail=if(role==TextRole.DETAIL && value!=null) value else card.detail))
}
internal fun TemplateDraft.withVinylVisibility(index:Int,role:TextRole,visible:Boolean):TemplateDraft {
    val settings=vinylSettings(index,role).withVisibility(role,visible)
    return if(role.isVinylProjectText()) copy(vinylText=settings)
    else withVinylCard(index,cards[index].copy(vinylText=settings))
}
