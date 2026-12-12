package com.jogic.studio

import org.junit.Assert.*
import org.junit.Test

class UnlimitedPicksTest {
    @Test fun rankedDesignsCanAppendFarBeyondOldCountAndDurationLimits() {
        for(style in listOf(TemplateStyle.PICKS,TemplateStyle.VINYL_PICKS)) {
            var d=TemplateDraft(style=style)
            assertEquals(3,d.cards.size)
            repeat(97) {
                assertTrue(d.canAddCard())
                d=d.copy(cards=d.cards+TemplateCard(durationMs=d.newCardDuration()))
            }
            assertEquals(100,d.cards.size)
            assertTrue(d.totalMs>59000)
            assertTrue(d.canExportDuration())
            assertEquals("TOP 100",d.cardLabel(0))
            assertEquals("100.",d.renderedSlot(0,TextSlot.MARK))
            assertEquals("01.",d.renderedSlot(99,TextSlot.MARK))
            assertTrue(d.canAddCard())
            assertEquals(59000L,d.maxCardDuration(0))
            d.validate()
        }
    }
    @Test fun sourceTrimStillLimitsEachSongAndOtherDesignsRetainExistingLimits() {
        val card=TemplateCard(audio="content://song",sourceMs=30000,startMs=20000,durationMs=10000)
        val d=TemplateDraft(style=TemplateStyle.PICKS,cards=List(20){card})
        assertEquals(10000L,d.maxCardDuration(7))
        d.validate()
        assertTrue(runCatching { d.copy(cards=listOf(card.copy(durationMs=10001))).validate() }.isFailure)
        assertTrue(runCatching { d.copy(cards=listOf(TemplateCard(durationMs=60000))).validate() }.isFailure)
        val other=TemplateDraft(style=TemplateStyle.VINYL,cards=List(8){TemplateCard(durationMs=1000)})
        assertFalse(other.canAddCard())
        assertFalse(other.copy(cards=List(8){TemplateCard(durationMs=10000)}).canExportDuration())
    }
    @Test fun aLongRankingUsesBoundedNeighborPreviewAndCorrectTimeline() {
        val d=TemplateDraft(style=TemplateStyle.VINYL_PICKS,cards=List(100){TemplateCard(durationMs=10000)})
        assertEquals(listOf(0,1),d.previewCardIndices(0))
        assertEquals(listOf(50,51,49),d.previewCardIndices(50))
        assertEquals(listOf(99,98),d.previewCardIndices(99))
        assertTrue(d.motionFrame(50,9900).swipe>0f)
        assertEquals(0f,d.motionFrame(99,9900).swipe,0f)
        val clock=PreviewTimeline(d.cards.map { it.durationMs })
        assertEquals(PreviewTimeline.Point(99,9000L),clock.locate(999000L))
        assertEquals(999000L,clock.global(99,9000L))
    }
}
