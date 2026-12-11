package com.jogic.studio

import org.junit.Assert.*
import org.junit.Test

class MediaAreaTest {
    @Test fun everyActiveDesignSupportsFullFrameAndReset() {
        for(style in TemplateStyle.entries.filter { it.availableForNew }) {
            val d=TemplateDraft(style=style)
            val original=if(style.isVideo)VideoGeometry.window(d) else d.coverWindow(0)
            val full=d.fullMediaArea(0)
            val viewport=if(style.isVideo)VideoGeometry.window(full) else full.coverWindow(0)
            assertNotNull(viewport)
            assertEquals(0f,viewport!!.left,.01f)
            assertEquals(0f,viewport.top,.01f)
            assertEquals(1080f,viewport.width,.01f)
            assertEquals(1920f,viewport.height,.01f)
            val reset=full.withMediaArea(0,null)
            assertEquals(original,if(style.isVideo)VideoGeometry.window(reset) else reset.coverWindow(0))
        }
    }
    @Test fun resizeKeepsViewportInFrameAndAllowsIndependentWidthHeight() {
        val base=MediaArea(6,25,78,44)
        assertEquals(MediaArea.FULL.window(),base.resize(100,100).window())
        val small=base.resize(20,30)
        assertEquals(20,small.width)
        assertEquals(30,small.height)
        assertTrue(small.x>=0 && small.y>=0 && small.x+small.width<=100 && small.y+small.height<=100)
        assertEquals(MediaArea(95,0,5,5).window(),MediaArea(120,-50,0,1).fit().window())
    }
    @Test fun versusResizesIndependentlyAndActiveMediaIsDrawnLast() {
        val d=TemplateDraft(style=TemplateStyle.VS)
        val full=d.fullMediaArea(0)
        assertEquals(d.coverWindow(1),full.coverWindow(1))
        assertEquals(listOf(1,0),full.mediaDrawOrder(0))
        assertEquals(listOf(0,1),full.mediaDrawOrder(1))
    }
    @Test fun customSizeUsesTheSameLayerAsExistingLayoutEditor() {
        val d=TemplateDraft(style=TemplateStyle.CUSTOM)
        val resized=d.withMediaArea(0,MediaArea(20,30,40,50))
        assertEquals(MediaArea(20,30,40,50).toLayerBox(),resized.custom.box(CustomLayer.COVER))
        assertEquals(VideoGeometry.window(resized.custom.box(CustomLayer.COVER)),resized.coverWindow(0))
    }
    @Test fun vinylDiscMovesAndResizesWithSleeveAndFullScreenCoversIt() {
        val d=TemplateDraft(style=TemplateStyle.VINYL)
        assertEquals(VinylGeometry.forSleeve(true),d.vinylGeometry(0))
        val adjusted=d.withMediaArea(0,MediaArea(10,20,30,40))
        val geo=adjusted.vinylGeometry(0)
        val w=adjusted.coverWindow(0)!!
        assertEquals(w.left+w.width,geo.centerX,.01f)
        assertEquals(w.centerY,geo.centerY,.01f)
        assertTrue(geo.radius<VinylGeometry.forSleeve(true).radius)
        val full=d.copy(vinylSleeve=false).fullMediaArea(0)
        assertTrue(full.vinylSleeve)
        assertEquals(1080f,full.vinylGeometry(0).visibleDiscLeft,.01f)
    }
    @Test fun exactCenterNeverDriftsEvenAfterRepeatedOddSizesAndFullScreen() {
        var area=MediaArea(6,25,78,44).centered()
        for(w in 5..100) {
            area=area.resize(w=w,h=105-w)
            assertEquals(540f,area.window().centerX,.01f)
            assertEquals(960f,area.window().centerY,.01f)
        }
        assertEquals(0f,area.resize(w=100,h=100).rightMargin,.001f)
        val smaller=area.resize(w=33,h=45)
        assertEquals(smaller.x,smaller.rightMargin,.001f)
        assertEquals(smaller.y,smaller.bottomMargin,.001f)
    }
    @Test fun movingToAnEdgeSetsNewAnchorAndResizeRestoresItAfterClamping() {
        val right=MediaArea(0,10,30,40).move(x=70f)
        assertEquals(0f,right.rightMargin,.001f)
        val wide=right.resize(w=100)
        assertEquals(0f,wide.rightMargin,.001f)
        assertEquals(right,right.resize(w=100).resize(w=30))
    }
    @Test fun centeredCustomMediaUsesExactCoordinatesInPreviewAndExport() {
        val d=TemplateDraft(style=TemplateStyle.VIDEO_CUSTOM).withMediaArea(0,MediaArea(6,27,39,45).centered())
        assertEquals(540f,VideoGeometry.window(d).centerX,.01f)
        assertEquals(960f,VideoGeometry.window(d).centerY,.01f)
        assertEquals(d.mediaControlArea(0).window(),VideoGeometry.window(d))
    }
    @Test fun defaultMediaHasSymmetricHorizontalMargins() {
        val picks=TemplateDraft(style=TemplateStyle.PICKS).coverWindow(0)!!
        assertEquals(540f,picks.centerX,.01f)
        val vs=TemplateDraft(style=TemplateStyle.VS)
        assertEquals(vs.coverWindow(0)!!.left,1080f-vs.coverWindow(1)!!.let { it.left+it.width },.01f)
    }

}
