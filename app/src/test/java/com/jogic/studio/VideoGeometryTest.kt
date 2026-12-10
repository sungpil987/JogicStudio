package com.jogic.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoGeometryTest {
    @Test fun allAspectRatiosFillWindowWithoutStretchingAtDefaultZoom() {
        for((w,h) in listOf(1920 to 1080,1080 to 1920,1080 to 1080,3840 to 360,360 to 3840)) {
            val full=VideoGeometry.fit(w,h,100)
            assertTrue(full.width>=VideoGeometry.WIDTH-0.001f)
            assertTrue(full.height>=VideoGeometry.HEIGHT-0.001f)
            assertTrue(kotlin.math.abs(full.width-VideoGeometry.WIDTH)<.001f || kotlin.math.abs(full.height-VideoGeometry.HEIGHT)<.001f)
            for(percent in listOf(25,50,75,100,400)) {
                val f=VideoGeometry.fit(w,h,percent)
                assertEquals(w.toFloat()/h,f.width/f.height,0.001f)
            }
        }
    }
    @Test fun sliderChangesBothDimensionsProportionally() {
        val full=VideoGeometry.fit(1920,1080,100)
        val half=VideoGeometry.fit(1920,1080,50)
        assertEquals(full.width/2,half.width,0.001f)
        assertEquals(full.height/2,half.height,0.001f)
        val double=VideoGeometry.fit(1920,1080,200)
        assertEquals(full.width*2,double.width,0.001f)
        assertEquals(full.height*2,double.height,0.001f)
        assertEquals(VideoGeometry.fit(1920,1080,400),VideoGeometry.fit(1920,1080,500))
    }
    @Test fun zoomCanCropBothOrientationsWhilePreservingAspectRatio() {
        for((w,h) in listOf(1920 to 1080,1080 to 1920,1080 to 1080)) {
            val zoom=VideoGeometry.fit(w,h,400)
            assertTrue(zoom.width>VideoGeometry.WIDTH && zoom.height>VideoGeometry.HEIGHT)
            assertEquals(w.toFloat()/h,zoom.width/zoom.height,0.001f)
        }
    }
    @Test fun customVideoUsesMovableViewportAndSameAspectRatio() {
        val box=LayerBox(10,20,50,25)
        val window=VideoGeometry.window(box)
        assertEquals(108f,window.left,0.01f)
        assertEquals(384f,window.top,0.01f)
        assertEquals(540f,window.width,0.01f)
        assertEquals(480f,window.height,0.01f)
        assertEquals(-.3f,window.ndcX,0.01f)
        assertEquals(.35f,window.ndcY,0.01f)
        val fit=VideoGeometry.fit(1920,1080,100,window)
        assertEquals(480f,fit.height,0.01f)
        assertTrue(fit.width>=window.width)
        assertEquals(1920f/1080f,fit.width/fit.height,0.001f)
        val draft=TemplateDraft(style=TemplateStyle.VIDEO_CUSTOM,custom=CustomLayout().withBox(CustomLayer.VIDEO,box))
        assertEquals(window,VideoGeometry.window(draft))
        assertEquals(VideoGeometry.DEFAULT,VideoGeometry.window(draft.copy(style=TemplateStyle.VIDEO)))
    }
    @Test fun videoRegionCenteredAndSeparatedFromText() {
        assertEquals(540f,(VideoGeometry.LEFT+VideoGeometry.RIGHT)/2,0.001f)
        assertEquals(960f,(VideoGeometry.TOP+VideoGeometry.BOTTOM)/2,0.001f)
        assertTrue(VideoGeometry.TOP>458f)
        assertTrue(VideoGeometry.BOTTOM<1430f)
    }
}
