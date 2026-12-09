package com.jogic.studio

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToLong

internal data class FootageInfo(val durationMs: Long, val hasAudio: Boolean)

internal fun footageInfo(context: Context, uri: Uri): FootageInfo {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, uri)
        check(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes")
        val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull()?.takeIf { it in 500L..Int.MAX_VALUE.toLong() } ?: error("영상이 너무 짧거나 길어.")
        return FootageInfo(duration, retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes")
    } finally {
        retriever.release()
    }
}

internal fun seconds(ms: Long): String = String.format(Locale.US, "%.3f", ms / 1000.0)
    .trimEnd('0').trimEnd('.')

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FootageEditor(
    source: Footage,
    onApply: (Footage) -> Unit,
    onSplit: (Footage, Footage) -> Unit,
    close: () -> Unit
) {
    val context = LocalContext.current
    var info by remember { mutableStateOf<FootageInfo?>(null) }
    var view by remember { mutableStateOf<VideoView?>(null) }
    var ready by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var pendingPlayback by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var position by rememberSaveable { mutableLongStateOf(source.startMs) }
    var start by rememberSaveable { mutableStateOf(seconds(source.startMs)) }
    var end by rememberSaveable { mutableStateOf(seconds(source.endMs)) }
    var message by remember { mutableStateOf("") }
    val duration = info?.durationMs ?: 0L
    val startMs = parseSeconds(start, duration)
    val endMs = parseSeconds(end, duration)
    val latestEnd by rememberUpdatedState(endMs)
    val latestDuration by rememberUpdatedState(duration)
    val valid = startMs != null && endMs != null && endMs - startMs in 500L..180_000L

    LaunchedEffect(source.uri) {
        info = withContext(Dispatchers.IO) {
            runCatching { footageInfo(context, Uri.parse(source.uri)) }.getOrNull()
        }
        if (info == null) message = "원본 영상을 읽을 수 없어. 파일을 다시 골라줘."
    }

    fun seekTo(target: Long) {
        view?.pause()
        playing = false
        pendingPlayback = false
        position = target
        view?.seekTo(target.toInt())
    }

    LaunchedEffect(playing, endMs) {
        while (playing) {
            val current = view?.currentPosition?.toLong() ?: break
            if (endMs != null && current >= endMs) {
                seekTo(endMs)
                break
            }
            position = current
            delay(35)
        }
    }

    AlertDialog(
        onDismissRequest = close,
        title = { Text("영상 자르기") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(source.name)
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoURI(Uri.parse(source.uri))
                            setOnPreparedListener { player ->
                                player.setOnSeekCompleteListener {
                                    if (pendingPlayback) {
                                        pendingPlayback = false
                                        playing = true
                                        this.start()
                                    }
                                }
                                ready = true
                                seekTo(position.toInt())
                            }
                            setOnCompletionListener {
                                playing = false
                                position = latestEnd ?: latestDuration
                            }
                            setOnErrorListener { _, _, _ ->
                                ready = false
                                playing = false
                                pendingPlayback = false
                                message = "미리보기에서 영상을 재생할 수 없어."
                                true
                            }
                            view = this
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(200.dp),
                    onRelease = { it.stopPlayback() }
                )
                if (duration > 0) {
                    Text("${seconds(position)}초 / ${seconds(duration)}초", color = Muted)
                    Text("구간 핸들을 움직여 시작과 끝을 맞춰", color = Muted,
                        style = MaterialTheme.typography.labelMedium)
                    RangeSlider(
                        value = (startMs ?: 0L).coerceIn(0L, duration).toFloat()..
                            (endMs ?: duration).coerceIn(startMs ?: 0L, duration).toFloat(),
                        onValueChange = { range ->
                            if (range.endInclusive - range.start >= 500f) {
                                if (playing || pendingPlayback) seekTo(position)
                                start = seconds(range.start.roundToLong())
                                end = seconds(range.endInclusive.roundToLong())
                            }
                        },
                        valueRange = 0f..duration.toFloat(),
                        enabled = ready
                    )
                    Slider(
                        value = position.coerceIn(0, duration).toFloat(),
                        onValueChange = {
                            if (!dragging) {
                                view?.pause()
                                playing = false
                                pendingPlayback = false
                                dragging = true
                            }
                            position = it.roundToLong()
                        },
                        onValueChangeFinished = { dragging = false; seekTo(position) },
                        valueRange = 0f..duration.toFloat(), enabled = ready
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { start = seconds(position) }, enabled = ready) { Text("여기서 시작") }
                        OutlinedButton(onClick = { end = seconds(position) }, enabled = ready) { Text("여기서 끝") }
                    }
                    StudioField("시작(초)", start, { if (playing || pendingPlayback) seekTo(position); start = it })
                    StudioField("끝(초)", end, { if (playing || pendingPlayback) seekTo(position); end = it })
                    if (valid && startMs != null && endMs != null) {
                        Text("선택 구간 ${seconds(endMs - startMs)}초", color = Lime)
                        val canSplit = ready && position - startMs >= 500 && endMs - position >= 500
                        OutlinedButton(onClick = {
                            if (startMs != null && endMs != null && canSplit) {
                                val left = source.copy(startMs = startMs, endMs = position)
                                val right = source.copy(startMs = position, endMs = endMs,
                                    name = "${source.name} · 2")
                                onSplit(left, right)
                            }
                        }, enabled = canSplit) { Text("재생 위치에서 분할") }
                        TextButton(onClick = {
                            if (playing || pendingPlayback) seekTo(position)
                            else {
                                position = startMs
                                pendingPlayback = true
                                view?.seekTo(startMs.toInt())
                            }
                        }, enabled = ready) { Text(if (playing || pendingPlayback) "정지" else "자른 구간 재생") }
                    } else Text("원본 범위에서 0.5~180초 구간을 골라줘.", color = Muted)
                }
                if (message.isNotBlank()) Text(message)
            }
        },
        confirmButton = {
            Button(onClick = {
                if (valid && startMs != null && endMs != null) onApply(source.copy(startMs = startMs, endMs = endMs))
            }, enabled = valid) { Text("구간 적용") }
        },
        dismissButton = { TextButton(onClick = close) { Text("닫기") } }
    )
}

private fun parseSeconds(value: String, maxMs: Long): Long? {
    val input = value.replace(',', '.').toDoubleOrNull() ?: return null
    return input.takeIf { it in 0.0..maxMs / 1000.0 }?.let { (it * 1000).roundToLong() }
}
