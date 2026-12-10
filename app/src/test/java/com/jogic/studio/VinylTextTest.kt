package com.jogic.studio

import org.junit.Assert.*
import org.junit.Test

class VinylTextTest {
    private val draft=TemplateDraft(style=TemplateStyle.VINYL,title="결혼식 추천곡",episode="002",
        cards=listOf(TemplateCard(title="Sweet Life",artist="Frank Ocean"),TemplateCard(title="Another Song")))
    @Test fun absentSettingsPreserveExistingLabelsAndDynamicNumbers() {
        assertEquals(VinylTextSettings(),VinylTextSettings.read(null))
        assertEquals("JOGIC / RECORD CLUB",draft.vinylRenderedText(0,TextRole.BRAND))
        assertEquals("SIDE A  /  02",draft.vinylRenderedText(1,TextRole.ACCENT))
        assertEquals("COLLECTION  /  002",draft.vinylRenderedText(0,TextRole.META))
        assertEquals("Sweet Life",draft.vinylRenderedText(0,TextRole.TRACK))
    }
    @Test fun eachRoleCanBeEditedHiddenAndRestoredWithoutLosingText() {
        for(role in TextRole.entries) {
            val changed=draft.withVinylText(0,role,"새 문구")
            val hidden=changed.withVinylVisibility(0,role,false)
            assertEquals("",hidden.vinylRenderedText(0,role))
            assertEquals("새 문구",hidden.vinylTextValue(0,role))
            assertEquals("새 문구",hidden.withVinylVisibility(0,role,true).vinylRenderedText(0,role))
            assertEquals("",changed.withVinylText(0,role,"").vinylRenderedText(0,role))
        }
    }
    @Test fun projectLabelsApplyToAllCardsButCardLabelsFollowTheirOwnCard() {
        val changed=draft.withVinylText(0,TextRole.BRAND,"MY CLUB").withVinylText(0,TextRole.ACCENT,"SIDE B")
        assertEquals("MY CLUB",changed.vinylRenderedText(1,TextRole.BRAND))
        assertEquals("SIDE A  /  02",changed.vinylRenderedText(1,TextRole.ACCENT))
        assertEquals("SIDE B",changed.copy(cards=changed.cards.reversed()).vinylRenderedText(1,TextRole.ACCENT))
        assertEquals("SIDE A  /  01",changed.withVinylText(0,TextRole.ACCENT,null).vinylRenderedText(0,TextRole.ACCENT))
        assertEquals("COLLECTION  /  003",changed.copy(episode="003").vinylRenderedText(1,TextRole.META))
    }
    @Test fun editableTitlesStaySynchronizedWithProjectAndCardNames() {
        val changed=draft.withVinylText(0,TextRole.TITLE,"New title").withVinylText(0,TextRole.TRACK,"New track")
        assertEquals("New title",changed.title)
        assertEquals("New track",changed.cards[0].title)
        assertEquals("Another Song",changed.cards[1].title)
    }
}
