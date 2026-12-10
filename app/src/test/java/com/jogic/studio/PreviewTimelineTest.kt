package com.jogic.studio

import org.junit.Assert.assertEquals
import org.junit.Test

class PreviewTimelineTest {
    @Test fun seekAcrossCardsUsesLocalTimeAndHandlesBoundaries() {
        val t=PreviewTimeline(listOf(10000L,15000L,8000L))
        assertEquals(33000L,t.total)
        assertEquals(PreviewTimeline.Point(0,0),t.locate(-100))
        assertEquals(PreviewTimeline.Point(0,9999),t.locate(9999))
        assertEquals(PreviewTimeline.Point(1,0),t.locate(10000))
        assertEquals(PreviewTimeline.Point(1,2500),t.locate(12500))
        assertEquals(PreviewTimeline.Point(2,0),t.locate(25000))
        assertEquals(PreviewTimeline.Point(2,8000),t.locate(50000))
        assertEquals(12500L,t.global(1,2500))
        assertEquals(25000L,t.global(1,20000))
    }

    @Test fun singleVideoKeepsFullThreeMinuteSeekRange() {
        val t=PreviewTimeline(listOf(180000L))
        assertEquals(PreviewTimeline.Point(0,123456),t.locate(123456))
        assertEquals(PreviewTimeline.Point(0,180000),t.locate(180000))
        assertEquals(123456L,t.global(0,123456))
    }
}
