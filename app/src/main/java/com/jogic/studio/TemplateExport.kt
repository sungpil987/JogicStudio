package com.jogic.studio

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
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

internal data class ExportProgress(val message:String,val percent:Int?=null)
internal data class ExportedTemplate(val file:File,val resolution:ExportResolution)

@OptIn(UnstableApi::class)
internal suspend fun exportTemplate(context:Context,draft:TemplateDraft,progress:(ExportProgress)->Unit):ExportedTemplate {
    draft.validate()
    val root=java.nio.file.Files.createTempDirectory(context.cacheDir.toPath(),"jogic-template-").toFile()
    val output=File(root,"short.mp4")
    var complete=false
    var videoOverlay:Bitmap?=null
    var picksOverlay:PicksMotionOverlay?=null
    var singleVideoOverlay:SingleVideoMotionOverlay?=null
    try {
        progress(ExportProgress(if(draft.waveform && draft.cards.any { it.audio.isNotBlank() }) "오디오 파형과 템플릿 준비 중…" else "영상 및 템플릿 준비 중…",0))
        val composition=withContext(Dispatchers.IO) {
            if(draft.style.isVideo) {
                val card=draft.cards.single()
                val info=videoInfo(context,Uri.parse(card.video))
                require(kotlin.math.abs(info.durationMs-card.videoSourceMs)<=200) { "원본 영상이 변경되었어. 다시 선택해줘." }
                val overlay=renderTemplate(context,draft,0,videoOverlay=true,picksBodyOnly=draft.style.usesDesignMotion)
                videoOverlay=overlay
                val effect=if(draft.style.usesDesignMotion) {
                    val samples=if(draft.waveform && card.videoHasAudio) WaveAnalyzer.read(context,draft.waveCard(0)) else null
                    SingleVideoMotionOverlay(context,draft,overlay,samples).also { singleVideoOverlay=it }
                } else BitmapOverlay.createStaticBitmapOverlay(overlay)
                val mediaBuilder=MediaItem.Builder().setUri(card.video)
                if(card.videoTrimStartMs!=0L || card.durationMs!=card.videoSourceMs) {
                    mediaBuilder.setClippingConfiguration(MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(card.videoTrimStartMs)
                        .setEndPositionMs((card.videoTrimStartMs+card.durationMs).coerceAtMost(info.durationMs)).build())
                }
                val media=mediaBuilder.build()
                val item=EditedMediaItem.Builder(media)
                    .setEffects(Effects(emptyList(),listOf(CenterVideoTransformation(card.videoSize,VideoGeometry.window(draft)),
                        OverlayEffect(listOf(effect)))))
                    .build()
                return@withContext Composition.Builder(listOf(EditedMediaItemSequence.Builder(listOf(item)).build())).build()
            }
            val visual=mutableListOf<EditedMediaItem>()
            val picksFiles=mutableListOf<File>()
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
                val bitmap=renderTemplate(context,draft,i,picksBodyOnly=draft.style.usesPageMotion)
                if(draft.style.usesPageMotion) picksFiles.add(img)
                try { img.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) } }
                finally { bitmap.recycle() }
                val media=MediaItem.Builder().setUri(Uri.fromFile(img)).setMimeType(MimeTypes.IMAGE_PNG)
                    .setImageDurationMs(card.durationMs).build()
                if(!draft.style.usesPageMotion) visual.add(EditedMediaItem.Builder(media).setFrameRate(30).build())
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
            if(draft.style.usesPageMotion) {
                val media=MediaItem.Builder().setUri(Uri.fromFile(picksFiles.first())).setMimeType(MimeTypes.IMAGE_PNG)
                    .setImageDurationMs(draft.totalMs).build()
                visual.add(EditedMediaItem.Builder(media).setFrameRate(30).build())
            }
            val seq=mutableListOf(EditedMediaItemSequence.Builder(visual).build())
            if(audio.isNotEmpty()) seq.add(EditedMediaItemSequence.Builder(audio).build())
            val builder=Composition.Builder(seq)
            if(draft.style.usesPageMotion) {
                val waves=if(draft.waveform && hasMusic) draft.cards.map { WaveAnalyzer.read(context,it) } else emptyList()
                val overlay=PicksMotionOverlay(context,draft,picksFiles,waves)
                picksOverlay=overlay
                builder.setEffects(Effects(emptyList(),listOf(OverlayEffect(listOf(overlay)))))
            } else if(draft.style==TemplateStyle.VINYL || (draft.waveform && hasMusic)) {
                val waves=if(draft.waveform && hasMusic) draft.cards.map { WaveAnalyzer.read(context,it) } else emptyList()
                val discs=if(draft.style==TemplateStyle.VINYL) draft.cards.map { card -> ensureActive();loadVinylDisc(context,card,draft.vinylArt) } else emptyList()
                builder.setEffects(Effects(emptyList(),listOf(OverlayEffect(listOf(AudioWaveOverlay(draft,waves,discs))))))
            }
            builder.build()
        }
        progress(ExportProgress("영상 인코딩 준비 중…",0))
        withContext(Dispatchers.Main.immediate) {
            val handler=Handler(Looper.getMainLooper())
            var encoderFinished=false
            var transformer:Transformer?=null
            var poll:Runnable?=null
            try {
                suspendCancellableCoroutine<Unit> { continuation ->
                    val encoder=Transformer.Builder(context).setVideoMimeType(MimeTypes.VIDEO_H264)
                        .setAudioMimeType(MimeTypes.AUDIO_AAC)
                        .addListener(object:Transformer.Listener {
                            override fun onCompleted(composition:Composition,exportResult:ExportResult) {
                                encoderFinished=true
                                if(continuation.isActive) continuation.resume(Unit)
                            }
                            override fun onError(composition:Composition,exportResult:ExportResult,exportException:ExportException) {
                                encoderFinished=true
                                if(continuation.isActive) continuation.resumeWithException(IllegalStateException("영상 생성 실패: ${exportException.errorCodeName}",exportException))
                            }
                        }).build()
                    transformer=encoder
                    val holder=ProgressHolder()
                    var last=0
                    poll=object:Runnable {
                        override fun run() {
                            if(!continuation.isActive || encoderFinished) return
                            try {
                                val state=encoder.getProgress(holder)
                                if(state==Transformer.PROGRESS_STATE_AVAILABLE) {
                                    last=maxOf(last,holder.progress.coerceIn(0,99))
                                    progress(ExportProgress("영상 인코딩 중…",last))
                                } else if(last==0) {
                                    progress(ExportProgress("영상 인코딩 중…"))
                                }
                                handler.postDelayed(this,200)
                            } catch(e:Exception) {
                                if(continuation.isActive) continuation.resumeWithException(e)
                            }
                        }
                    }
                    try {
                        encoder.start(composition,output.absolutePath)
                        poll?.let { handler.post(it) }
                    } catch(e:Exception) {
                        if(continuation.isActive) continuation.resumeWithException(e)
                    }
                }
            } finally {
                poll?.let { handler.removeCallbacks(it) }
                // Still on the application looper: stop the encoder before deleting its output.
                if(!encoderFinished) transformer?.cancel()
            }
        }
        progress(ExportProgress("영상 해상도와 음원 확인 중…",99))
        val resolution=withContext(Dispatchers.IO) {
            val m=android.media.MediaMetadataRetriever()
            try {
                m.setDataSource(output.absolutePath)
                fun get(key:Int)=m.extractMetadata(key)
                require(output.length()>0 && get(android.media.MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)=="yes") { "내보낸 영상 파일이 비어 있거나 영상 트랙이 없어." }
                val width=get(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                val height=get(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                val rotation=get(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                val display=ExportResolution.fromEncoded(width,height,rotation)
                require(display.isPortrait9x16) {
                    "영상 해상도 오류: 표시 ${display.label} / 인코딩 ${width}×${height}, 회전 ${rotation}°. 9:16 영상이 필요해."
                }
                val length=get(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
                require(kotlin.math.abs(length-draft.totalMs)<=200) { "영상 길이가 맞지 않아. 예상 ${draft.totalMs}ms / 실제 ${length}ms" }
                if(draft.cards.any { it.audio.isNotBlank() || (draft.style.isVideo && it.videoHasAudio) }) require(get(android.media.MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)=="yes") { "음원이 누락되었어." }
                display
            } finally { m.release() }
        }
        progress(ExportProgress("내보내기 완료 · ${resolution.label}",100))
        complete=true
        return ExportedTemplate(output,resolution)
    } finally {
        singleVideoOverlay?.close()
        videoOverlay?.recycle()
        picksOverlay?.close()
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
