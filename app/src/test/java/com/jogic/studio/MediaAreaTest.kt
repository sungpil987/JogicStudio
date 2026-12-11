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
        assertEquals(MediaArea(0,0,100,100),base.resize(100,100))
        val small=base.resize(20,30)
        assertEquals(20,small.width)
        assertEquals(30,small.height)
        assertTrue(small.x>=0 && small.y>=0 && small.x+small.width<=100 && small.y+small.height<=100)
        assertEquals(MediaArea(95,0,5,5),MediaArea(120,-50,0,1).fit())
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
        assertEquals(LayerBox(20,30,40,50,true),resized.custom.box(CustomLayer.COVER))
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
}
