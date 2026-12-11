package com.jogic.studio

import org.junit.Assert.*
import org.junit.Test

class VinylPicksTest {
    private val draft=TemplateDraft(style=TemplateStyle.VINYL_PICKS)

    @Test fun separateRankedTemplatePreservesAllPicksDefaults() {
        val picks=TemplateDraft(style=TemplateStyle.PICKS)
        assertTrue(draft.style.availableForNew)
        assertTrue(draft.style.isPicks)
        assertTrue(draft.style.hasVinylDisc)
        assertFalse(picks.style.hasVinylDisc)
        assertEquals(3,draft.cards.size)
        assertEquals(picks.cards,draft.cards)
        assertEquals(picks.motionBackground(),draft.motionBackground())
        assertEquals("BEST BEATS.",draft.motionTitleText())
        assertEquals(listOf("03.","02.","01."),draft.cards.indices.map { draft.renderedSlot(it,TextSlot.MARK) })
        assertEquals(picks.style.editableTextSlots(),draft.style.editableTextSlots())
        assertEquals(picks.progressWindow(),draft.progressWindow())
        assertEquals(picks.waveWindow(),draft.waveWindow())
        assertTrue(draft.motionFrame(0,17900).swipe>0f)
        assertTrue(draft.motionFrame(1,17900).swipe>0f)
        assertEquals(0f,draft.motionFrame(2,17900).swipe,0f)
        draft.validate()
    }

    @Test fun jacketAndRecordAreCenteredAndLeaveRankTextUnobstructed() {
        val g=draft.vinylGeometry(0)
        val w=draft.coverWindow(0)!!
        assertEquals(w.left+w.width,g.visibleDiscLeft,0.001f)
        assertEquals(w.centerY,g.centerY,0.001f)
        assertEquals(540f,(w.left+g.centerX+g.radius)/2f,0.001f)
        assertTrue(g.centerX+g.radius<=1080f)
        assertTrue(g.centerY+g.radius<1365f)
        assertTrue(w.top+w.height<1365f)
        assertEquals(180f,vinylAngle(900),0.001f)
    }

    @Test fun discOnlyAndIndependentMediaAdjustmentsWork() {
        val only=draft.copy(vinylSleeve=false)
        assertNull(only.coverWindow(0))
        assertEquals(540f,only.vinylGeometry(0).centerX,0.001f)
        val moved=draft.withMediaArea(1,MediaArea(10,20,30,40))
        val w=moved.coverWindow(1)!!
        assertEquals(w.left+w.width,moved.vinylGeometry(1).centerX,0.001f)
        assertEquals(draft.vinylGeometry(0),moved.vinylGeometry(0))
        val full=only.fullMediaArea(0)
        assertTrue(full.vinylSleeve)
        assertEquals(1080f,full.vinylGeometry(0).visibleDiscLeft,0.001f)
        assertEquals(MediaArea.FULL.window(),full.coverWindow(0))
    }
}
