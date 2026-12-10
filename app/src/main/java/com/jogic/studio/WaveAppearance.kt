package com.jogic.studio

/** The vinyl spectrum grows upward from the same rule as COLLECTION. */
internal object VinylWaveLayout {
    const val BASELINE=1735f
    const val DETAIL_MAX_HEIGHT=90
    fun maxHeight(hasDetail:Boolean)=if(hasDetail)64f else 100f
}
internal fun defaultWaveColor(style:TemplateStyle)=
    if(style==TemplateStyle.VINYL) 0xff30241e.toInt() else style.accent
