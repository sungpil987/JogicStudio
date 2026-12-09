package com.jogic.studio

import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Composable
internal fun VideoExportDialog(
    project: Project,
    update: (VideoSettings) -> Unit,
    close: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = project.video
    var renderJob by remember { mutableStateOf<Job?>(null) }
    var output by remember { mutableStateOf<File?>(null) }
    var copying by remember { mutableStateOf(false) }
    var trimming by remember { mutableStateOf<Footage?>(null) }
    var editingClipIndex by remember { mutableIntStateOf(-1) }
    var selectedClipIndex by remember { mutableIntStateOf(0) }
    var checkingVideo by remember { mutableStateOf(false) }
    var checkingAudio by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var stopJob by remember { mutableStateOf<Job?>(null) }
    var duration by remember(settings.audioUri) { mutableStateOf<Long?>(null) }
    var sourcePosition by remember { mutableLongStateOf(0L) }
    var sourceReady by remember { mutableStateOf(false) }
    var sourcePlayer by remember { mutableStateOf<VideoView?>(null) }
    var sourcePlaying by remember { mutableStateOf(false) }
    var continueTimelinePlayback by remember { mutableStateOf(false) }
    val busy = renderJob != null || copying || checkingAudio || checkingVideo

    fun stopPreview() {
        stopJob?.cancel()
        stopJob = null
        player?.release()
        player = null
    }

    fun removeOutput() {
        output?.parentFile?.deleteRecursively()
        output = null
    }

    fun change(settings: VideoSettings) {
        sourcePlayer?.pause()
        sourcePlaying = false
        stopPreview()
        removeOutput()
        message = ""
        update(settings)
    }

    DisposableEffect(Unit) {
        onDispose {
            stopPreview()
            removeOutput()
        }
    }

    LaunchedEffect(sourcePlaying, settings.clips, settings.footage, selectedClipIndex) {
        while (sourcePlaying) {
            val current = sourcePlayer?.currentPosition?.toLong() ?: break
            sourcePosition = current
            val selectedClip = settings.timelineClips.getOrNull(selectedClipIndex)
            if (selectedClip != null && current >= selectedClip.endMs) {
                sourcePlayer?.pause()
                sourcePlaying = false
                val next = settings.timelineClips.getOrNull(selectedClipIndex + 1)
                if (next != null) {
                    continueTimelinePlayback = true
                    selectedClipIndex++
                    sourcePosition = next.startMs
                } else {
                    continueTimelinePlayback = false
                    sourcePosition = selectedClip.endMs
                }
                break
            }
            delay(60)
        }
    }

    LaunchedEffect(settings.audioUri) {
        if (settings.audioUri.isNotBlank()) {
            duration = withContext(Dispatchers.IO) {
                runCatching { audioDuration(context, Uri.parse(settings.audioUri)) }.getOrNull()
            }
        }
    }

    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            checkingAudio = true
            scope.launch {
                try {
                    val info = withContext(Dispatchers.IO) {
                        val length = audioDuration(context, uri)
                        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME),
                            null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "선택한 음원"
                        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        name to length
                    }
                    val newLength = if (info.second < 20_000) (info.second / 1000.0).toString() else "20"
                    val firstMusicTrack = settings.audioUri.isBlank()
                    change(settings.copy(
                        audioUri = uri.toString(), audioName = info.first, start = "0", length = newLength,
                        musicVolume = if (firstMusicTrack) settings.musicVolume.coerceAtMost(.85f) else settings.musicVolume,
                        originalVolume = if (firstMusicTrack) settings.originalVolume.coerceAtMost(.25f) else settings.originalVolume
                    ))
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    message = "이 음원을 열 수 없어. 다른 오디오 파일을 골라줘."
                } finally {
                    checkingAudio = false
                }
            }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            checkingVideo = true
            scope.launch {
                try {
                    val incoming = withContext(Dispatchers.IO) {
                        val info = footageInfo(context, uri)
                        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME),
                            null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "선택한 영상"
                        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        val incoming = Footage(uri.toString(), name, 0, info.durationMs.coerceAtMost(15_000),
                            settings.timelineClips.lastOrNull()?.placement ?: Placement.BEFORE)
                        incoming
                    }
                    editingClipIndex = settings.timelineClips.size
                    trimming = incoming
                    stopPreview()
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    message = "이 영상을 열 수 없어. 다른 영상 파일을 골라줘."
                } finally {
                    checkingVideo = false
                }
            }
        }
    }

    val savePicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) { uri ->
        val file = output
        if (uri != null && file != null) {
            copying = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val stream = context.contentResolver.openOutputStream(uri, "wt")
                            ?: error("선택한 위치에 파일을 열 수 없어.")
                        stream.use { destination -> file.inputStream().use { it.copyTo(destination) } }
                    }
                    message = "MP4를 저장했어."
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    message = "저장에 실패했어. 다시 누르고 다른 위치를 골라줘."
                } finally {
                    copying = false
                }
            }
        }
    }

    fun previewAudio() {
        if (player != null) {
            stopPreview()
            return
        }
        try {
            val range = clip(settings)
            require(duration == null || range.endMs <= duration!!) { "선택한 구간이 음원 길이를 넘어가." }
            val preview = MediaPlayer()
            player = preview
            preview.setDataSource(context, Uri.parse(settings.audioUri))
            preview.setOnPreparedListener { ready ->
                ready.seekTo(range.startMs, MediaPlayer.SEEK_CLOSEST)
            }
            preview.setOnSeekCompleteListener { ready ->
                ready.start()
                stopJob = scope.launch {
                    delay(range.durationMs)
                    stopPreview()
                }
            }
            preview.setOnCompletionListener { stopPreview() }
            preview.setOnErrorListener { _, _, _ ->
                stopPreview()
                message = "음원을 재생할 수 없어."
                true
            }
            preview.prepareAsync()
        } catch (error: IllegalArgumentException) {
            stopPreview()
            message = error.message ?: "음원을 재생할 수 없어."
        } catch (_: Exception) {
            stopPreview()
            message = "음원을 재생할 수 없어."
        }
    }

    val clips = settings.timelineClips
    val footage = clips.getOrNull(selectedClipIndex)
    val timelineDuration = clips.sumOf { it.durationMs }.coerceAtLeast(1L)
    val timelinePosition = clips.take(selectedClipIndex.coerceIn(0, clips.size)).sumOf { it.durationMs } +
        (footage?.let { (sourcePosition - it.startMs).coerceIn(0L, it.durationMs) } ?: 0L)
    var scrubbing by remember { mutableStateOf(false) }
    var scrubPosition by remember { mutableFloatStateOf(0f) }
    var timelineZoom by remember { mutableFloatStateOf(1f) }

    fun seekTimeline(targetMs: Long) {
        if (clips.isEmpty()) return
        var remaining = targetMs.coerceIn(0L, timelineDuration)
        val index = clips.indexOfFirst { clip ->
            if (remaining <= clip.durationMs) true else { remaining -= clip.durationMs; false }
        }.takeIf { it >= 0 } ?: clips.lastIndex
        val selected = clips[index]
        selectedClipIndex = index
        sourcePosition = (selected.startMs + remaining).coerceIn(selected.startMs, selected.endMs)
        sourcePlayer?.pause()
        sourcePlaying = false
        if (sourceReady) sourcePlayer?.seekTo(sourcePosition.toInt())
    }
    var clipHistory by remember { mutableStateOf<List<List<Footage>>>(emptyList()) }
    var clipFuture by remember { mutableStateOf<List<List<Footage>>>(emptyList()) }

    fun applyClips(next: List<Footage>, selection: Int = selectedClipIndex) {
        clipHistory = (clipHistory + listOf(clips)).takeLast(30)
        clipFuture = emptyList()
        selectedClipIndex = selection.coerceIn(0, (next.size - 1).coerceAtLeast(0))
        change(settings.copy(footage = null, clips = next))
    }

    fun undoClips() {
        val previous = clipHistory.lastOrNull() ?: return
        clipFuture = clipFuture + listOf(clips)
        clipHistory = clipHistory.dropLast(1)
        selectedClipIndex = selectedClipIndex.coerceIn(0, (previous.size - 1).coerceAtLeast(0))
        change(settings.copy(footage = null, clips = previous))
    }

    fun redoClips() {
        val next = clipFuture.lastOrNull() ?: return
        clipHistory = (clipHistory + listOf(clips)).takeLast(30)
        clipFuture = clipFuture.dropLast(1)
        selectedClipIndex = selectedClipIndex.coerceIn(0, (next.size - 1).coerceAtLeast(0))
        change(settings.copy(footage = null, clips = next))
    }

    fun moveClip(from: Int, to: Int) {
        if (from !in clips.indices || to !in clips.indices || from == to) return
        val revised = clips.toMutableList().also { list -> list.add(to, list.removeAt(from)) }
        applyClips(revised, to)
    }

    val edit = trimming
    if (edit != null) {
        FootageEditor(edit, onApply = {
            val revised = clips.toMutableList()
            if (editingClipIndex in revised.indices) revised[editingClipIndex] = it
            applyClips(revised, editingClipIndex)
            editingClipIndex = -1
            trimming = null
        }, onSplit = { left, right ->
            val revised = clips.toMutableList()
            if (editingClipIndex in revised.indices) {
                revised[editingClipIndex] = left
                revised.add(editingClipIndex + 1, right)
            }
            val splitIndex = editingClipIndex
            applyClips(revised, splitIndex)
            editingClipIndex = -1
            trimming = null
        }, close = { trimming = null })
        return
    }

    AlertDialog(
        onDismissRequest = { if (!busy) close() },
        modifier = Modifier.fillMaxSize(),
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !busy,
            dismissOnClickOutside = !busy
        ),
        title = { Text("영상 만들기") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("1080 × 1920 · MP4", color = Muted)
                if (!busy && output == null) {
                    OutlinedButton(onClick = { videoPicker.launch(arrayOf("video/*")) }) {
                        Text("영상 클립 추가")
                    }
                    if (footage != null) {
                        Text("미리보기", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        Box(
                            Modifier.fillMaxWidth().height(290.dp),
                            contentAlignment = androidx.compose.ui.Alignment.Center
                        ) {
                            key(footage.uri, selectedClipIndex) {
                                AndroidView(
                                    factory = { viewContext -> VideoView(viewContext).apply {
                                        sourcePlayer = this
                                        sourceReady = false
                                        setVideoURI(Uri.parse(footage.uri))
                                        setOnPreparedListener { player ->
                                            sourceReady = true
                                            player.setOnSeekCompleteListener {
                                                if (continueTimelinePlayback) {
                                                    continueTimelinePlayback = false
                                                    start()
                                                    sourcePlaying = true
                                                }
                                            }
                                            player.seekTo(sourcePosition.coerceIn(footage.startMs, footage.endMs).toInt())
                                        }
                                        setOnCompletionListener { sourcePosition = footage.endMs; sourcePlaying = false }
                                        setOnErrorListener { _, _, _ -> message = "미리보기에서 영상을 재생할 수 없어."; true }
                                    } },
                                    modifier = Modifier.fillMaxHeight().aspectRatio(9f / 16f),
                                    onRelease = { it.stopPlayback(); sourcePlayer = null; sourceReady = false }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            TextButton(onClick = {
                                sourcePlayer?.let { view ->
                                    if (view.isPlaying) { view.pause(); sourcePlaying = false } else {
                                        if (sourcePosition >= footage.endMs) {
                                            sourcePosition = footage.startMs
                                            view.seekTo(footage.startMs.toInt())
                                        }
                                        view.start()
                                        sourcePlaying = true
                                    }
                                }
                            }, enabled = sourceReady) { Text(if (sourcePlaying) "일시정지" else "재생") }
                            Text("${footage.name} · ${seconds(sourcePosition)}초", color = Muted,
                                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                        Slider(
                            value = sourcePosition.coerceIn(footage.startMs, footage.endMs).toFloat(),
                            onValueChange = {
                                continueTimelinePlayback = false
                                sourcePlayer?.pause(); sourcePlaying = false; sourcePosition = it.toLong()
                            },
                            onValueChangeFinished = { sourcePlayer?.seekTo(sourcePosition.toInt()) },
                            valueRange = footage.startMs.toFloat()..footage.endMs.toFloat(),
                            enabled = sourceReady
                        )
                    }
                    if (clips.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = ::undoClips, enabled = clipHistory.isNotEmpty()) { Text("되돌리기") }
                            TextButton(onClick = ::redoClips, enabled = clipFuture.isNotEmpty()) { Text("다시 실행") }
                        }
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            clips.forEachIndexed { index, item ->
                                FilterChip(selected = index == selectedClipIndex,
                                    onClick = { selectedClipIndex = index; sourcePosition = item.startMs },
                                    label = { Text("${index + 1}. ${item.name.take(12)}") })
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(enabled = selectedClipIndex > 0, onClick = {
                                val revised = clips.toMutableList().also { list ->
                                    val item = list.removeAt(selectedClipIndex); list.add(selectedClipIndex - 1, item)
                                }
                                applyClips(revised, selectedClipIndex - 1)
                            }) { Text("← 앞") }
                            TextButton(enabled = selectedClipIndex < clips.lastIndex, onClick = {
                                val revised = clips.toMutableList().also { list ->
                                    val item = list.removeAt(selectedClipIndex); list.add(selectedClipIndex + 1, item)
                                }
                                applyClips(revised, selectedClipIndex + 1)
                            }) { Text("뒤 →") }
                            TextButton(onClick = {
                                val revised = clips.filterIndexed { i, _ -> i != selectedClipIndex }
                                applyClips(revised, (selectedClipIndex - 1).coerceAtLeast(0))
                            }) { Text("클립 삭제") }
                        }
                    }
                    if (footage != null) {
                        Text(footage.name)
                        Text("${seconds(footage.startMs)}초 ~ ${seconds(footage.endMs)}초 · ${seconds(footage.durationMs)}초",
                            color = Muted)
                        Text("편집 타임라인", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        Text("재생 위치  ${seconds(if (scrubbing) scrubPosition.toLong() else timelinePosition)}초  /  ${seconds(timelineDuration)}초",
                            color = Muted, style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = if (scrubbing) scrubPosition.coerceIn(0f, timelineDuration.toFloat())
                                else timelinePosition.coerceIn(0L, timelineDuration).toFloat(),
                            onValueChange = { scrubPosition = it; scrubbing = true },
                            onValueChangeFinished = {
                                seekTimeline(scrubPosition.roundToLong())
                                scrubbing = false
                            },
                            valueRange = 0f..timelineDuration.toFloat(),
                            enabled = clips.isNotEmpty() && sourceReady
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("00:00", color = Muted, style = MaterialTheme.typography.labelSmall)
                            Text("${seconds(timelineDuration)}초", color = Muted, style = MaterialTheme.typography.labelSmall)
                        }
                        Text("영상", color = Muted, style = MaterialTheme.typography.labelSmall)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Text("순서는 클립을 길게 눌러 끌어 바꿔", color = Muted,
                                style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                            TextButton(onClick = { timelineZoom = (timelineZoom - .25f).coerceAtLeast(.75f) },
                                enabled = timelineZoom > .75f) { Text("−") }
                            Text("${(timelineZoom * 100).roundToInt()}%", color = Muted,
                                style = MaterialTheme.typography.labelSmall)
                            TextButton(onClick = { timelineZoom = (timelineZoom + .25f).coerceAtMost(2f) },
                                enabled = timelineZoom < 2f) { Text("+") }
                        }
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            clips.forEachIndexed { index, item ->
                                val currentIndex by rememberUpdatedState(index)
                                val currentMoveClip by rememberUpdatedState<(Int, Int) -> Unit> { from, to ->
                                    moveClip(from, to)
                                }
                                var dragDistance by remember(item.uri, item.startMs, item.endMs) {
                                    mutableFloatStateOf(0f)
                                }
                                Surface(
                                    color = if (index == selectedClipIndex) Series.ARCHIVE.accent.copy(alpha = .35f)
                                        else Series.ARCHIVE.accent.copy(alpha = .16f),
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.clickable {
                                        continueTimelinePlayback = false
                                        selectedClipIndex = index
                                        sourcePosition = item.startMs
                                        sourcePlayer?.pause()
                                        sourcePlaying = false
                                    }.pointerInput(item.uri, item.startMs, item.endMs, timelineZoom) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { dragDistance = 0f },
                                            onDragCancel = { dragDistance = 0f },
                                            onDragEnd = {
                                                val step = (124.dp * timelineZoom).toPx()
                                                val shift = (dragDistance / step).roundToInt()
                                                val target = (currentIndex + shift).coerceIn(clips.indices)
                                                if (shift != 0) currentMoveClip(currentIndex, target)
                                                dragDistance = 0f
                                            },
                                            onDrag = { change, amount ->
                                                change.consume()
                                                dragDistance += amount.x
                                            }
                                        )
                                    }.graphicsLayer { translationX = dragDistance }
                                ) {
                                    Column(Modifier.width(116.dp * timelineZoom).padding(5.dp)) {
                                        ClipThumbnailStrip(item, Modifier.fillMaxWidth().height(58.dp))
                                        Text("${index + 1} · ${seconds(item.durationMs)}s",
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 6.dp),
                                            color = Series.ARCHIVE.accent,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1)
                                    }
                                }
                                if (item.placement != Placement.ONLY && index == clips.lastIndex) {
                                    Surface(color = Lime.copy(alpha = .18f), shape = MaterialTheme.shapes.small) {
                                        Text("${project.series.name} 카드", modifier = Modifier.padding(10.dp), color = Lime)
                                    }
                                }
                            }
                        }
                        if (settings.audioUri.isNotBlank()) {
                            Text("음원 · ${settings.audioName}", color = Muted, style = MaterialTheme.typography.labelSmall)
                            Surface(color = Series.DECODED.accent.copy(alpha = .16f), shape = MaterialTheme.shapes.small) {
                                Text("♫  ${settings.start}s부터 · ${settings.length}s",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    color = Series.DECODED.accent)
                            }
                        }
                        Row {
                            TextButton(onClick = { stopPreview(); trimming = footage }) { Text("영상 자르기") }
                            TextButton(onClick = {
                                val revised = clips.filterIndexed { i, _ -> i != selectedClipIndex }
                                applyClips(revised, (selectedClipIndex - 1).coerceAtLeast(0))
                            }) { Text("클립 삭제") }
                        }
                        Text("영상 위치")
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Placement.entries.forEach { placement ->
                                FilterChip(selected = footage.placement == placement,
                                    onClick = {
                                        applyClips(clips.toMutableList().also {
                                            it[selectedClipIndex] = footage.copy(placement = placement)
                                        })
                                    },
                                    label = { Text(placement.label) })
                            }
                        }
                        EditorSwitch("세로 화면 채우기", footage.crop) {
                            applyClips(clips.toMutableList().also { list ->
                                list[selectedClipIndex] = footage.copy(crop = it)
                            })
                        }
                        if (settings.audioUri.isBlank()) {
                            EditorSwitch("원본 영상 소리 끄기", footage.mute) {
                                applyClips(clips.toMutableList().also { list ->
                                    list[selectedClipIndex] = footage.copy(mute = it)
                                })
                            }
                        } else {
                            Text("영상 원본 소리 ${(settings.originalVolume * 100).roundToInt()}%", color = Muted)
                            Slider(value = settings.originalVolume, onValueChange = {
                                change(settings.copy(originalVolume = it.coerceIn(0f, 1f)))
                            }, valueRange = 0f..1f)
                            Text("원본 영상 소리와 배경음이 함께 출력돼.", color = Muted)
                        }
                        HorizontalDivider()
                    }
                    OutlinedButton(onClick = { audioPicker.launch(arrayOf("audio/*")) }) {
                        Text(if (settings.audioUri.isBlank()) "음원 불러오기" else "음원 변경")
                    }
                    if (settings.audioUri.isNotBlank()) {
                        Text(settings.audioName)
                        duration?.let { Text(String.format(Locale.KOREA, "음원 길이 %.2f초", it / 1000.0), color = Muted) }
                        StudioField("음원 시작(초)", settings.start, { change(settings.copy(start = it)) })
                        Text("배경음 볼륨 ${ (settings.musicVolume * 100).roundToInt() }%", color = Muted)
                        Slider(value = settings.musicVolume, onValueChange = {
                            change(settings.copy(musicVolume = it.coerceIn(0f, 1f)))
                        }, valueRange = 0f..1f)
                        EditorSwitch("음원 페이드 인", settings.audioFadeIn) {
                            change(settings.copy(audioFadeIn = it))
                        }
                        if (settings.audioFadeIn) {
                            Text("페이드 인 ${String.format(Locale.KOREA, "%.1f", settings.audioFadeInMs / 1000.0)}초",
                                color = Muted, style = MaterialTheme.typography.labelSmall)
                            Slider(value = settings.audioFadeInMs.toFloat(), onValueChange = {
                                change(settings.copy(audioFadeInMs = it.roundToLong().coerceIn(250L, 5_000L)))
                            }, valueRange = 250f..5_000f, steps = 18)
                        }
                        EditorSwitch("음원 페이드 아웃", settings.audioFadeOut) {
                            change(settings.copy(audioFadeOut = it))
                        }
                        if (settings.audioFadeOut) {
                            Text("페이드 아웃 ${String.format(Locale.KOREA, "%.1f", settings.audioFadeOutMs / 1000.0)}초",
                                color = Muted, style = MaterialTheme.typography.labelSmall)
                            Slider(value = settings.audioFadeOutMs.toFloat(), onValueChange = {
                                change(settings.copy(audioFadeOutMs = it.roundToLong().coerceIn(250L, 5_000L)))
                            }, valueRange = 250f..5_000f, steps = 18)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = ::previewAudio) { Text(if (player == null) "구간 듣기" else "정지") }
                            TextButton(onClick = { change(settings.copy(audioUri = "", audioName = "")) }) { Text("음원 제거") }
                        }
                    }
                    if (clips.isEmpty() || clips.any { it.placement != Placement.ONLY }) {
                        StudioField(if (footage == null) "영상 길이(초)" else "카드 화면 길이(초)",
                            settings.length, { change(settings.copy(length = it)) })
                    }
                    runCatching { clip(settings).durationMs }.getOrNull()?.let {
                        Text("최종 영상 ${seconds(it)}초", color = Lime)
                    }
                    EditorSwitch("화면 전환 페이드", settings.fades) { change(settings.copy(fades = it)) }
                }
                output?.let { file ->
                    key(file) {
                        AndroidView(
                            factory = { viewContext ->
                                VideoView(viewContext).apply {
                                    val controls = MediaController(viewContext)
                                    setMediaController(controls)
                                    setVideoURI(Uri.fromFile(file))
                                    setOnPreparedListener { seekTo(250) }
                                    setOnErrorListener { _, _, _ ->
                                        message = "미리보기 재생에 실패했어. MP4는 저장할 수 있어."
                                        true
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(248.dp),
                            onRelease = { it.stopPlayback() }
                        )
                        TextButton(onClick = {
                            removeOutput()
                            message = ""
                        }, enabled = !busy) { Text("설정 다시 편집") }
                    }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (message.isNotBlank()) Text(message)
            }
        },
        confirmButton = {
            if (!busy) {
                Button(onClick = {
                    val file = output
                    if (file != null) {
                        val base = project.title.trim().replace(Regex("""[<>:"/\\|?*]"""), "_").take(80)
                        savePicker.launch(base.ifBlank { "JOGIC_${project.series.name}" } + ".mp4")
                    } else {
                        stopPreview()
                        message = "영상 만드는 중…"
                        renderJob = scope.launch {
                            try {
                                output = exportVideo(context, project)
                                message = "영상이 완성됐어. MP4 저장을 눌러 저장 위치를 골라줘."
                            } catch (error: CancellationException) {
                                message = "영상 만들기를 취소했어."
                                throw error
                            } catch (error: Exception) {
                                message = error.message ?: "영상을 만들 수 없어."
                            } finally {
                                renderJob = null
                            }
                        }
                    }
                }) { Text(if (output == null) "영상 만들기" else "MP4 저장") }
            }
        },
        dismissButton = {
            if (!copying && !checkingAudio && !checkingVideo) TextButton(onClick = {
                val active = renderJob
                if (active != null) active.cancel() else close()
            }) { Text(if (renderJob != null) "취소" else "닫기") }
        }
    )
}

