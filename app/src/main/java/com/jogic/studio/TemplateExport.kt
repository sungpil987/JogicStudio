package com.jogic.studio

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.*
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.BitmapOverlay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@OptIn(UnstableApi::class)
internal suspend fun exportTemplate(context:Context,draft:TemplateDraft,progress:(String)->Unit):File {
    draft.validate()
    val root=java.nio.file.Files.createTempDirectory(context.cacheDir.toPath(),"jogic-template-").toFile()
    val output=File(root,"short.mp4")
    var complete=false
    var videoOverlay:Bitmap?=null
    try {
        if(draft.waveform && draft.cards.any { it.audio.isNotBlank() }) progress("오디오 파형과 템플릿 준비 중…")
        val composition=withContext(Dispatchers.IO) {
            if(draft.style.isVideo) {
                val card=draft.cards.single()
                val info=videoInfo(context,Uri.parse(card.video))
                require(kotlin.math.abs(info.durationMs-card.durationMs)<=200) { "원본 영상이 변경되었어. 다시 선택해줘." }
                val overlay=renderTemplate(context,draft,0,videoOverlay=true)
                videoOverlay=overlay
                val item=EditedMediaItem.Builder(MediaItem.fromUri(card.video))
                    .setEffects(Effects(emptyList(),listOf(CenterVideoTransformation(card.videoSize,VideoGeometry.window(draft)),
                        OverlayEffect(listOf(BitmapOverlay.createStaticBitmapOverlay(overlay))))))
                    .build()
                return@withContext Composition.Builder(listOf(EditedMediaItemSequence.Builder(listOf(item)).build())).build()
            }
            val visual=mutableListOf<EditedMediaItem>()
            val audio=mutableListOf<EditedMediaItem>()
            val hasMusic=draft.cards.any { it.audio.isNotBlank() }
            draft.cards.forEachIndexed { i,card ->
                ensureActive()
                if(card.audio.isNotBlank()) {
                    require(card.startMs+card.durationMs<=audioDuration(context,Uri.parse(card.audio))) {
                        "${i+1}번 음원 구간을 다시 확인해줘."
                    }
                }
                val img=File(root,"card-$i.png")
                val bitmap=renderTemplate(context,draft,i)
                try { img.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) } }
                finally { bitmap.recycle() }
                val media=MediaItem.Builder().setUri(Uri.fromFile(img)).setMimeType(MimeTypes.IMAGE_PNG)
                    .setImageDurationMs(card.durationMs).build()
                visual.add(EditedMediaItem.Builder(media).setFrameRate(30).build())
                if(hasMusic) {
                    val source=if(card.audio.isBlank()) {
                        val silence=File(root,"silence-$i.wav")
                        writeSilence(silence,card.durationMs)
                        MediaItem.fromUri(Uri.fromFile(silence))
                    } else {
                        val range=MediaItem.ClippingConfiguration.Builder().setStartPositionMs(card.startMs)
                            .setEndPositionMs(card.startMs+card.durationMs).build()
                        MediaItem.Builder().setUri(card.audio).setClippingConfiguration(range).build()
                    }
                    val builder=EditedMediaItem.Builder(source).setRemoveVideo(true)
                    if(card.audio.isNotBlank()) {
                        val fadeIn=if(draft.fade) card.fadeInMs else 0L
                        val fadeOut=if(draft.fade) card.fadeOutMs else 0L
                        builder.setEffects(Effects(listOf(GainAudioProcessor(draft.volume,card.durationMs,fadeIn,fadeOut)),emptyList()))
                    }
                    audio.add(builder.build())
                }
            }
            val seq=mutableListOf(EditedMediaItemSequence.Builder(visual).build())
            if(audio.isNotEmpty()) seq.add(EditedMediaItemSequence.Builder(audio).build())
            val builder=Composition.Builder(seq)
            if(draft.style==TemplateStyle.VINYL || (draft.waveform && hasMusic)) {
                val waves=if(draft.waveform && hasMusic) draft.cards.map { WaveAnalyzer.read(context,it) } else emptyList()
                val discs=if(draft.style==TemplateStyle.VINYL) draft.cards.map { card -> ensureActive();loadVinylDisc(context,card,draft.vinylArt) } else emptyList()
                builder.setEffects(Effects(emptyList(),listOf(OverlayEffect(listOf(AudioWaveOverlay(draft,waves,discs))))))
            }
            builder.build()
        }
        progress("1080 × 1920 영상 인코딩 중…")
        withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine<Unit> { continuation ->
                val transformer=Transformer.Builder(context).setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(object:Transformer.Listener {
                        override fun onCompleted(composition:Composition,exportResult:ExportResult) {
                            if(continuation.isActive) continuation.resume(Unit)
                        }
                        override fun onError(composition:Composition,exportResult:ExportResult,exportException:ExportException) {
                            if(continuation.isActive) continuation.resumeWithException(IllegalStateException("영상 생성 실패: ${exportException.errorCodeName}",exportException))
                        }
                    }).build()
                continuation.invokeOnCancellation {
                    android.os.Handler(transformer.applicationLooper).postAtFrontOfQueue { transformer.cancel() }
                }
                try { transformer.start(composition,output.absolutePath) }
                catch(e:Exception) { if(continuation.isActive) continuation.resumeWithException(e) }
            }
        }
        withContext(Dispatchers.IO) {
            val m=android.media.MediaMetadataRetriever()
            try {
                m.setDataSource(output.absolutePath)
                fun get(key:Int)=m.extractMetadata(key)
                require(output.length()>0 && get(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)=="1080" &&
                    get(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)=="1920") { "영상 해상도가 올바르지 않아." }
                val length=get(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
                require(kotlin.math.abs(length-draft.totalMs)<=200) { "영상 길이가 맞지 않아." }
                if(draft.cards.any { it.audio.isNotBlank() || (draft.style.isVideo && it.videoHasAudio) }) require(get(android.media.MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)=="yes") { "음원이 누락되었어." }
            } finally { m.release() }
        }
        complete=true
        return output
    } finally {
        videoOverlay?.recycle()
        if(!complete) root.deleteRecursively()
        else root.listFiles()?.filter { it!=output }?.forEach { it.delete() }
    }
}
private fun writeSilence(file:File,durationMs:Long) {
    val rate=44100
    val bytes=(durationMs*rate/1000*4).toInt()
    val header=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray());putInt(36+bytes);put("WAVEfmt ".toByteArray());putInt(16)
        putShort(1);putShort(2);putInt(rate);putInt(rate*4);putShort(4);putShort(16)
        put("data".toByteArray());putInt(bytes)
    }.array()
    file.outputStream().use { out ->
        out.write(header)
        val zero=ByteArray(8192)
        var remaining=bytes
        while(remaining>0) { val n=minOf(remaining,zero.size);out.write(zero,0,n);remaining-=n }
    }
}

internal fun audioDuration(context: Context, uri: Uri): Long {
    val retriever = android.media.MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, uri)
        require(retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes") { "음원이 없는 파일이야." }
        return retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            ?.takeIf { it > 0 } ?: error("음원 길이를 읽을 수 없어.")
    } finally { retriever.release() }
}
