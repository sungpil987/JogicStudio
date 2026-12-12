package com.jogic.studio

import org.junit.Assert.*
import org.junit.Test

class EditorSectionTest {
    @Test fun everyActiveDesignHasRelevantNonduplicatedShortcuts() {
        for(style in TemplateStyle.entries.filter { it.availableForNew }) {
            val tabs=style.editorSections()
            assertEquals(tabs.size,tabs.distinct().size)
            assertTrue(tabs.containsAll(listOf(EditorSection.TEXT,EditorSection.MEDIA,EditorSection.SIZE,EditorSection.WAVE)))
            assertEquals(!style.isVideo,EditorSection.CARDS in tabs)
            assertEquals(!style.isVideo,EditorSection.AUDIO in tabs)
            assertEquals(style.hasVinylDisc,EditorSection.LP in tabs)
        }
    }
    @Test fun ratioStaysExactAcrossRepeatedScalingAndMovement() {
        for(style in TemplateStyle.entries.filter { it.availableForNew }) {
            val draft=TemplateDraft(style=style)
            val base=if(style.isVideo)VideoGeometry.window(draft) else draft.coverWindow(0)!!
            var area=draft.mediaControlArea(0).centered()
            val ratio=base.width/base.height
            for(size in area.minUniformSize..100) {
                area=area.resizeUniform(size)
                val window=area.window()
                assertEquals(ratio,window.width/window.height,.0001f)
                assertEquals(540f,window.centerX,.01f)
                assertEquals(960f,window.centerY,.01f)
                assertTrue(window.left>=0 && window.top>=0 && window.left+window.width<=1080.01f && window.top+window.height<=1920.01f)
            }
            area=area.resizeUniform(50).move(x=0f,y=0f)
            val moved=area.resizeUniform(30)
            assertEquals(ratio,moved.window().width/moved.window().height,.0001f)
            val saved=draft.withMediaArea(0,moved)
            val result=if(style.isVideo)VideoGeometry.window(saved) else saved.coverWindow(0)!!
            assertEquals(moved.window(),result)
        }
    }
    @Test fun squareAlbumRemainsSquareAtEverySize() {
        val base=TemplateDraft(style=TemplateStyle.PICKS).mediaControlArea(0)
        for(size in base.minUniformSize..100) {
            val w=base.resizeUniform(size).window()
            assertEquals(w.width,w.height,.001f)
        }
        val full=TemplateDraft(style=TemplateStyle.PICKS).fullMediaArea(0)
        assertEquals(MediaArea.FULL.window(),full.coverWindow(0))
    }
}
