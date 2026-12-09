package com.jogic.studio

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToLong

internal data class Clip(val startMs: Long, val durationMs: Long) {
    val endMs get() = startMs + durationMs
}

internal fun clip(settings: VideoSettings): Clip {
    val start = if (settings.audioUri.isBlank()) 0.0 else settings.start.replace(',', '.').toDoubleOrNull()
    require(start != null && start in 0.0..86_400.0) { "음원 시작 시간을 확인해줘." }
    val clips = settings.timelineClips
    val cardLength = if (clips.isNotEmpty() && clips.all { it.placement == Placement.ONLY }) 0L else cardDuration(settings)
    val duration = cardLength + clips.sumOf { it.durationMs }
    require(duration in 500..180_000) { "최종 영상 길이는 0.5~180초로 맞춰줘." }
    return Clip((start * 1000).roundToLong(), duration)
}

private fun cardDuration(settings: VideoSettings): Long {
    if (settings.timelineClips.isNotEmpty() && settings.timelineClips.all { it.placement == Placement.ONLY }) return 0L
    val length = settings.length.replace(',', '.').toDoubleOrNull()
    require(length != null && length in 1.0..180.0) { "카드 화면 길이를 1~180초로 입력해줘." }
    return (length * 1000).roundToLong()
}

internal fun audioDuration(context: Context, uri: Uri): Long {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, uri)
        require(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes")
        return retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            ?.takeIf { it > 0 } ?: error("음원 길이를 읽을 수 없어.")
    } finally {
        retriever.release()
    }
}

@OptIn(UnstableApi::class)
internal suspend fun exportVideo(context: Context, project: Project): File {
    val clip = clip(project.video)
    val footage = project.video.timelineClips
    val cardLength = cardDuration(project.video)
    val scenes = if (cardLength > 0) videoScenes(project, cardLength) else emptyList()
    val audio = project.video.audioUri.takeIf { it.isNotBlank() }?.let(Uri::parse)
    val root = java.nio.file.Files.createTempDirectory(context.cacheDir.toPath(), "jogic-video-").toFile()
    val output = File(root, "short.mp4")
    var completed = false
    try {
        val sourceInfo = withContext(Dispatchers.IO) {
            footage.map { clip ->
                runCatching { footageInfo(context, Uri.parse(clip.uri)) }.getOrElse { cause ->
                    throw IllegalArgumentException("${clip.name}을 읽을 수 없어. 파일을 다시 골라줘.", cause)
                }.also { info ->
                    require(clip.startMs >= 0 && clip.endMs <= info.durationMs && clip.durationMs >= 500L) {
                        "${clip.name}의 시작과 끝 구간을 다시 확인해줘."
                    }
                }
            }
        }
        val keepOriginalAudio = footage.indices.any {
            !footage[it].mute && sourceInfo[it].hasAudio && project.video.originalVolume > 0f
        }
        val cards = withContext(Dispatchers.IO) {
            if (audio != null) {
                val duration = runCatching { audioDuration(context, audio) }.getOrElse {
                    throw IllegalArgumentException("음원을 읽을 수 없어. 파일을 다시 골라줘.", it)
                }
                require(clip.endMs <= duration) { "선택한 구간이 음원 길이를 넘어가." }
            }
            scenes.mapIndexed { index, scene ->
                ensureActive()
                val picture = File(root, "$index.png")
                val bitmap = renderScene(context, project, scene)
                try {
                    picture.outputStream().use {
                        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) { "화면을 저장할 수 없어." }
                    }
                } finally {
                    bitmap.recycle()
                }
                val item = MediaItem.Builder().setUri(Uri.fromFile(picture))
                    .setMimeType(MimeTypes.IMAGE_PNG).setImageDurationMs(scene.durationMs).build()
                EditedMediaItem.Builder(item).setFrameRate(30).build()
            }
        }
        val visualItems = cards.toMutableList()
        val visualDurations = scenes.map { it.durationMs }.toMutableList()
        var beforeCards = 0
        footage.forEachIndexed { index, sourceClip ->
            val trim = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(sourceClip.startMs).setEndPositionMs(sourceClip.endMs).build()
            val source = MediaItem.Builder().setUri(sourceClip.uri).setClippingConfiguration(trim).build()
            val layout = if (sourceClip.crop) Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
                else Presentation.LAYOUT_SCALE_TO_FIT
            val effect = Presentation.createForWidthAndHeight(VIDEO_WIDTH, VIDEO_HEIGHT, layout)
            val video = EditedMediaItem.Builder(source)
                .setRemoveAudio(sourceClip.mute || !sourceInfo[index].hasAudio || project.video.originalVolume <= 0f)
                .setEffects(Effects(
                    gainProcessors(project.video.originalVolume, sourceClip.durationMs), listOf(effect)
                )).build()
            val position = if (sourceClip.placement == Placement.BEFORE) beforeCards++ else visualItems.size
            visualItems.add(position, video)
            visualDurations.add(position, sourceClip.durationMs)
        }
        val sequences = mutableListOf(EditedMediaItemSequence.Builder(visualItems).build())
        if (audio != null) {
            val clipping = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(clip.startMs).setEndPositionMs(clip.endMs).build()
            val item = MediaItem.Builder().setUri(audio).setClippingConfiguration(clipping).build()
            sequences.add(EditedMediaItemSequence.Builder(
                EditedMediaItem.Builder(item).setRemoveVideo(true).setEffects(Effects(
                    gainProcessors(project.video.musicVolume, clip.durationMs,
                        project.video.audioFadeIn, project.video.audioFadeOut,
                        project.video.audioFadeInMs, project.video.audioFadeOutMs), emptyList()
                )).build()
            ).build())
        }
        val composition = Composition.Builder(sequences).apply {
            if (keepOriginalAudio && cards.isNotEmpty()) experimentalSetForceAudioTrack(true)
            if (project.video.fades) setEffects(Effects(emptyList(), listOf(sceneFade(visualDurations))))
        }.build()
        withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine { continuation ->
                val transformer = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (continuation.isActive) continuation.resume(Unit)
                        }

                        override fun onError(
                            composition: Composition, exportResult: ExportResult, exportException: ExportException
                        ) {
                            if (continuation.isActive) continuation.resumeWithException(
                                IllegalStateException("영상 변환에 실패했어. (${exportException.errorCodeName})", exportException)
                            )
                        }
                    }).build()
                continuation.invokeOnCancellation {
                    val looper = transformer.applicationLooper
                    if (android.os.Looper.myLooper() == looper) transformer.cancel()
                    else android.os.Handler(looper).postAtFrontOfQueue { transformer.cancel() }
                }
                transformer.start(composition, output.absolutePath)
            }
        }
        withContext(Dispatchers.IO) { verifyVideo(output, clip.durationMs, audio != null || keepOriginalAudio) }
        completed = true
        return output
    } finally {
        if (!completed) root.deleteRecursively()
        else root.listFiles()?.filter { it != output }?.forEach { it.delete() }
    }
}

