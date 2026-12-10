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
    data class Fit(val width:Float,val height:Float)
    // 100% fits the whole source. Above 100%, center-crop at the fixed safe window.
    fun fit(width:Int,height:Int,percent:Int):Fit {
        if(width<=0 || height<=0) return Fit(0f,0f)
        val factor = minOf(WIDTH/width, HEIGHT/height) * percent.coerceIn(MIN_ZOOM,MAX_ZOOM)/100f
        return Fit(width*factor,height*factor)
    }
}
