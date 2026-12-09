package com.jogic.studio

import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
    var checkingAudio by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var stopJob by remember { mutableStateOf<Job?>(null) }
    var duration by remember(settings.audioUri) { mutableStateOf<Long?>(null) }
    val busy = renderJob != null || copying || checkingAudio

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
                    change(settings.copy(audioUri = uri.toString(), audioName = info.first, start = "0", length = newLength))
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

    AlertDialog(
        onDismissRequest = { if (!busy) close() },
        properties = DialogProperties(dismissOnBackPress = !busy, dismissOnClickOutside = !busy),
        title = { Text("영상 만들기") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("1080 × 1920 · 30fps · MP4", color = Muted)
                if (!busy && output == null) {
                    OutlinedButton(onClick = { audioPicker.launch(arrayOf("audio/*")) }) {
                        Text(if (settings.audioUri.isBlank()) "음원 불러오기" else "음원 변경")
                    }
                    if (settings.audioUri.isNotBlank()) {
                        Text(settings.audioName)
                        duration?.let { Text(String.format(Locale.KOREA, "음원 길이 %.2f초", it / 1000.0), color = Muted) }
                        StudioField("음원 시작(초)", settings.start, { change(settings.copy(start = it)) })
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = ::previewAudio) { Text(if (player == null) "구간 듣기" else "정지") }
                            TextButton(onClick = { change(settings.copy(audioUri = "", audioName = "")) }) { Text("음원 제거") }
                        }
                    } else Text("음원 없이도 영상으로 저장할 수 있어.", color = Muted)
                    StudioField("영상 길이(초)", settings.length, { change(settings.copy(length = it)) })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Switch(checked = settings.fades, onCheckedChange = { change(settings.copy(fades = it)) })
                        Text("화면 전환 페이드")
                    }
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
            if (!copying && !checkingAudio) TextButton(onClick = {
                val active = renderJob
                if (active != null) active.cancel() else close()
            }) { Text(if (renderJob != null) "취소" else "닫기") }
        }
    )
}
