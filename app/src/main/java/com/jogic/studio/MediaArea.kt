package com.jogic.studio

import org.json.JSONObject
import kotlin.math.roundToInt

/** Per-card media viewport in percentages of the final 1080 × 1920 frame. */
internal data class MediaArea(val x:Int,val y:Int,val width:Int,val height:Int) {
    fun fit():MediaArea {
        val w=width.coerceIn(5,100);val h=height.coerceIn(5,100)
        return MediaArea(x.coerceIn(0,100-w),y.coerceIn(0,100-h),w,h)
    }
    fun resize(w:Int=width,h:Int=height):MediaArea {
        val nw=w.coerceIn(5,100);val nh=h.coerceIn(5,100)
        return MediaArea((x+(width-nw)/2f).roundToInt(),(y+(height-nh)/2f).roundToInt(),nw,nh).fit()
    }
    fun window()=fit().let { VideoGeometry.Window(it.x*10.8f,it.y*19.2f,it.width*10.8f,it.height*19.2f) }
    fun json()=JSONObject().put("x",x).put("y",y).put("width",width).put("height",height)
    companion object {
        val FULL=MediaArea(0,0,100,100)
        fun from(w:VideoGeometry.Window)=MediaArea((w.left/10.8f).roundToInt(),(w.top/19.2f).roundToInt(),
            (w.width/10.8f).roundToInt(),(w.height/19.2f).roundToInt()).fit()
        fun read(j:JSONObject?)=j?.let { MediaArea(it.optInt("x"),it.optInt("y"),it.optInt("width",100),it.optInt("height",100)).fit() }
    }
}
internal fun TemplateDraft.baseCoverWindow(index:Int):VideoGeometry.Window?=when(style) {
    TemplateStyle.PICKS -> VideoGeometry.Window(65f,480f,840f,840f)
    TemplateStyle.VS -> VideoGeometry.Window(65f+index*440f,557f,413f,413f)
    TemplateStyle.VINYL -> VinylGeometry.forSleeve(vinylSleeve).let {
        if(vinylSleeve)VideoGeometry.Window(it.sleeveX,it.sleeveY,it.sleeveSize,it.sleeveSize)
        else VideoGeometry.Window(it.centerX-it.radius,it.centerY-it.radius,2*it.radius,2*it.radius)
    }
    TemplateStyle.CUSTOM -> VideoGeometry.window(custom.box(CustomLayer.COVER))
    else -> null
}
internal fun TemplateDraft.mediaControlArea(index:Int):MediaArea {
    val base=if(style.isVideo)VideoGeometry.window(this) else
        if(style==TemplateStyle.VINYL && !vinylSleeve)cards[index].mediaArea?.window() ?: baseCoverWindow(index)!!
        else coverWindow(index) ?: baseCoverWindow(index) ?: VideoGeometry.DEFAULT
    return MediaArea.from(base)
}
internal fun TemplateDraft.withMediaArea(index:Int,area:MediaArea?):TemplateDraft {
    if(style.isCustom) {
        val layer=if(style.isVideo)CustomLayer.VIDEO else CustomLayer.COVER
        if(area==null)return copy(custom=custom.copy(layers=custom.layers-layer))
        val next=area.fit().let { LayerBox(it.x,it.y,it.width,it.height,true) }
        return copy(custom=custom.withBox(layer,next))
    }
    return copy(cards=cards.mapIndexed { n,c->if(n==index)c.copy(mediaArea=area?.fit()) else c })
}
internal fun TemplateDraft.fullMediaArea(index:Int):TemplateDraft {
    val filled=(if(style==TemplateStyle.VINYL && !vinylSleeve)copy(vinylSleeve=true) else this).withMediaArea(index,MediaArea.FULL)
    return filled.copy(cards=filled.cards.mapIndexed { n,c->
        if(n!=index)c else if(style.isVideo)c.copy(videoSize=maxOf(100,c.videoSize)) else c.copy(coverVideoSize=maxOf(100,c.coverVideoSize))
    })
}

/** For VS, avoid covering the current card's media with an overlapping inactive card. */
internal fun TemplateDraft.mediaDrawOrder(index:Int):List<Int> =
    if(style==TemplateStyle.VS)cards.indices.filter { it!=index }+index else listOf(index)

internal fun TemplateDraft.vinylGeometry(index:Int):VinylGeometry {
    val original=VinylGeometry.forSleeve(vinylSleeve)
    val w=cards[index].mediaArea?.window() ?: return original
    return if(vinylSleeve) VinylGeometry(w.left,w.top,w.width,w.left+w.width,w.centerY,minOf(w.width,w.height)*270f/568f)
        else VinylGeometry(0f,0f,0f,w.centerX,w.centerY,minOf(w.width,w.height)/2f)
}
