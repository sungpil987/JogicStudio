package com.jogic.studio

import org.junit.Assert.*
import org.junit.Test

class TemplateTextTest {
    @Test fun everyRemainingDesignHasEditableOutputText() {
        assertEquals(9,TemplateStyle.entries.count { it.availableForNew })
        assertEquals(SlotSettings(),SlotSettings.read(null))
        TemplateStyle.entries.filter { it.availableForNew && it!=TemplateStyle.VINYL }.forEach { style ->
            val draft=TemplateDraft(style=style)
            val slots=style.editableTextSlots()
            assertTrue(slots.isNotEmpty())
            assertTrue(slots.containsAll(listOf(TextSlot.BRAND,TextSlot.TITLE,TextSlot.TRACK,TextSlot.ARTIST,TextSlot.DETAIL)))
            for(slot in slots) {
                val edited=draft.withSlotValue(0,slot,"새 문구").withSlotVisibility(0,slot,true)
                assertEquals("새 문구",edited.renderedSlot(0,slot))
                val hidden=edited.withSlotVisibility(0,slot,false)
                assertEquals("",hidden.renderedSlot(0,slot))
                assertEquals("새 문구",hidden.slotValue(0,slot))
                assertEquals("새 문구",hidden.withSlotVisibility(0,slot,true).renderedSlot(0,slot))
                assertEquals("",edited.withSlotValue(0,slot,"").renderedSlot(0,slot))
                if(slot.fixed) assertEquals(draft.slotValue(0,slot),edited.withSlotValue(0,slot,null).slotValue(0,slot))
            }
        }
    }
    @Test fun distinctMetaAndAccentSlotsDoNotOverwriteEachOther() {
        val picks=TemplateDraft(style=TemplateStyle.PICKS,episode="007")
        val edited=picks.withSlotValue(0,TextSlot.HEADER_META,"ISSUE 8").withSlotValue(0,TextSlot.MARK,"1st")
        assertEquals("CURATED BY JOGIC",edited.slotValue(0,TextSlot.FOOTER))
        assertEquals("",edited.renderedSlot(0,TextSlot.FOOTER))
        assertEquals("02.",edited.renderedSlot(1,TextSlot.MARK))
        assertEquals("ISSUE 8",edited.renderedSlot(1,TextSlot.HEADER_META))
        val vs=TemplateDraft(style=TemplateStyle.VS)
        val v=vs.withSlotValue(0,TextSlot.CENTER,"OR").withSlotVisibility(0,TextSlot.PROMPT,false)
        assertEquals("OR",v.renderedSlot(1,TextSlot.CENTER))
        assertEquals("A.",v.renderedSlot(0,TextSlot.MARK))
        assertEquals("B.",v.renderedSlot(1,TextSlot.MARK))
        assertEquals("",v.renderedSlot(1,TextSlot.PROMPT))
    }
    @Test fun customTextUsesExistingLayoutVisibilityAndLabels() {
        val d=TemplateDraft(style=TemplateStyle.CUSTOM,custom=CustomLayout(brand="MY LOGO"))
        assertEquals("MY LOGO",d.renderedSlot(0,TextSlot.BRAND))
        assertFalse(d.slotVisible(0,TextSlot.BADGE))
        val show=d.withSlotValue(0,TextSlot.BADGE,"HOT").withSlotVisibility(0,TextSlot.BADGE,true)
        assertEquals("HOT",show.custom.badge)
        assertTrue(show.custom.box(CustomLayer.BADGE).visible)
        assertEquals(d.custom.box(CustomLayer.BADGE).x,show.custom.box(CustomLayer.BADGE).x)
        assertEquals("",show.copy(custom=show.custom.withBox(CustomLayer.BADGE,show.custom.box(CustomLayer.BADGE).copy(visible=false))).renderedSlot(0,TextSlot.BADGE))
    }
    @Test fun titlesAndCardMetadataStaySynchronized() {
        val d=TemplateDraft(style=TemplateStyle.VIDEO_CINEMA).withSlotValue(0,TextSlot.TITLE,"New title").withSlotValue(0,TextSlot.TRACK,"New video").withSlotValue(0,TextSlot.ARTIST,"Source")
        assertEquals("New title",d.title)
        assertEquals("New video",d.cards[0].title)
        assertEquals("Source",d.cards[0].artist)
    }
}
