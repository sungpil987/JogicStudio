package com.jogic.studio

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

@Composable
internal fun Editor(project: Project, update: (Project) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var pendingCover by rememberSaveable { mutableIntStateOf(-1) }
    var message by rememberSaveable { mutableStateOf("") }
    var showVideo by rememberSaveable { mutableStateOf(false) }
    var previewClosing by rememberSaveable { mutableStateOf(false) }
    val track = project.tracks[selected]

    fun replaceTrack(index: Int, replacement: Track) {
        update(project.copy(tracks = project.tracks.mapIndexed { i, old -> if (i == index) replacement else old }))
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val index = pendingCover
        pendingCover = -1
        if (uri != null && index in project.tracks.indices) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                replaceTrack(index, project.tracks[index].copy(cover = uri.toString()))
                message = ""
            } catch (_: SecurityException) {
                message = "이 이미지에 계속 접근할 수 없어. 다른 파일을 골라줘."
            }
        }
    }

    Column(
        modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("9:16 미리보기", fontWeight = FontWeight.Bold)
        Preview(project, selected, previewClosing, Modifier.align(Alignment.CenterHorizontally))
        if (project.closing.isNotBlank()) {
            TextButton(onClick = { previewClosing = !previewClosing }) {
                Text(if (previewClosing) "본문 미리보기" else "마지막 화면 미리보기")
            }
        }
        Button(onClick = { showVideo = true }, modifier = Modifier.fillMaxWidth()) { Text("영상 만들기 · MP4") }
        Text("변경사항은 이 기기에 자동 저장돼.", color = Muted, fontSize = 12.sp)
        StudioField("영상 제목", project.title, { update(project.copy(title = it)) })
        StudioField("에피소드 번호", project.episode, { update(project.copy(episode = it)) })

        if (project.tracks.size > 1) {
            Row(
                Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = { selected-- }, enabled = selected > 0) { Text("이전") }
                Text(if (project.series == Series.VS) "편집 · ${if (selected == 0) "A" else "B"}"
                    else "${selected + 1} / ${project.tracks.size}")
                OutlinedButton(onClick = { selected++ }, enabled = selected < project.tracks.lastIndex) { Text("다음") }
            }
        }

        StudioField("곡 또는 앨범 이름", track.title, { replaceTrack(selected, track.copy(title = it)) })
        StudioField("아티스트", track.artist, { replaceTrack(selected, track.copy(artist = it)) })
        OutlinedButton(onClick = {
            pendingCover = selected
            picker.launch(arrayOf("image/*"))
        }) { Text(if (track.cover.isBlank()) "앨범 커버 추가" else "앨범 커버 변경") }
        if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.error)
        if (track.cover.isNotBlank()) {
            TextButton(onClick = { replaceTrack(selected, track.copy(cover = "")) }) { Text("커버 제거") }
        }
        when (project.series) {
            Series.PICKS -> StudioField("추천 포인트", track.detail, { replaceTrack(selected, track.copy(detail = it)) })
            Series.DECODED -> {
                StudioField("영어 원문", project.english, { update(project.copy(english = it)) }, singleLine = false)
                StudioField("한국어 해석", project.korean, { update(project.copy(korean = it)) }, singleLine = false)
                StudioField("해설", project.commentary, { update(project.copy(commentary = it)) }, singleLine = false)
            }
            Series.ARCHIVE -> {
                StudioField("발매 연도 · 앨범 정보", track.detail, { replaceTrack(selected, track.copy(detail = it)) })
                StudioField("앨범 이야기", project.commentary, { update(project.copy(commentary = it)) }, singleLine = false)
            }
            Series.VS -> StudioField("비교 포인트", track.detail, { replaceTrack(selected, track.copy(detail = it)) })
        }
        if (project.series == Series.PICKS || project.series == Series.ARCHIVE) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    update(project.copy(tracks = project.tracks + Track()))
                    selected = project.tracks.size
                }) { Text("곡 추가") }
                if (project.tracks.size > 1) {
                    TextButton(onClick = {
                        val remaining = project.tracks.filterIndexed { index, _ -> index != selected }
                        selected = selected.coerceAtMost(remaining.lastIndex)
                        update(project.copy(tracks = remaining))
                    }) { Text("이 곡 삭제") }
                }
            }
        }
        StudioField("마지막 화면 문구", project.closing, {
            update(project.copy(closing = it))
            if (it.isBlank()) previewClosing = false
        }, singleLine = false)
    }
    if (showVideo) VideoExportDialog(project, { update(project.copy(video = it)) }) { showVideo = false }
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
        if (uri.isNotBlank()) {
            AsyncImage(model = uri, contentDescription = "앨범 커버", modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop)
        }
    }
}

@Composable
private fun Preview(project: Project, selected: Int, closing: Boolean, modifier: Modifier) {
    val series = project.series
    val accent = series.accent
    val track = project.tracks[selected]
    Column(
        modifier.widthIn(max = 300.dp).fillMaxWidth().aspectRatio(9f / 16f)
            .clip(RoundedCornerShape(18.dp)).background(Color(0xFF171717)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("JOGIC ${series.name}", color = accent, fontWeight = FontWeight.Black, fontSize = 14.sp)
        if (closing && project.closing.isNotBlank()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                PreviewText(project.closing, Color.White, 28, 6)
            }
        } else {
            PreviewText(project.title.ifBlank { "영상 제목" }, Color.White, 23, 2)
            when (series) {
                Series.VS -> {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            project.tracks.take(2).forEachIndexed { index, candidate ->
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    val sideColor = if (index == 0) accent else Series.ARCHIVE.accent
                                    PreviewText(if (index == 0) "A" else "B", sideColor, 20)
                                    Cover(candidate.cover, sideColor, Modifier.fillMaxWidth().aspectRatio(1f))
                                    PreviewText(candidate.title.ifBlank { "곡 제목" }, Color.White, 15, 2)
                                    PreviewText(candidate.artist, Muted, 12)
                                    PreviewText(candidate.detail, sideColor, 12, 2)
                                }
                            }
                        }
                    }
                }
                else -> {
                    Cover(track.cover, accent, Modifier.fillMaxWidth().weight(1f))
                    if (series == Series.PICKS && project.tracks.size > 1) {
                        PreviewText("NO. ${(selected + 1).toString().padStart(2, '0')}", accent, 12)
                    }
                    PreviewText(track.title.ifBlank { "곡 또는 앨범 이름" }, accent, 21, 2)
                    PreviewText(track.artist, Color.White, 14)
                    when (series) {
                        Series.PICKS -> PreviewText(track.detail, Muted, 13, 3)
                        Series.DECODED -> {
                            PreviewText(project.english, Muted, 13, 2)
                            PreviewText(project.korean, Color.White, 21, 3)
                            PreviewText(project.commentary, accent, 13, 2)
                        }
                        Series.ARCHIVE -> {
                            PreviewText(track.detail, accent, 12)
                            PreviewText(project.commentary, Color.White, 15, 3)
                        }
                        Series.VS -> Unit
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            PreviewText(project.episode.takeIf { it.isNotBlank() }?.let { "EP.$it" }.orEmpty(), Muted, 12)
            PreviewText("@jogic_", Muted, 12)
        }
    }
}

@Composable
private fun PreviewText(value: String, color: Color, size: Int, maxLines: Int = 1) {
    if (value.isNotBlank()) Text(value, color = color, fontSize = size.sp, lineHeight = (size + 3).sp,
        fontWeight = if (size >= 20) FontWeight.Black else FontWeight.Medium,
        maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}
