package com.jogic.studio

import org.junit.Assert.*
import org.junit.Test

class DesignMotionTest {
    @Test fun everyActiveDesignUsesSharedMotionAndSafeProgress() {
        for(style in TemplateStyle.entries.filter { it.availableForNew }) {
            val d=TemplateDraft(style=style,title="Intro")
            assertTrue(style.usesDesignMotion)
            assertEquals(!style.isVideo,style.usesPageMotion)
            assertEquals(0f,d.motionFrame(0,0L).reveal,0f)
            assertEquals(1f,d.motionFrame(0,PicksMotion.introEnd(d.cards[0].durationMs)).reveal,0f)
            val w=d.progressWindow()!!
            assertTrue(w.left>=0 && w.top>=0 && w.left+w.width<=1080 && w.top+w.height<=1920)
            if(!style.isVideo) assertNotNull(d.coverWindow(0))
        }
    }
    @Test fun audioPageMotionSwipesAndNextCardResetsProgress() {
        for(style in TemplateStyle.entries.filter { it.usesPageMotion }) {
            val d=TemplateDraft(style=style,cards=List(2){TemplateCard(durationMs=10000)})
            assertTrue(d.motionFrame(0,9900).swipe>0)
            assertEquals(1f,d.motionFrame(1,0).reveal,0f)
            assertEquals(0f,CoverVideoClock.progress(0,10000),0f)
        }
    }
    @Test fun videoWaveUsesOriginalAudioAndCustomProgressCanBeHidden() {
        val clip=TemplateCard(video="content://clip",videoHasAudio=true,durationMs=10000)
        val d=TemplateDraft(style=TemplateStyle.VIDEO_CUSTOM,cards=listOf(clip))
        assertEquals(clip.video,d.waveCard(0).audio)
        assertEquals(0L,d.waveCard(0).startMs)
        assertEquals("",d.copy(cards=listOf(clip.copy(videoHasAudio=false))).waveCard(0).audio)
        assertNull(d.copy(custom=d.custom.withBox(CustomLayer.PROGRESS,d.custom.box(CustomLayer.PROGRESS).copy(visible=false))).progressWindow())
    }
    @Test fun redundantLabelsDefaultHiddenButCanBeRestored() {
        val vinyl=TemplateDraft(style=TemplateStyle.VINYL)
        assertEquals("",vinyl.vinylRenderedText(0,TextRole.BRAND))
        assertEquals("JOGIC / RECORD CLUB",vinyl.withVinylVisibility(0,TextRole.BRAND,true).vinylRenderedText(0,TextRole.BRAND))
        for(style in TemplateStyle.entries.filter { it.availableForNew && it!=TemplateStyle.VINYL }) {
            val d=TemplateDraft(style=style)
            assertEquals("",d.renderedSlot(0,TextSlot.BRAND))
            assertTrue(d.withSlotVisibility(0,TextSlot.BRAND,true).renderedSlot(0,TextSlot.BRAND).isNotBlank())
        }
    }
}
