package com.jogic.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class SpectrumAnalyzerTest {
    @Test fun silenceDoesNotCreateMotion() {
        val wave=SpectrumAnalyzer(FloatArray(SPECTRUM_RATE)).analyze(1000)
        for(b in 0 until SPECTRUM_BANDS) assertEquals(0f,wave.at(500,b),0.0001f)
    }
    @Test fun fixedFrequencyBandsReactToDifferentTones() {
        val signal=FloatArray(SPECTRUM_RATE) {
            val hz=if(it<SPECTRUM_RATE/2) 90.0 else 3000.0
            (0.8*sin(2*PI*hz*it/SPECTRUM_RATE)).toFloat()
        }
        val wave=SpectrumAnalyzer(signal).analyze(1000)
        assertTrue("bass responds to low tone",wave.at(250,3)>wave.at(750,3)+0.3f)
        assertTrue("high band responds to high tone",wave.at(750,18)>wave.at(250,18)+0.3f)
    }
    @Test fun interpolationDoesNotShiftBandsSideways() {
        val data=FloatArray(SPECTRUM_BANDS*2)
        data[2]=0.2f
        data[SPECTRUM_BANDS+2]=0.8f
        val wave=WaveSamples(data)
        assertEquals(0.5f,wave.at(10,2),0.0001f)
        assertEquals(0f,wave.at(10,3),0.0001f)
    }
}
