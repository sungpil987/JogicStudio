package com.jogic.studio

import org.junit.Assert.*
import org.junit.Test

class CoverVideoClockTest {
    @Test fun progressRestartsAtEachRankAndIsContinuousWithinCard() {
        val timeline=PreviewTimeline(listOf(18000L,18000L,18000L))
        val dur=18000L
        for(i in 0..2) {
            val begin=timeline.locate(i*dur)
            val middle=timeline.locate(i*dur+9000)
            assertEquals(i,begin.index)
            assertEquals(0f,CoverVideoClock.progress(begin.localMs,dur),0.001f)
            assertEquals(.5f,CoverVideoClock.progress(middle.localMs,dur),0.001f)
        }
        assertEquals(1f,CoverVideoClock.progress(18000L,dur),0.001f)
    }
    @Test fun shorterCoverLoopsWithoutChangingOriginalAudioTrim() {
        assertEquals(0L,CoverVideoClock.position(5000L,5000L))
        assertEquals(250L,CoverVideoClock.position(10250L,5000L))
        val card=TemplateCard(audio="music",sourceMs=30000,startMs=4000,durationMs=15000,
            coverVideo="video",coverVideoMs=5000)
        val project=TemplateDraft(style=TemplateStyle.PICKS,cards=listOf(card))
        project.validate()
        assertEquals(15000L,project.totalMs)
        assertEquals(4000L,project.cards[0].startMs)
        assertEquals("music",project.cards[0].audio)
    }
}
