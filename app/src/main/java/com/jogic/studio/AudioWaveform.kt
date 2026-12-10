package com.jogic.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.nio.ByteOrder

/** PCM analysis of only the selected audio clip. */
internal object WaveAnalyzer {
    private val cache=LruCache<String,WaveSamples>(40)
    private val decodeLock=Mutex()
    suspend fun read(context:Context,card:TemplateCard):WaveSamples {
        if(card.audio.isBlank()) return WaveSamples.EMPTY
        val key="${card.audio}|${card.startMs}|${card.durationMs}"
        synchronized(cache) { cache.get(key) }?.let { return it }
        return decodeLock.withLock {
            synchronized(cache) { cache.get(key) }?.let { return@withLock it }
            val result=decode(context,card)
            synchronized(cache) { cache.put(key,result) }
            result
        }
    }
    private suspend fun decode(context:Context,card:TemplateCard):WaveSamples {
        val extractor=MediaExtractor()
        var decoder:MediaCodec?=null
        try {
            extractor.setDataSource(context,Uri.parse(card.audio),null)
            val track=(0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/")==true
            } ?: error("음원 파형을 읽을 수 없어.")
            val format=extractor.getTrackFormat(track)
            val mime=format.getString(MediaFormat.KEY_MIME) ?: error("음원 형식을 읽을 수 없어.")
            extractor.selectTrack(track)
            val start=card.startMs*1000L
            val end=start+card.durationMs*1000L
            extractor.seekTo(start,MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val codec=MediaCodec.createDecoderByType(mime)
            decoder=codec
            codec.configure(format,null,null,0)
            codec.start()
            val size=(card.durationMs*SPECTRUM_RATE/1000L+2).toInt()
            val signal=FloatArray(size)
            val counts=IntArray(size)
            var rate=format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels=format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var encoding=AudioFormat.ENCODING_PCM_16BIT
            var inputEos=false
            var outputEos=false
            val info=MediaCodec.BufferInfo()
            var lastProgress=android.os.SystemClock.elapsedRealtime()
            while(!outputEos) {
                currentCoroutineContext().ensureActive()
                check(android.os.SystemClock.elapsedRealtime()-lastProgress<15000) { "음원 파형 분석 시간이 초과됐어." }
                if(!inputEos) {
                    val slot=codec.dequeueInputBuffer(5000)
                    if(slot>=0) {
                        val buffer=codec.getInputBuffer(slot) ?: error("음원 입력 버퍼 오류")
                        buffer.clear()
                        val pts=extractor.sampleTime
                        val n=if(pts<0 || pts>=end+250000L) -1 else extractor.readSampleData(buffer,0)
                        if(n<0) {
                            codec.queueInputBuffer(slot,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);inputEos=true
                        } else {
                            codec.queueInputBuffer(slot,0,n,pts,0);extractor.advance()
                        }
                        lastProgress=android.os.SystemClock.elapsedRealtime()
                    }
                }
                when(val out=codec.dequeueOutputBuffer(info,5000)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val f=codec.outputFormat
                        rate=f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels=f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        encoding=if(f.containsKey(MediaFormat.KEY_PCM_ENCODING)) f.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
                    }
                    else -> if(out>=0) {
                        try {
                            val pcm=codec.getOutputBuffer(out)
                            if(pcm!=null && info.size>0 && rate>0 && channels>0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0) {
                                pcm.position(info.offset);pcm.limit(info.offset+info.size);pcm.order(ByteOrder.nativeOrder())
                                val sampleBytes=when(encoding) { AudioFormat.ENCODING_PCM_FLOAT->4; AudioFormat.ENCODING_PCM_16BIT->2; AudioFormat.ENCODING_PCM_8BIT->1;else->error("지원하지 않는 PCM 파형 형식") }
                                var frame=0L
                                while(pcm.remaining()>=sampleBytes*channels) {
                                    val t=info.presentationTimeUs+frame*1000000L/rate
                                    var mono=0f
                                    repeat(channels) {
                                        val value=when(encoding) {
                                            AudioFormat.ENCODING_PCM_FLOAT -> pcm.float
                                            AudioFormat.ENCODING_PCM_8BIT -> ((pcm.get().toInt() and 255)-128)/128f
                                            else -> pcm.short/32768f
                                        }.let { if(it.isFinite()) it.coerceIn(-1f,1f) else 0f }
                                        mono+=value
                                    }
                                    if(t>=start && t<end) {
                                        val pos=((t-start)*SPECTRUM_RATE/1000000L).toInt()
                                        if(pos in signal.indices) { signal[pos]+=mono/channels;counts[pos]++ }
                                    }
                                    frame++
                                }
                            }
                            outputEos=(info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0
                        } finally { codec.releaseOutputBuffer(out,false) }
                        lastProgress=android.os.SystemClock.elapsedRealtime()
                    }
                }
            }
            // Fill resampling gaps when the source rate is below the analysis rate.
            var previous=0f
            for(i in signal.indices) {
                if(counts[i]>0) { signal[i]/=counts[i];previous=signal[i] }
                else signal[i]=previous
            }
            val coroutine=currentCoroutineContext()
            return SpectrumAnalyzer(signal).analyze(card.durationMs) { coroutine.ensureActive() }
        } finally {
            decoder?.let { runCatching { it.stop() };it.release() }
            extractor.release()
        }
    }
}

/** The same 1080x1920-coordinate drawing used in preview and in the exported video. */
internal class WavePainter(draft:TemplateDraft) {
    private val layout=if(draft.style.isCustom) draft.custom.box(CustomLayer.WAVE) else null
    private val tint=draft.resolvedWaveColor
    private val vinyl=draft.style==TemplateStyle.VINYL
    private val fixedVideo=draft.style.isVideo && !draft.style.isCustom
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    fun draw(canvas:Canvas,samples:WaveSamples,localMs:Long,card:TemplateCard,fade:Boolean,volume:Float) {
        if(card.audio.isBlank() || layout?.visible==false) return
        val gain=FadeEnvelope(card.durationMs,if(fade)card.fadeInMs else 0L,if(fade)card.fadeOutMs else 0L,volume).gainAt(localMs)
        val bars=SPECTRUM_BANDS*2
        val x0=layout?.left ?: 65f
        val width=layout?.width ?: if(fixedVideo)950f else 840f
        val center=layout?.let { it.top+it.height/2f } ?: if(fixedVideo)1890f else 1865f
        val maxHeight=if(vinyl) VinylWaveLayout.maxHeight(TextRole.DETAIL !in card.vinylText.hidden && (card.vinylText.overrides[TextRole.DETAIL] ?: card.detail).isNotBlank()) else layout?.height ?: if(fixedVideo)44f else 80f
        val step=width/bars
        val gap=(step*(if(vinyl)0.18f else 0.34f)).coerceAtMost(6f)
        paint.color=tint
        for(i in 0 until bars) {
            // Bass in the center, treble toward both edges. Each bar stays anchored.
            val band=if(i<SPECTRUM_BANDS) SPECTRUM_BANDS-1-i else i-SPECTRUM_BANDS
            val level=samples.at(localMs,band)*gain
            val minimum=if(vinyl)6f else 4f
            val h=minimum+(if(vinyl)(level*1.2f).coerceIn(0f,1f) else level)*(maxHeight-minimum).coerceAtLeast(0f)
            paint.alpha=255
            val x=x0+i*step+gap/2f
            val bottom=if(vinyl)VinylWaveLayout.BASELINE else center+h/2f
            val top=bottom-h
            canvas.drawRoundRect(x,top,x+step-gap,bottom,minOf(4f,step/3f),minOf(4f,step/3f),paint)
        }
    }
}

/** Composition-wide clock keeps consecutive cards aligned with their trimmed audio. */
@OptIn(UnstableApi::class)
internal class AudioWaveOverlay(private val draft:TemplateDraft,private val waves:List<WaveSamples>,private val discs:List<Bitmap> = emptyList()):BitmapOverlay() {
    private val painter=WavePainter(draft)
    private val vinylPainter=VinylDiscPainter(draft.vinylSleeve)
    // Alternate two buffers: older BitmapOverlay versions may cache by bitmap identity.
    private val bitmaps by lazy { Array(2) { Bitmap.createBitmap(1080,1920,Bitmap.Config.ARGB_8888) } }
    private val canvases by lazy { Array(2) { Canvas(bitmaps[it]) } }
    private var slot=0
    private var lastTime=Long.MIN_VALUE
    override fun getBitmap(presentationTimeUs:Long):Bitmap {
        if(presentationTimeUs==lastTime) return bitmaps[slot]
        slot=1-slot
        val bitmap=bitmaps[slot]
        val canvas=canvases[slot]
        lastTime=presentationTimeUs
        canvas.drawColor(Color.TRANSPARENT,PorterDuff.Mode.CLEAR)
        var local=(presentationTimeUs/1000L).coerceAtLeast(0L)
        var index=0
        while(index<draft.cards.lastIndex && local>=draft.cards[index].durationMs) {
            local-=draft.cards[index].durationMs;index++
        }
        canvas.save()
        canvas.scale(canvas.width/1080f,canvas.height/1920f)
        discs.getOrNull(index)?.let { vinylPainter.draw(canvas,it,local) }
        waves.getOrNull(index)?.let { painter.draw(canvas,it,local,draft.cards[index],draft.fade,draft.volume) }
        canvas.restore()
        return bitmap
    }
}