@Composable
internal fun ClipThumbnailStrip(footage: Footage, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var frames by remember(footage.uri, footage.startMs, footage.endMs) { mutableStateOf(emptyList<Bitmap>()) }
    LaunchedEffect(footage.uri, footage.startMs, footage.endMs) {
        frames = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, Uri.parse(footage.uri))
                val span = (footage.endMs - footage.startMs).coerceAtLeast(1L)
                (0..3).mapNotNull { index ->
                    val atMs = footage.startMs + span * index / 3
                    retriever.getFrameAtTime(atMs * 1_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?.let { frame ->
                            val width = 192
                            val height = (frame.height * width.toFloat() / frame.width).toInt().coerceAtLeast(1)
                            Bitmap.createScaledBitmap(frame, width, height, true).also { if (it !== frame) frame.recycle() }
                        }
                }
            } catch (_: Exception) {
                emptyList()
            } finally {
                runCatching { retriever.release() }
            }
        }
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        if (frames.isEmpty()) {
            repeat(4) {
                Surface(Modifier.weight(1f).fillMaxHeight(), color = MaterialTheme.colorScheme.surfaceVariant) {}
            }
        } else {
            frames.forEach { bitmap ->
                androidx.compose.foundation.Image(
                    bitmap = bitmap.asImageBitmap(), contentDescription = "영상 장면",
                    modifier = Modifier.weight(1f).fillMaxHeight(), contentScale = ContentScale.Crop
                )
            }
        }
    }
}

@Composable
private fun EditorSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Switch(checked = checked, onCheckedChange = onChange)
        Text(label)
    }
}
