package com.jogic.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoGeometryTest {
    @Test fun allAspectRatiosFitWithoutStretchingOrCoveringText() {
        for((w,h) in listOf(1920 to 1080,1080 to 1920,1080 to 1080,3840 to 360,360 to 3840)) {
            for(percent in listOf(25,50,75,100)) {
                val f=VideoGeometry.fit(w,h,percent)
                assertTrue(f.width<=VideoGeometry.WIDTH+0.001f)
                assertTrue(f.height<=VideoGeometry.HEIGHT+0.001f)
                assertTrue(540f-f.width/2>=VideoGeometry.LEFT-0.001f)
                assertTrue(960f-f.height/2>=VideoGeometry.TOP-0.001f)
                assertTrue(960f+f.height/2<=VideoGeometry.BOTTOM+0.001f)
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
    @Test fun videoRegionCenteredAndSeparatedFromText() {
        assertEquals(540f,(VideoGeometry.LEFT+VideoGeometry.RIGHT)/2,0.001f)
        assertEquals(960f,(VideoGeometry.TOP+VideoGeometry.BOTTOM)/2,0.001f)
        assertTrue(VideoGeometry.TOP>458f)
        assertTrue(VideoGeometry.BOTTOM<1430f)
    }
}
