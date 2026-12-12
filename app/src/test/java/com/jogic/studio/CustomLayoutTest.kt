package com.jogic.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomLayoutTest {
    @Test fun defaultLayersAreInsideFrame() {
        for(layer in CustomLayer.entries) {
            val b=CustomLayout().box(layer)
            assertTrue(b.x>=0 && b.y>=0 && b.x+b.w<=100 && b.y+b.h<=100)
        }
    }
    @Test fun oversizedLayerIsClamped() {
        val b=LayerBox(90,-5,120,30).fit()
        assertEquals(LayerBox(0,0,100,30),b)
    }
    @Test fun movingOneLayerPreservesOthers() {
        val original=CustomLayout()
        val moved=original.withBox(CustomLayer.TRACK,LayerBox(20,30,40,15))
        assertEquals(LayerBox(20,30,40,15),moved.box(CustomLayer.TRACK))
        assertEquals(original.box(CustomLayer.COVER),moved.box(CustomLayer.COVER))
    }
    @Test fun newTemplatesHaveValidDefaultDurations() {
        assertEquals(14,TemplateStyle.entries.size)
        assertEquals(9,TemplateStyle.entries.count { it.availableForNew })
        assertEquals(setOf(TemplateStyle.NIGHT,TemplateStyle.TAPE,TemplateStyle.CHART,TemplateStyle.ARCHIVE,TemplateStyle.DECODED),TemplateStyle.entries.filterNot { it.availableForNew }.toSet())
        assertEquals(3,TemplateStyle.entries.count { it.isVideo })
        for(style in TemplateStyle.entries.filterNot { it.isVideo }) {
            val draft=TemplateDraft(style=style)
            draft.validate()
            assertTrue(draft.totalMs in 1000..59000)
        }
    }
    @Test fun videoTemplatesRequireAnImportedClipAndPreserveItsFullDuration() {
        for(style in TemplateStyle.entries.filter { it.isVideo }) {
            val blank=TemplateDraft(style=style)
            assertEquals(1,blank.cards.size)
            assertTrue(runCatching { blank.validate() }.isFailure)
            val card=blank.cards.single().copy(video="content://video/test",videoWidth=1920,videoHeight=1080,
                videoHasAudio=true,durationMs=120000,sourceMs=120000)
            val draft=blank.copy(cards=listOf(card))
            draft.validate()
            assertEquals(120000L,draft.totalMs)
            assertTrue(runCatching { draft.copy(cards=listOf(card.copy(durationMs=180001))).validate() }.isFailure)
        }
    }
}
