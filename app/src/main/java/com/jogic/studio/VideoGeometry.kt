package com.jogic.studio

internal const val MAX_VIDEO_MS = 180000L

/** Centered safe area shared by the Android preview and Media3 MP4 transform. */
internal object VideoGeometry {
    const val LEFT = 65f
    const val RIGHT = 1015f
    const val TOP = 510f
    const val BOTTOM = 1410f
    const val WIDTH = RIGHT - LEFT
    const val HEIGHT = BOTTOM - TOP
    const val MIN_ZOOM = 25
    const val MAX_ZOOM = 400
    data class Window(val left:Float,val top:Float,val width:Float,val height:Float) {
        val centerX get()=left+width/2f
        val centerY get()=top+height/2f
        val ndcX get()=(centerX-540f)/540f
        val ndcY get()=(960f-centerY)/960f
    }
    val DEFAULT=Window(LEFT,TOP,WIDTH,HEIGHT)
    fun window(box:LayerBox)=box.mediaArea?.window() ?: Window(box.left,box.top,box.width,box.height)
    fun window(draft:TemplateDraft)=if(draft.style==TemplateStyle.VIDEO_CUSTOM) window(draft.custom.box(CustomLayer.VIDEO)) else draft.cards.firstOrNull()?.mediaArea?.window() ?: DEFAULT
    data class Fit(val width:Float,val height:Float)
    // 100% fills the window without stretching; lower values zoom out, higher values crop.
    fun fit(width:Int,height:Int,percent:Int,window:Window=DEFAULT):Fit {
        if(width<=0 || height<=0) return Fit(0f,0f)
        val factor = maxOf(window.width/width, window.height/height) * percent.coerceIn(MIN_ZOOM,MAX_ZOOM)/100f
        return Fit(width*factor,height*factor)
    }
}
