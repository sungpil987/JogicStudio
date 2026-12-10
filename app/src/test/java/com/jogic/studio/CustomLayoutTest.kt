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
        assertEquals(9,TemplateStyle.entries.size)
        for(style in TemplateStyle.entries) {
            val draft=TemplateDraft(style=style)
            draft.validate()
            assertTrue(draft.totalMs in 1000..59000)
        }
    }
}
