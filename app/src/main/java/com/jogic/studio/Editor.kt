package com.jogic.studio

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.runtime.snapshotFlow

private val EditorBg = Color(0xFF101010)
private val EditorPanel = Color(0xFF1D1D1D)
private val EditorLine = Color(0xFF343434)
private val EditorCyan = Color(0xFF25D5E8)

@Composable
internal fun Editor(project: Project, update: (Project) -> Unit, modifier: Modifier = Modifier, close: () -> Unit = {}) {
    val context = LocalContext.current
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var showVideo by rememberSaveable { mutableStateOf(false) }
    var editText by rememberSaveable { mutableStateOf(false) }
    var message by rememberSaveable { mutableStateOf("") }
    var importingVideo by remember { mutableStateOf(false) }
    var editingClip by remember { mutableStateOf<Footage?>(null) }
    val scope = rememberCoroutineScope()
    var playing by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var videoView by remember { mutableStateOf<VideoView?>(null) }
    var playhead by remember { mutableLongStateOf(0L) }
    val clips = project.video.timelineClips
    val clip = clips.getOrNull(selected)
    val track = project.tracks[selected.coerceIn(0, project.tracks.lastIndex)]
    val timelineDuration = clips.sumOf { it.durationMs }.coerceAtLeast(1L)
    val timelinePosition = clips.take(selected.coerceIn(0, clips.size)).sumOf { it.durationMs } +
        (clip?.let { (playhead - it.startMs).coerceIn(0L, it.durationMs) } ?: 0L)
    val density = LocalDensity.current
    val timelineScroll = rememberScrollState()
    var timelineViewportPx by remember { mutableIntStateOf(0) }
    val clipWidthsPx = remember(clips, density) {
        clips.map { item -> with(density) { maxOf(item.durationMs / 1000f * 10f, 90f).dp.toPx() } }
    }
    val clipStartsPx = remember(clipWidthsPx) {
        clipWidthsPx.runningFold(0f) { total, width -> total + width }
    }
    var autoScrollingTimeline by remember { mutableStateOf(false) }
    val latestTimelinePosition by rememberUpdatedState(timelinePosition)

    fun replaceTrack(index: Int, replacement: Track) {
        update(project.copy(tracks = project.tracks.mapIndexed { i, old -> if (i == index) replacement else old }))
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                replaceTrack(selected.coerceIn(0, project.tracks.lastIndex), track.copy(cover = uri.toString()))
            } catch (_: SecurityException) { message = "이미지 파일을 다시 골라줘." }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            importingVideo = true
            scope.launch {
                try {
                    val incoming = withContext(Dispatchers.IO) {
                        val info = footageInfo(context, uri)
                        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME),
                            null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "영상 클립"
                        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        // Imported footage is the project itself by default; template cards stay optional.
                        Footage(uri.toString(), name, 0L, info.durationMs.coerceAtMost(180_000L), Placement.ONLY)
                    }
                    val updatedClips = project.video.timelineClips + incoming
                    update(project.copy(video = project.video.copy(footage = null, clips = updatedClips)))
                    selected = updatedClips.lastIndex
                    playhead = incoming.startMs
                    message = "영상이 타임라인에 추가됐어."
                } catch (_: Exception) {
                    message = "영상을 불러오지 못했어. 갤러리에서 다른 파일을 선택해줘."
                } finally {
                    importingVideo = false
                }
            }
        }
    }

    LaunchedEffect(playing, clip?.uri) {
        while (playing) {
            val current = videoView?.currentPosition?.toLong() ?: break
            playhead = current
            if (clip != null && current >= clip.endMs) {
                val next = (selected + 1).takeIf { it < clips.size }
                videoView?.pause()
                if (next != null) {
                    selected = next
                    playhead = clips[next].startMs
                } else {
                    playhead = clip.endMs
                    playing = false
                }
                break
            }
            delay(70)
        }
    }

    // The playhead stays in the middle; dragging the filmstrip moves source time beneath it.
    LaunchedEffect(timelineScroll, clips, clipWidthsPx, timelineViewportPx) {
        snapshotFlow { timelineScroll.value }.distinctUntilChanged().collectLatest { scrollPx ->
            if (clips.isEmpty() || timelineViewportPx == 0) return@collectLatest
            delay(45)
            if (autoScrollingTimeline) return@collectLatest
            var x = scrollPx.toFloat().coerceIn(0f, clipWidthsPx.sum())
            var index = clips.lastIndex
            var localMs = clips.last().durationMs
            for (i in clips.indices) {
                val width = clipWidthsPx[i].coerceAtLeast(1f)
                if (x <= width || i == clips.lastIndex) {
                    index = i
                    localMs = (x / width * clips[i].durationMs).toLong().coerceIn(0L, clips[i].durationMs)
                    break
                }
                x -= width
            }
            val target = clips[index].startMs + localMs
            if (selected != index || (playhead - clips[index].startMs - localMs).let { kotlin.math.abs(it) > 90L }) {
                videoView?.pause()
                playing = false
                val sameClip = selected == index
                selected = index
                playhead = target
                if (sameClip) videoView?.seekTo(target.toInt())
            }
        }
    }

    LaunchedEffect(playing, clips, clipWidthsPx) {
        while (playing && clips.isNotEmpty()) {
            var remaining = latestTimelinePosition
            var targetPx = 0f
            for (i in clips.indices) {
                val width = clipWidthsPx[i]
                if (remaining <= clips[i].durationMs || i == clips.lastIndex) {
                    targetPx += (remaining.toFloat() / clips[i].durationMs.coerceAtLeast(1L) * width)
                    break
                }
                remaining -= clips[i].durationMs
                targetPx += width
            }
            autoScrollingTimeline = true
            timelineScroll.scrollTo(targetPx.toInt().coerceIn(0, timelineScroll.maxValue))
            delay(70)
            autoScrollingTimeline = false
            delay(60)
        }
    }

    Column(modifier.fillMaxSize().background(EditorBg)) {
        // Compact CapCut-inspired header: leave the picture and timeline most of the screen.
        Row(
            Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(onClick = close) { Text("✕", color = Color.White, fontSize = 22.sp) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(project.title.ifBlank { "제목 없는 프로젝트" }, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text("${project.series.name} · 9:16", color = Muted, fontSize = 11.sp)
            }
            TextButton(onClick = { showVideo = true }) {
                Text("내보내기", color = EditorCyan, fontWeight = FontWeight.Bold)
            }
        }

        // Preview takes the available space, with video footage in front and the JOGIC card as fallback.
        Box(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 34.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center) {
            if (clip != null) {
                key(clip.uri, selected) {
                    AndroidView(
                        factory = { viewContext -> VideoView(viewContext).apply {
                            videoView = this
                            setVideoURI(Uri.parse(clip.uri))
                            setOnPreparedListener { player ->
                                ready = true
                                player.setOnSeekCompleteListener {
                                    if (playing && !isPlaying) start()
                                }
                                seekTo(playhead.coerceIn(clip.startMs, clip.endMs).toInt())
                            }
                            setOnCompletionListener { playing = false; playhead = clip.endMs }
                            setOnErrorListener { _, _, _ -> message = "이 영상은 미리보기할 수 없어."; true }
                        } },
                        modifier = Modifier.fillMaxHeight().aspectRatio(9f / 16f).clip(RoundedCornerShape(4.dp)),
                        onRelease = { it.stopPlayback(); videoView = null; ready = false }
                    )
                }
            } else {
                VideoCardPreview(project, selected, Modifier.fillMaxHeight().aspectRatio(9f / 16f))
                Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("영상부터 넣고 편집을 시작해", color = Color.White, fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp)
                    Button(onClick = { videoPicker.launch(arrayOf("video/*")) },
                        colors = ButtonDefaults.buttonColors(containerColor = EditorCyan, contentColor = Color.Black)) {
                        Text(if (importingVideo) "불러오는 중…" else "＋ 영상 선택", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth().height(46.dp).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${seconds(timelinePosition)}  /  ${
                if (clips.isEmpty()) "${project.video.length}s" else seconds(timelineDuration)
            }", color = Muted, fontSize = 12.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { showVideo = true }) { Text("비율 9:16", color = Muted, fontSize = 12.sp) }
                TextButton(onClick = {
                    val view = videoView
                    if (view != null && ready) {
                        if (playing) { view.pause(); playing = false }
                        else {
                            if (playhead >= (clip?.endMs ?: 0L)) { playhead = clip?.startMs ?: 0L; view.seekTo(playhead.toInt()) }
                            view.start(); playing = true
                        }
                    } else if (clips.isEmpty()) message = "아래 클립에서 영상을 추가해줘."
                }) { Text(if (playing) "Ⅱ" else "▶", color = Color.White, fontSize = 22.sp) }
                TextButton(onClick = { showVideo = true }) { Text("↶", color = Muted, fontSize = 21.sp) }
            }
        }

        // Timeline region: thumb strip + simple audio/text lanes, intentionally no waveform.
        Column(Modifier.fillMaxWidth().background(Color(0xFF171717)).heightIn(min = 180.dp, max = 242.dp)
            .padding(top = 8.dp, bottom = 6.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("타임라인", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${clips.size}개 클립", color = Muted, fontSize = 11.sp)
                    TextButton(onClick = { videoPicker.launch(arrayOf("video/*")) }) {
                        Text("＋ 영상", color = EditorCyan, fontSize = 11.sp)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(24.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(seconds(timelinePosition), color = EditorCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Text(if (clips.isEmpty()) "${project.video.length}s" else seconds(timelineDuration), color = Muted, fontSize = 11.sp)
            }
            Box(Modifier.fillMaxWidth().heightIn(min = 142.dp, max = 174.dp)
                .onSizeChanged { timelineViewportPx = it.width }) {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().height(66.dp).horizontalScroll(timelineScroll)
                        .padding(start = with(density) { (timelineViewportPx / 2).toDp() },
                            end = with(density) { (timelineViewportPx / 2).toDp() }),
                        horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    clips.forEachIndexed { index, item ->
                        val width = with(density) { clipWidthsPx.getOrElse(index) { 90f }.toDp() }
                        Box(Modifier.width(width).height(58.dp).clip(RoundedCornerShape(5.dp))
                            .background(EditorLine)
                            .border(if (index == selected) 2.dp else 1.dp,
                                if (index == selected) EditorCyan else EditorLine, RoundedCornerShape(5.dp))
                            .clickable {
                                val target = clipStartsPx.getOrElse(index) { 0f }.toInt()
                                scope.launch { timelineScroll.animateScrollTo(target) }
                            }
                            .padding(2.dp)) {
                            ClipThumbnailStrip(item, Modifier.fillMaxSize())
                        }
                    }
                }
                    if (clip != null) {
                        Row(Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(clip.name, Modifier.weight(1f), color = Muted, fontSize = 10.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            TextButton(onClick = { editingClip = clip }) {
                                Text("자르기 / 분할", color = EditorCyan, fontSize = 10.sp)
                            }
                            TextButton(onClick = {
                                val revised = clips.filterIndexed { index, _ -> index != selected }
                                update(project.copy(video = project.video.copy(footage = null, clips = revised)))
                                selected = (selected - 1).coerceAtLeast(0)
                                playhead = revised.getOrNull(selected)?.startMs ?: 0L
                                playing = false
                                videoView?.pause()
                            }) { Text("삭제", color = Color(0xFFFF807A), fontSize = 10.sp) }
                        }
                    }
                    TimelineLane("♫", if (project.video.audioName.isBlank()) "오디오 추가" else project.video.audioName,
                        project.video.audioName.isNotBlank(), Modifier.fillMaxWidth().clickable { showVideo = true })
                    TimelineLane("T", if (project.title.isBlank()) "텍스트 추가" else project.title,
                        project.title.isNotBlank(), Modifier.fillMaxWidth().clickable { editText = true })
                }
                // CapCut-style fixed I playhead continues across the video, audio, and text lanes.
                Box(Modifier.align(Alignment.TopCenter).width(2.dp).fillMaxHeight()
                    .background(Color.White.copy(alpha = .95f)))
            }
        }

        if (message.isNotBlank()) Text(message, color = Color(0xFFFF9088), fontSize = 11.sp,
            modifier = Modifier.fillMaxWidth().background(EditorPanel).padding(horizontal = 12.dp, vertical = 4.dp))

        Row(Modifier.fillMaxWidth().height(74.dp).background(Color(0xFF131313))
            .horizontalScroll(rememberScrollState()).padding(horizontal = 5.dp),
            horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            EditorTool("✂", "편집") {
                if (clip != null) editingClip = clip else videoPicker.launch(arrayOf("video/*"))
            }
            EditorTool("♫", "오디오") { showVideo = true }
            EditorTool("T", "텍스트") { editText = true }
            EditorTool("▧", "오버레이") { picker.launch(arrayOf("image/*")) }
            EditorTool("CC", "캡션") { editText = true }
            EditorTool("✧", "효과") {
                update(project.copy(video = project.video.copy(fades = !project.video.fades)))
                message = if (project.video.fades) "화면 전환 효과를 껐어." else "화면 전환 페이드를 켰어."
            }
            EditorTool("＋", "영상 추가") { videoPicker.launch(arrayOf("video/*")) }
        }
    }

    if (showVideo) VideoExportDialog(project, { update(project.copy(video = it)) }) { showVideo = false }
    editingClip?.let { selectedClip ->
        FootageEditor(
            source = selectedClip,
            onApply = { revised ->
                val latest = project.video.timelineClips.toMutableList()
                if (selected in latest.indices) latest[selected] = revised
                update(project.copy(video = project.video.copy(footage = null, clips = latest)))
                playhead = revised.startMs
                editingClip = null
            },
            onSplit = { left, right ->
                val latest = project.video.timelineClips.toMutableList()
                if (selected in latest.indices) {
                    latest[selected] = left
                    latest.add(selected + 1, right)
                }
                update(project.copy(video = project.video.copy(footage = null, clips = latest)))
                editingClip = null
            },
            close = { editingClip = null }
        )
    }
    if (editText) {
        AlertDialog(
            onDismissRequest = { editText = false },
            title = { Text("텍스트와 콘텐츠") },
            text = {
                Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioField("영상 제목", project.title, { update(project.copy(title = it)) })
                    StudioField("에피소드", project.episode, { update(project.copy(episode = it)) })
                    StudioField("곡 또는 앨범", track.title, { replaceTrack(selected.coerceIn(0, project.tracks.lastIndex), track.copy(title = it)) })
                    StudioField("아티스트", track.artist, { replaceTrack(selected.coerceIn(0, project.tracks.lastIndex), track.copy(artist = it)) })
                    when (project.series) {
                        Series.DECODED -> {
                            StudioField("영어 가사", project.english, { update(project.copy(english = it)) }, singleLine = false)
                            StudioField("한국어 해석", project.korean, { update(project.copy(korean = it)) }, singleLine = false)
                        }
                        else -> StudioField("설명", track.detail, { replaceTrack(selected.coerceIn(0, project.tracks.lastIndex), track.copy(detail = it)) }, singleLine = false)
                    }
                    OutlinedButton(onClick = { picker.launch(arrayOf("image/*")) }) { Text("앨범 이미지 / 오버레이 선택") }
                    if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = { TextButton(onClick = { editText = false }) { Text("완료") } }
        )
    }
}

@Composable
private fun TimelineLane(icon: String, label: String, active: Boolean, modifier: Modifier = Modifier) {
    Row(modifier.height(34.dp).padding(start = 10.dp, end = 10.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(icon, Modifier.width(52.dp), color = if (active) EditorCyan else Muted, fontSize = 15.sp)
        Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(5.dp))
            .background(if (active) Color(0xFF16454A) else EditorPanel).padding(horizontal = 9.dp),
            contentAlignment = Alignment.CenterStart) {
            Text(label, color = if (active) EditorCyan else Muted, fontSize = 11.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun EditorTool(icon: String, label: String, action: () -> Unit) {
    Column(Modifier.width(70.dp).fillMaxHeight().clickable(onClick = action).padding(vertical = 8.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(icon, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(3.dp))
        Text(label, color = Muted, fontSize = 10.sp, maxLines = 1)
    }
}

@Composable
internal fun StudioField(
    label: String, value: String, onChange: (String) -> Unit,
    singleLine: Boolean = true, minLines: Int = 1
) {
    OutlinedTextField(value, onChange, modifier = Modifier.fillMaxWidth(),
        label = { Text(label) }, singleLine = singleLine, minLines = minLines)
}

@Composable
internal fun Cover(uri: String, accent: Color, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(accent.copy(alpha = .12f)),
        contentAlignment = Alignment.Center) {
        Text("JOGIC", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Black)
        if (uri.isNotBlank()) AsyncImage(model = uri, contentDescription = "앨범 커버",
            modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
private fun VideoCardPreview(project: Project, selected: Int, modifier: Modifier) {
    val safe = selected.coerceIn(0, project.tracks.lastIndex)
    val track = project.tracks[safe]
    Column(modifier.clip(RoundedCornerShape(4.dp)).background(Color.Black).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text("JOGIC ${project.series.name}", color = project.series.accent, fontSize = 12.sp, fontWeight = FontWeight.Black)
        Text(project.title.ifBlank { "영상 제목" }, color = Color.White, fontSize = 19.sp,
            fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Cover(track.cover, project.series.accent, Modifier.fillMaxWidth().weight(1f))
        Text(track.title.ifBlank { "곡 또는 앨범 이름" }, color = project.series.accent,
            fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(track.artist.ifBlank { "아티스트" }, color = Color.White, fontSize = 13.sp)
        if (project.series == Series.DECODED && project.korean.isNotBlank())
            Text(project.korean, color = Color.White, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(project.episode.takeIf { it.isNotBlank() }?.let { "EP.$it" } ?: "", color = Muted, fontSize = 11.sp)
            Text("@jogic_", color = Muted, fontSize = 11.sp)
        }
    }
}
