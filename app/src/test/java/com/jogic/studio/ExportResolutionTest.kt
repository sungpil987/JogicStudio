package com.jogic.studio
import org.junit.Assert.*
import org.junit.Test

class ExportResolutionTest {
    @Test fun portraitAndLandscapeCodedPortraitAreEquivalent() {
        val expected=ExportResolution(1080,1920)
        assertEquals(expected,ExportResolution.fromEncoded(1080,1920,0))
        assertEquals(expected,ExportResolution.fromEncoded(1920,1080,90))
        assertEquals(expected,ExportResolution.fromEncoded(1920,1080,270))
        assertEquals(expected,ExportResolution.fromEncoded(1920,1080,-90))
        assertTrue(expected.isPortrait9x16)
    }
    @Test fun supportedPortraitFallbackKeepsAspect() {
        assertTrue(ExportResolution.fromEncoded(1280,720,90).isPortrait9x16)
        assertTrue(ExportResolution(608,1080).isPortrait9x16)
        assertFalse(ExportResolution.fromEncoded(1920,1080,0).isPortrait9x16)
        assertFalse(ExportResolution.fromEncoded(1080,1920,90).isPortrait9x16)
        assertFalse(ExportResolution(1080,1080).isPortrait9x16)
        assertFalse(ExportResolution(0,0).isPortrait9x16)
    }
}
