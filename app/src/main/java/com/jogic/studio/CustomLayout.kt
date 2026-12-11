package com.jogic.studio

import org.json.JSONObject

/** All layer coordinates are percentages of the 9:16 video, not screen pixels. */
internal enum class CustomLayer(val label:String) {
    BRAND("로고"), TITLE("메인 제목"), COVER("앨범 커버"), TRACK("곡 이름"),
    ARTIST("아티스트"), DETAIL("설명·가사"), BADGE("포인트 문구"), META("하단 문구"), WAVE("오디오 파형"), PROGRESS("재생바"), VIDEO("동영상")
}

internal data class LayerBox(val x:Int,val y:Int,val w:Int,val h:Int,val visible:Boolean=true,val centered:Boolean=false,val mediaArea:MediaArea?=null) {
    fun fit():LayerBox {
        val width=w.coerceIn(5,100)
        val height=h.coerceIn(2,100)
        val nx=x.coerceIn(0,100-width);val ny=y.coerceIn(0,100-height)
        val precise=mediaArea?.takeIf { kotlin.math.abs(it.x-nx)<=.51f && kotlin.math.abs(it.y-ny)<=.51f && it.width==width && it.height==height }
        return copy(x=nx,y=ny,w=width,h=height,mediaArea=precise)
    }
    fun json()=JSONObject().put("x",x).put("y",y).put("w",w).put("h",h).put("visible",visible).put("centered",centered).put("mediaArea",mediaArea?.json())
    companion object {
        fun read(j:JSONObject,base:LayerBox)=LayerBox(j.optInt("x",base.x),j.optInt("y",base.y),
            j.optInt("w",base.w),j.optInt("h",base.h),j.optBoolean("visible",base.visible),
            j.optBoolean("centered",base.centered),MediaArea.read(j.optJSONObject("mediaArea"))).fit()
    }
    val left get()=x*10.8f
    val top get()=y*19.2f
    val width get()=w*10.8f
    val height get()=h*19.2f
}
internal fun defaultLayer(layer:CustomLayer)=when(layer) {
    CustomLayer.BRAND->LayerBox(6,5,82,5,false)
    CustomLayer.TITLE->LayerBox(6,11,82,14)
    CustomLayer.COVER->LayerBox(11,28,78,44)
    CustomLayer.TRACK->LayerBox(6,73,82,7)
    CustomLayer.ARTIST->LayerBox(6,80,82,4)
    CustomLayer.DETAIL->LayerBox(6,84,82,7)
    CustomLayer.BADGE->LayerBox(72,6,18,4,false,true)
    CustomLayer.META->LayerBox(6,92,82,3,false)
    CustomLayer.WAVE->LayerBox(6,96,78,4)
    CustomLayer.PROGRESS->LayerBox(6,94,78,2)
    CustomLayer.VIDEO->LayerBox(6,27,88,46)
}
internal data class CustomLayout(
    val background:Int=0xff171717.toInt(),
    val foreground:Int=0xfff8f7f4.toInt(),
    val accent:Int=0xffd4ff4a.toInt(),
    val waveColor:Int=0xffd4ff4a.toInt(),
    val backgroundImage:String="",
    val brand:String="JOGIC.",
    val badge:String="NEW",
    val meta:String="CURATED BY JOGIC",
    val layers:Map<CustomLayer,LayerBox> = emptyMap()
) {
    fun box(layer:CustomLayer)=(layers[layer] ?: defaultLayer(layer).let {
        if((layer==CustomLayer.BRAND && brand!="JOGIC.") || (layer==CustomLayer.META && meta!="CURATED BY JOGIC")) it.copy(visible=true) else it
    }).fit()
    fun withBox(layer:CustomLayer,value:LayerBox)=copy(layers=layers+(layer to value.fit()))
    fun json()=JSONObject().put("background",background).put("foreground",foreground).put("accent",accent)
        .put("waveColor",waveColor).put("backgroundImage",backgroundImage).put("brand",brand).put("badge",badge)
        .put("meta",meta).put("layers",JSONObject().apply { layers.forEach { (layer,b)->put(layer.name,b.json()) } })
    companion object {
        fun read(j:JSONObject?):CustomLayout {
            if(j==null) return CustomLayout()
            val defaults=CustomLayout()
            val boxes=j.optJSONObject("layers")
            return CustomLayout(j.optInt("background",defaults.background),j.optInt("foreground",defaults.foreground),
                j.optInt("accent",defaults.accent),j.optInt("waveColor",defaults.waveColor),
                j.optString("backgroundImage",""),j.optString("brand",defaults.brand),j.optString("badge",defaults.badge),
                j.optString("meta",defaults.meta),CustomLayer.entries.mapNotNull { layer ->
                    boxes?.optJSONObject(layer.name)?.let { layer to LayerBox.read(it,defaultLayer(layer)) }
                }.toMap())
        }
    }
}