@OptIn(UnstableApi::class)
private fun gainProcessors(
    volume: Float,
    durationMs: Long,
    fadeIn: Boolean = false,
    fadeOut: Boolean = false,
    fadeInMs: Long = 0,
    fadeOutMs: Long = 0
): List<AudioProcessor> {
    val gain = volume.coerceIn(0f, 1f)
    if (gain == 1f && !fadeIn && !fadeOut) return emptyList()
    val fadeLimitMs = if (fadeIn && fadeOut) durationMs / 2 else durationMs
    return listOf(GainAudioProcessor(
        volume = gain,
        durationMs = durationMs,
        fadeInMs = if (fadeIn) fadeInMs.coerceAtMost(fadeLimitMs) else 0L,
        fadeOutMs = if (fadeOut) fadeOutMs.coerceAtMost(fadeLimitMs) else 0L
    ))
}

@OptIn(UnstableApi::class)
private fun sceneFade(durationsMs: List<Long>): RgbMatrix {
    val boundaries = durationsMs.runningFold(0L) { time, duration -> time + duration * 1000 }
    return RgbMatrix { timestamp, _ ->
        val distance = boundaries.minOf { kotlin.math.abs(timestamp - it) }
        val brightness = (distance / 170_000f).coerceIn(0f, 1f)
        floatArrayOf(
            brightness, 0f, 0f, 0f, 0f, brightness, 0f, 0f,
            0f, 0f, brightness, 0f, 0f, 0f, 0f, 1f
        )
    }
}

private fun verifyVideo(file: File, durationMs: Long, expectAudio: Boolean) {
    require(file.length() > 0) { "생성된 영상 파일이 비어 있어." }
    val metadata = MediaMetadataRetriever()
    try {
        metadata.setDataSource(file.absolutePath)
        val width = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
        val height = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
        val rotation = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        val portrait = if (rotation % 180 == 0) width to height else height to width
        require(portrait == (VIDEO_WIDTH to VIDEO_HEIGHT)) { "1080 × 1920 크기로 영상을 만들 수 없어." }
        val duration = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        require(duration != null && kotlin.math.abs(duration - durationMs) <= 200L) {
            "생성된 영상 길이가 설정한 길이와 달라."
        }
        if (expectAudio) {
            require(metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes") {
                "생성된 영상에 음원이 들어가지 않았어."
            }
        }
    } finally {
        metadata.release()
    }
}
