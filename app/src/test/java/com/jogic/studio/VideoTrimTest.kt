package com.jogic.studio

import org.junit.Assert.*
import org.junit.Test

class VideoTrimTest {
    @Test fun startsLaterWithoutRunningBeyondSourceAndAudioUsesSameRange() {
        val base=TemplateCard(video="content://clip",videoHasAudio=true,videoWidth=1920,videoHeight=1080,sourceMs=30000,durationMs=30000)
        val trimmed=base.withVideoTrimStart(12000)
        assertEquals(12000L,trimmed.videoTrimStartMs)
        assertEquals(18000L,trimmed.durationMs)
        assertEquals(30000L,trimmed.videoSourceMs)
        assertEquals(30000L,trimmed.withVideoTrimStart(0).durationMs)
        val short=trimmed.withVideoTrimLength(5000)
        val draft=TemplateDraft(style=TemplateStyle.VIDEO,cards=listOf(short))
        draft.validate()
        assertEquals(5000L,draft.totalMs)
        assertEquals(12000L,draft.waveCard(0).startMs)
        assertEquals(5000L,draft.waveCard(0).durationMs)
        assertEquals(base.video,draft.waveCard(0).audio)
        assertEquals(29000L,base.withVideoTrimStart(99999).videoTrimStartMs)
        assertEquals(1000L,base.withVideoTrimStart(99999).durationMs)
    }
    @Test fun coverLoopNeverIncludesEarlierPartAndMusicTrimUnaffected() {
        val card=TemplateCard(coverVideo="video",coverVideoMs=10000,coverVideoStartMs=3000,coverVideoSize=225,
            audio="song",startMs=4000,sourceMs=30000,durationMs=15000)
        TemplateDraft(style=TemplateStyle.PICKS,cards=listOf(card)).validate()
        assertEquals(3000L,CoverVideoClock.position(0,10000,3000))
        assertEquals(9999L,CoverVideoClock.position(6999,10000,3000))
        assertEquals(3000L,CoverVideoClock.position(7000,10000,3000))
        assertEquals(4000L,card.startMs)
        assertEquals(15000L,card.durationMs)
    }
    @Test fun changingStartKeepsLengthWhenItFits() {
        val base=TemplateCard(sourceMs=30000,durationMs=6000,videoTrimStartMs=10000)
        val changed=base.withVideoTrimStart(2000)
        assertEquals(2000L,changed.videoTrimStartMs)
        assertEquals(6000L,changed.durationMs)
    }
}
