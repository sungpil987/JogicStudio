package com.jogic.studio

import org.junit.Assert.*
import org.junit.Test

class PicksMotionTest {
    private val durations=listOf(18000L,18000L,18000L)
    @Test fun titleOnlyThenRevealWithoutChangingClipDurations() {
        assertEquals(0f,PicksMotion.frame(durations,0,0).reveal,0.001f)
        assertEquals(0f,PicksMotion.frame(durations,0,1000).titleProgress,0.001f)
        assertTrue(PicksMotion.frame(durations,0,1400).titleProgress in 0.01f..0.99f)
        assertEquals(1f,PicksMotion.frame(durations,0,1620).titleProgress,0.001f)
        assertEquals(1f,PicksMotion.frame(durations,1,0).reveal,0.001f)
        assertEquals(54000L,PreviewTimeline(durations).total)
    }
    @Test fun swipeCompletesAtNextCardBoundaryAndNeverOnLastCard() {
        assertEquals(0f,PicksMotion.frame(durations,0,17560).swipe,0.001f)
        assertEquals(0.5f,PicksMotion.frame(durations,0,17780).swipe,0.001f)
        assertEquals(1f,PicksMotion.frame(durations,0,18000).swipe,0.001f)
        assertEquals(0f,PicksMotion.frame(durations,1,0).swipe,0.001f)
        assertEquals(0f,PicksMotion.frame(durations,2,18000).swipe,0.001f)
    }
    @Test fun shortClipsKeepIntroAndSwipeSeparate() {
        val short=listOf(1000L,1000L)
        val frame=PicksMotion.frame(short,0,PicksMotion.introEnd(1000))
        assertEquals(1f,frame.reveal,0.001f)
        assertEquals(0f,frame.swipe,0.001f)
    }
    @Test fun rankingsAndDefaultLabels() {
        val draft=TemplateDraft(style=TemplateStyle.PICKS)
        assertEquals(listOf("03.","02.","01."),draft.cards.indices.map { draft.renderedSlot(it,TextSlot.MARK) })
        for(slot in listOf(TextSlot.BRAND,TextSlot.HEADER_META,TextSlot.FOOTER)) {
            assertEquals("",draft.renderedSlot(0,slot))
            val restored=draft.withSlotVisibility(0,slot,true)
            assertEquals(draft.slotValue(0,slot),restored.renderedSlot(0,slot))
            assertEquals("",restored.withSlotVisibility(0,slot,false).renderedSlot(0,slot))
        }
    }
}
