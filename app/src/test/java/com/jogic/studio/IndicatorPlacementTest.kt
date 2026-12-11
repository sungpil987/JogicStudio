package com.jogic.studio

import org.junit.Assert.*
import org.junit.Test

class IndicatorPlacementTest {
    @Test fun allActiveDesignsDefaultWaveAboveProgress() {
        for(style in TemplateStyle.entries.filter { it.availableForNew }) {
            val draft=TemplateDraft(style=style)
            val wave=draft.waveWindow()!!
            val progress=draft.progressWindow()!!
            assertTrue("${style.name} waveform above bar",wave.top+wave.height<progress.top)
            assertEquals(progress.left,wave.left,.01f)
            assertEquals(progress.width,wave.width,.01f)
            assertTrue(wave.top>=0f && progress.top+progress.height<=1920f)
        }
    }
    @Test fun waveFollowsBarUntilMovedIndependently() {
        val original=TemplateDraft(style=TemplateStyle.VS)
        val moved=original.withIndicatorBox(CustomLayer.PROGRESS,LayerBox(20,70,60,2))
        assertEquals(20,moved.indicatorBox(CustomLayer.WAVE).x)
        assertEquals(60,moved.indicatorBox(CustomLayer.WAVE).w)
        assertTrue(moved.waveWindow()!!.top+moved.waveWindow()!!.height<moved.progressWindow()!!.top)
        val independent=LayerBox(15,40,55,8)
        val custom=moved.withIndicatorBox(CustomLayer.WAVE,independent)
        val movedAgain=custom.withIndicatorBox(CustomLayer.PROGRESS,LayerBox(10,85,80,2))
        assertEquals(independent,movedAgain.indicatorBox(CustomLayer.WAVE))
        val reset=movedAgain.withIndicatorBox(CustomLayer.WAVE,null)
        assertTrue(reset.waveWindow()!!.top+reset.waveWindow()!!.height<reset.progressWindow()!!.top)
    }
    @Test fun visibilityAndIndependentPositionWorksForEveryDesign() {
        for(style in TemplateStyle.entries.filter { it.availableForNew }) {
            val draft=TemplateDraft(style=style)
            val wave=LayerBox(12,24,70,6)
            val bar=LayerBox(7,55,85,2)
            val updated=draft.withIndicatorBox(CustomLayer.WAVE,wave).withIndicatorBox(CustomLayer.PROGRESS,bar)
            assertEquals(VideoGeometry.window(wave),updated.waveWindow())
            assertEquals(bar.left,updated.progressWindow()!!.left,.01f)
            assertEquals(bar.top+bar.height/2,updated.progressWindow()!!.centerY,.01f)
            assertNull(updated.withIndicatorBox(CustomLayer.WAVE,wave.copy(visible=false)).waveWindow())
            assertNull(updated.withIndicatorBox(CustomLayer.PROGRESS,bar.copy(visible=false)).progressWindow())
            assertEquals(draft.waveWindow(),updated.withIndicatorBox(CustomLayer.WAVE,null).withIndicatorBox(CustomLayer.PROGRESS,null).waveWindow())
        }
    }
    @Test fun oldCustomWaveBelowBarMovesAboveButKeepsWidthAndVisibility() {
        val draft=TemplateDraft(style=TemplateStyle.CUSTOM)
            .withIndicatorBox(CustomLayer.WAVE,LayerBox(10,96,70,4,false))
        val migrated=draft.migrateIndicatorPlacement()
        val wave=migrated.indicatorBox(CustomLayer.WAVE)
        assertEquals(10,wave.x)
        assertEquals(70,wave.w)
        assertFalse(wave.visible)
        assertTrue(wave.y+wave.h<migrated.indicatorBox(CustomLayer.PROGRESS).y+migrated.indicatorBox(CustomLayer.PROGRESS).h/2)
    }

}
