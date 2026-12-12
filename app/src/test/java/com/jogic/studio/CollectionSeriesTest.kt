package com.jogic.studio

import org.junit.Assert.*
import org.junit.Test

class CollectionSeriesTest {
    @Test fun startsAtOneWithAStandaloneSongAndARecord() {
        val d=TemplateDraft(style=TemplateStyle.COLLECTION)
        assertEquals(1,d.cards.size)
        assertEquals("1/100",d.renderedSlot(0,TextSlot.MARK))
        assertEquals("명곡 100곡 모으기",d.motionTitleText())
        assertTrue(d.style.hasVinylDisc)
        assertFalse(d.style.isPicks)
        assertNotNull(d.coverWindow(0))
        assertTrue(d.style.usesPageMotion)
        assertTrue(d.canAddCard())
        d.validate()
    }
    @Test fun multipleSongsCountUpWithSwipesAndIndependentText() {
        val d=TemplateDraft(style=TemplateStyle.COLLECTION,collection=CollectionSeries(37,100),
            cards=List(3){TemplateCard(durationMs=10000)})
        assertEquals(listOf("37/100","38/100","39/100"),d.cards.indices.map { d.renderedSlot(it,TextSlot.MARK) })
        assertEquals("37–39/100",d.collection.range(d.cards.size))
        assertTrue(d.motionFrame(0,9900).swipe>0)
        assertTrue(d.motionFrame(1,9900).swipe>0)
        assertEquals(0f,d.motionFrame(2,9900).swipe,0f)
        assertEquals("38/100",d.withSlotValue(1,TextSlot.MARK,"Custom").withSlotValue(1,TextSlot.MARK,null).renderedSlot(1,TextSlot.MARK))
        assertEquals("",d.withSlotVisibility(1,TextSlot.MARK,false).renderedSlot(1,TextSlot.MARK))
        d.validate()
    }
    @Test fun nextPartPreservesDesignWithoutCopyingMusicOrOverwritingSource() {
        val d=TemplateDraft(id="old",style=TemplateStyle.COLLECTION,title="My series",collection=CollectionSeries(12,50),
            cards=List(2){TemplateCard(durationMs=15000,audio="old-song",sourceMs=60000,cover="old-image")},
            vinylArt=VinylArt.PICTURE,waveColor=123)
        val next=d.nextCollectionPart("new","002")!!
        assertEquals("new",next.id)
        assertEquals("14/50",next.renderedSlot(0,TextSlot.MARK))
        assertEquals("My series",next.motionTitleText())
        assertEquals(d.vinylArt,next.vinylArt)
        assertEquals(d.waveColor,next.waveColor)
        assertEquals("",next.cards.single().audio)
        assertEquals("",next.cards.single().cover)
        assertEquals("12/50",d.renderedSlot(0,TextSlot.MARK))
        assertEquals("old-song",d.cards[0].audio)
        next.validate()
    }
    @Test fun lastNumberCannotOverflowAndGoalUpdatesDefaultHeading() {
        val d=TemplateDraft(style=TemplateStyle.COLLECTION,collection=CollectionSeries(20,20))
        assertFalse(d.canAddCard())
        assertNull(d.nextCollectionPart("new","002"))
        assertEquals("명곡 20곡 모으기",d.motionTitleText())
        assertFalse(CollectionSeries(20,20).isValid(2))
        assertEquals(CollectionSeries(19,20),CollectionSeries(20,20).fit(2))
        assertTrue(runCatching { d.copy(cards=List(2){TemplateCard()}).validate() }.isFailure)
        assertEquals("03.",TemplateDraft(style=TemplateStyle.PICKS).renderedSlot(0,TextSlot.MARK))
    }
}
