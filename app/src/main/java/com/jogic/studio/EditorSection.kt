package com.jogic.studio

/** Only one settings category is visible at a time. Navigation stays outside the scroll panel. */
internal enum class EditorSection(val label:String) {
    CARDS("카드"), TEXT("글씨"), MEDIA("미디어"), SIZE("크기"), AUDIO("음원"), WAVE("파형"), LP("LP")
}
internal fun TemplateStyle.editorSections():List<EditorSection> = if(isVideo)
    listOf(EditorSection.MEDIA,EditorSection.SIZE,EditorSection.TEXT,EditorSection.WAVE)
else buildList {
    add(EditorSection.CARDS)
    add(EditorSection.TEXT)
    add(EditorSection.MEDIA)
    if(usesPageMotion)add(EditorSection.SIZE)
    add(EditorSection.AUDIO)
    add(EditorSection.WAVE)
    if(hasVinylDisc)add(EditorSection.LP)
}
