package com.jogic.studio
import org.junit.Assert.*
import org.junit.Test

class WaveAppearanceTest {
    @Test fun vinylWaveSitsAboveRuleAndClearOfDescription() {
        assertEquals(1735f,VinylWaveLayout.BASELINE,0.01f)
        assertTrue(VinylWaveLayout.BASELINE-VinylWaveLayout.maxHeight(true)>1575+VinylWaveLayout.DETAIL_MAX_HEIGHT)
        assertTrue(VinylWaveLayout.maxHeight(false)>80f)
    }
    @Test fun defaultColorIsDarkAndCustomColorsAreKept() {
        val vinyl=TemplateDraft(style=TemplateStyle.VINYL)
        assertEquals(0xff30241e.toInt(),vinyl.resolvedWaveColor)
        assertEquals(0xffb94b16.toInt(),vinyl.copy(waveColor=0xffb94b16.toInt()).resolvedWaveColor)
        assertEquals(TemplateStyle.PICKS.accent,TemplateDraft(style=TemplateStyle.PICKS).resolvedWaveColor)
        val custom=CustomLayout(waveColor=0xff123456.toInt())
        assertEquals(custom.waveColor,TemplateDraft(style=TemplateStyle.CUSTOM,custom=custom).resolvedWaveColor)
    }
}
