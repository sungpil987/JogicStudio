package com.jogic.studio

import kotlin.math.abs

/** MP4 may store landscape-coded frames plus display rotation metadata. */
internal data class ExportResolution(val width:Int,val height:Int) {
    val isPortrait9x16 get()=width>0 && height>0 && height>width &&
        abs(width.toLong()*16-height.toLong()*9)<=16L
    val label get()="${width} × ${height}"
    companion object {
        fun fromEncoded(width:Int,height:Int,rotation:Int):ExportResolution {
            val normalized=((rotation%360)+360)%360
            return if(normalized==90||normalized==270) ExportResolution(height,width) else ExportResolution(width,height)
        }
    }
}
