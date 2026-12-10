package com.jogic.studio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.pow
import kotlin.math.floor
import kotlin.math.ceil

internal const val SPECTRUM_RATE=24000
internal const val SPECTRUM_BANDS=24
private const val FFT_SIZE=1024
internal const val SPECTRUM_HOP_MS=20

/** Interpolated spectral levels: each fixed band has its own time series. */
internal class WaveSamples(private val bands:FloatArray) {
    fun at(ms:Long,band:Int):Float {
        if(ms<0 || band !in 0 until SPECTRUM_BANDS || bands.isEmpty()) return 0f
        val frame=ms/SPECTRUM_HOP_MS.toFloat()
        val i=frame.toInt()
        val n=bands.size/SPECTRUM_BANDS
        if(i !in 0 until n) return 0f
        val a=bands[i*SPECTRUM_BANDS+band]
        val b=bands[minOf(i+1,n-1)*SPECTRUM_BANDS+band]
        return a+(b-a)*(frame-i)
    }
    companion object { val EMPTY=WaveSamples(FloatArray(0)) }
}

/** 24 logarithmic frequency bands, using an overlapping Hann-windowed FFT. */
internal class SpectrumAnalyzer(private val signal:FloatArray) {
    private val real=DoubleArray(FFT_SIZE)
    private val imag=DoubleArray(FFT_SIZE)
    private val window=DoubleArray(FFT_SIZE){0.5-0.5*cos(2*PI*it/(FFT_SIZE-1))}
    private val cosines=DoubleArray(FFT_SIZE/2){cos(-2*PI*it/FFT_SIZE)}
    private val sines=DoubleArray(FFT_SIZE/2){sin(-2*PI*it/FFT_SIZE)}
    private val reverse=IntArray(FFT_SIZE){Integer.reverse(it) ushr (32-10)}
    private val edges=DoubleArray(SPECTRUM_BANDS+1) { 45.0*(11000.0/45.0).pow(it.toDouble()/SPECTRUM_BANDS) }
    fun analyze(durationMs:Long,checkActive:()->Unit={}):WaveSamples {
        val frames=(durationMs/SPECTRUM_HOP_MS+2).toInt()
        val raw=FloatArray(frames*SPECTRUM_BANDS)
        for(f in 0 until frames) {
            checkActive()
            val offset=f*SPECTRUM_RATE*SPECTRUM_HOP_MS/1000-FFT_SIZE/2
            for(i in 0 until FFT_SIZE) {
                real[reverse[i]]=signal.getOrElse(offset+i){0f}*window[i]
                imag[reverse[i]]=0.0
            }
            var len=2
            while(len<=FFT_SIZE) {
                val half=len/2;val factor=FFT_SIZE/len
                var start=0
                while(start<FFT_SIZE) {
                    for(j in 0 until half) {
                        val w=j*factor;val a=start+j;val b=a+half
                        val r=real[b]*cosines[w]-imag[b]*sines[w]
                        val v=real[b]*sines[w]+imag[b]*cosines[w]
                        real[b]=real[a]-r;imag[b]=imag[a]-v
                        real[a]+=r;imag[a]+=v
                    }
                    start+=len
                }
                len*=2
            }
            for(b in 0 until SPECTRUM_BANDS) {
                val lo=floor(edges[b]*FFT_SIZE/SPECTRUM_RATE).toInt().coerceIn(1,FFT_SIZE/2-1)
                val hi=ceil(edges[b+1]*FFT_SIZE/SPECTRUM_RATE).toInt().coerceIn(lo,FFT_SIZE/2-1)
                var energy=0.0
                for(k in lo..hi) energy+=real[k]*real[k]+imag[k]*imag[k]
                raw[f*SPECTRUM_BANDS+b]=(sqrt(energy/(hi-lo+1))*4/FFT_SIZE).toFloat()
            }
        }
        // Normalize each band against real energy, with a floor so silence stays silent.
        val scratch=FloatArray(frames)
        for(b in 0 until SPECTRUM_BANDS) {
            checkActive()
            for(f in 0 until frames) scratch[f]=raw[f*SPECTRUM_BANDS+b]
            scratch.sort()
            val ref=scratch[(frames*0.95f).toInt().coerceAtMost(frames-1)].coerceAtLeast(0.012f)
            var previous=0f
            for(f in 0 until frames) {
                val pos=f*SPECTRUM_BANDS+b
                val value=sqrt((raw[pos]/ref).coerceIn(0f,1f))
                // Fast attack and gentle release; interpolation is applied at playback time.
                previous=if(value>previous) value*0.82f+previous*0.18f else value*0.58f+previous*0.42f
                raw[pos]=previous
            }
        }
        return WaveSamples(raw)
    }
}
