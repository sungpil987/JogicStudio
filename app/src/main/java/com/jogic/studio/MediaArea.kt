package com.jogic.studio

import org.json.JSONObject
import kotlin.math.roundToInt
import kotlin.math.ceil

/** Per-card media viewport in percentages of the final 1080 × 1920 frame. */
internal data class MediaArea(val x:Float,val y:Float,val width:Int,val height:Int,
    val anchorX:Float=x+width/2f,val anchorY:Float=y+height/2f,
    val scaleRatio:Float?=null) {
    constructor(x:Int,y:Int,width:Int,height:Int):this(x.toFloat(),y.toFloat(),width,height)
    fun fit():MediaArea {
        val w=width.coerceIn(5,100);val h=height.coerceIn(5,100)
        return copy(x=x.coerceIn(0f,(100-w).toFloat()),y=y.coerceIn(0f,(100-h).toFloat()),width=w,height=h,
            anchorX=anchorX.coerceIn(0f,100f),anchorY=anchorY.coerceIn(0f,100f))
    }
    // Keep the original anchor even when the viewport hits an outer edge.
    fun resize(w:Int=width,h:Int=height):MediaArea {
        val nw=w.coerceIn(5,100);val nh=h.coerceIn(5,100)
        return copy(x=anchorX-nw/2f,y=anchorY-nh/2f,width=nw,height=nh,
            scaleRatio=if(nw==width && nh==height)scaleRatio else null).fit()
    }
    // Store a stable ratio in normalized frame coordinates; rounding UI percentages
    // must never change the actual aspect ratio or accumulate drift.
    private val uniformRatio get()=(scaleRatio?.takeIf { it.isFinite() && it>0f } ?: (width.toFloat()/height.coerceAtLeast(1))).coerceIn(.05f,20f)
    val uniformSize get()=maxOf(width,height)
    val minUniformSize get()=ceil(5f*maxOf(uniformRatio,1f/uniformRatio)-.0001f).toInt().coerceIn(5,100)
    fun resizeUniform(size:Int):MediaArea {
        val ratio=uniformRatio
        val n=size.coerceIn(minUniformSize,100)
        val w=if(ratio>=1f)n else (n*ratio).roundToInt()
        val h=if(ratio>=1f)(n/ratio).roundToInt() else n
        return resize(w,h).copy(scaleRatio=ratio)
    }
    fun move(x:Float?=null,y:Float?=null):MediaArea {
        val moved=copy(x=x ?: this.x,y=y ?: this.y).fit()
        return moved.copy(anchorX=if(x!=null)moved.x+width/2f else anchorX,
            anchorY=if(y!=null)moved.y+height/2f else anchorY)
    }
    fun centered()=copy(anchorX=50f,anchorY=50f).resize()
    val rightMargin get()=(100f-x-width).coerceAtLeast(0f)
    val bottomMargin get()=(100f-y-height).coerceAtLeast(0f)
    fun window()=fit().let {
        val n=it.uniformSize.toFloat()
        val r=it.uniformRatio
        val w=if(it.scaleRatio==null)it.width.toFloat() else if(r>=1f)n else n*r
        val h=if(it.scaleRatio==null)it.height.toFloat() else if(r>=1f)n/r else n
        // Keep the true center while accounting for sub-percent rounding and frame clipping.
        val left=(it.x+it.width/2f-w/2f).coerceIn(0f,100f-w)
        val top=(it.y+it.height/2f-h/2f).coerceIn(0f,100f-h)
        VideoGeometry.Window(left*10.8f,top*19.2f,w*10.8f,h*19.2f)
    }
    fun json()=JSONObject().put("x",x.toDouble()).put("y",y.toDouble()).put("width",width).put("height",height)
        .put("anchorX",anchorX.toDouble()).put("anchorY",anchorY.toDouble()).put("scaleRatio",scaleRatio?.toDouble())
    companion object {
        val FULL=MediaArea(0,0,100,100)
        fun from(w:VideoGeometry.Window):MediaArea {
            val width=(w.width/10.8f).roundToInt();val height=(w.height/19.2f).roundToInt()
            val cx=w.centerX/10.8f;val cy=w.centerY/19.2f
            return MediaArea(cx-width/2f,cy-height/2f,width,height,cx,cy,
                (w.width/10.8f)/(w.height/19.2f)).fit()
        }
        fun read(j:JSONObject?)=j?.let {
            val x=it.optDouble("x",0.0).toFloat();val y=it.optDouble("y",0.0).toFloat()
            val w=it.optInt("width",100);val h=it.optInt("height",100)
            MediaArea(x,y,w,h,it.optDouble("anchorX",(x+w/2f).toDouble()).toFloat(),
                it.optDouble("anchorY",(y+h/2f).toDouble()).toFloat(),
                it.optDouble("scaleRatio",Double.NaN).toFloat().takeIf { r->r.isFinite() && r in .05f..20f }).fit()
        }
    }
}
internal fun TemplateDraft.baseCoverWindow(index:Int):VideoGeometry.Window?=when(style) {
    TemplateStyle.PICKS -> VideoGeometry.Window(120f,480f,840f,840f)
    TemplateStyle.VS -> VideoGeometry.Window(113.5f+index*440f,557f,413f,413f)
    TemplateStyle.VINYL,TemplateStyle.VINYL_PICKS,TemplateStyle.COLLECTION -> defaultVinylGeometry().let {
        if(vinylSleeve)VideoGeometry.Window(it.sleeveX,it.sleeveY,it.sleeveSize,it.sleeveSize)
        else VideoGeometry.Window(it.centerX-it.radius,it.centerY-it.radius,2*it.radius,2*it.radius)
    }
    TemplateStyle.CUSTOM -> VideoGeometry.window(custom.box(CustomLayer.COVER))
    else -> null
}
internal fun TemplateDraft.mediaControlArea(index:Int):MediaArea {
    if(style.isCustom) {
        val box=custom.box(if(style.isVideo)CustomLayer.VIDEO else CustomLayer.COVER)
        return box.mediaArea ?: MediaArea.from(VideoGeometry.window(box))
    }
    cards[index].mediaArea?.let { return it }
    val base=if(style.isVideo)VideoGeometry.window(this) else
        if(style.hasVinylDisc && !vinylSleeve)cards[index].mediaArea?.window() ?: baseCoverWindow(index)!!
        else coverWindow(index) ?: baseCoverWindow(index) ?: VideoGeometry.DEFAULT
    return MediaArea.from(base)
}
internal fun TemplateDraft.withMediaArea(index:Int,area:MediaArea?):TemplateDraft {
    if(style.isCustom) {
        val layer=if(style.isVideo)CustomLayer.VIDEO else CustomLayer.COVER
        if(area==null)return copy(custom=custom.copy(layers=custom.layers-layer))
        val next=area.toLayerBox()
        return copy(custom=custom.withBox(layer,next))
    }
    return copy(cards=cards.mapIndexed { n,c->if(n==index)c.copy(mediaArea=area?.fit()) else c })
}
internal fun TemplateDraft.fullMediaArea(index:Int):TemplateDraft {
    val filled=(if(style.hasVinylDisc && !vinylSleeve)copy(vinylSleeve=true) else this).withMediaArea(index,MediaArea.FULL)
    return filled.copy(cards=filled.cards.mapIndexed { n,c->
        if(n!=index)c else if(style.isVideo)c.copy(videoSize=maxOf(100,c.videoSize)) else c.copy(coverVideoSize=maxOf(100,c.coverVideoSize))
    })
}

/** For VS, avoid covering the current card's media with an overlapping inactive card. */
internal fun TemplateDraft.mediaDrawOrder(index:Int):List<Int> =
    if(style==TemplateStyle.VS)cards.indices.filter { it!=index }+index else listOf(index)

internal fun TemplateDraft.defaultVinylGeometry()=if(style==TemplateStyle.VINYL_PICKS || style==TemplateStyle.COLLECTION)VinylGeometry.forPicks(vinylSleeve) else VinylGeometry.forSleeve(vinylSleeve)

internal fun TemplateDraft.vinylGeometry(index:Int):VinylGeometry {
    val original=defaultVinylGeometry()
    val w=cards[index].mediaArea?.window() ?: return original
    return if(vinylSleeve) VinylGeometry(w.left,w.top,w.width,w.left+w.width,w.centerY,minOf(w.width,w.height)*270f/568f)
        else VinylGeometry(0f,0f,0f,w.centerX,w.centerY,minOf(w.width,w.height)/2f)
}

internal fun MediaArea.toLayerBox(visible:Boolean=true):LayerBox {
    val a=fit()
    return LayerBox(a.x.roundToInt(),a.y.roundToInt(),a.width,a.height,visible,mediaArea=a)
}
