package com.jogic.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.toArgb
import kotlin.math.min

internal const val VIDEO_WIDTH = 1080
internal const val VIDEO_HEIGHT = 1920

internal data class VideoScene(val track: Int?, val durationMs: Long)

internal fun videoScenes(project: Project, durationMs: Long): List<VideoScene> {
    val cards = if (project.series == Series.VS) 1 else project.tracks.size
    val closing = if (project.closing.isNotBlank()) min(2_000L, durationMs / 4) else 0L
    val body = durationMs - closing
    require(body / cards >= 500) { "곡마다 최소 0.5초가 표시되도록 영상 길이를 늘려줘." }
    return buildList {
        repeat(cards) { index ->
            add(VideoScene(index, body * (index + 1) / cards - body * index / cards))
        }
        if (closing > 0) add(VideoScene(null, closing))
    }
}

internal fun renderScene(context: Context, project: Project, scene: VideoScene): Bitmap {
    val bitmap = Bitmap.createBitmap(VIDEO_WIDTH, VIDEO_HEIGHT, Bitmap.Config.ARGB_8888)
    try {
        SceneCanvas(context, Canvas(bitmap)).draw(project, scene)
        return bitmap
    } catch (error: Exception) {
        bitmap.recycle()
        throw error
    }
}

private class SceneCanvas(private val context: Context, private val canvas: Canvas) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val white = Color.rgb(248, 248, 246)
    private val gray = Color.rgb(179, 179, 179)

    fun draw(project: Project, scene: VideoScene) {
        val accent = project.series.accent.toArgb()
        canvas.drawColor(Color.rgb(17, 17, 17))
        text("JOGIC ${project.series.name}", 74, 104, 820, 44, accent, 1, true)
        val index = scene.track
        if (index == null) {
            text(project.closing, 74, 605, 840, 83, white, 6, true)
        } else {
            text(project.title.ifBlank { "쇼츠" }, 74, 207, 840, 73, white, 2, true)
            if (project.series == Series.VS) {
                project.tracks.take(2).forEachIndexed { side, track ->
                    val x = 74 + side * 432
                    val tint = if (side == 0) accent else Series.ARCHIVE.accent.toArgb()
                    text(if (side == 0) "A" else "B", x, 565, 405, 72, tint, 1, true)
                    cover(track.cover, x, 674, 405, 405)
                    text(track.title, x, 1110, 405, 54, white, 2, true)
                    text(track.artist, x, 1260, 405, 35, gray, 2)
                    text(track.detail, x, 1380, 405, 35, tint, 2)
                }
            } else {
                val track = project.tracks[index]
                val decoded = project.series == Series.DECODED
                val coverHeight = if (decoded) 550 else 730
                cover(track.cover, 74, 401, 840, coverHeight)
                val detailsY = 401 + coverHeight + 37
                val heading = if (project.series == Series.PICKS && project.tracks.size > 1) {
                    "${(index + 1).toString().padStart(2, '0')}  ${track.title}"
                } else track.title
                val artistY = text(heading, 74, detailsY, 840, 62, accent, 2, true) + 12
                val contentY = text(track.artist, 74, artistY, 840, 40, white, 1) + 24
                if (decoded) {
                    val translationY = text(project.english, 74, contentY, 840, 42, gray, 2) + 12
                    val notesY = text(project.korean, 74, translationY, 840, 58, white, 3, true) + 12
                    text(project.commentary, 74, notesY, 840, 36, accent, 2)
                } else {
                    val notesY = text(track.detail, 74, contentY, 840, 38, gray, 2) + 14
                    if (project.series == Series.ARCHIVE) {
                        text(project.commentary, 74, notesY, 840, 44, white, 2)
                    }
                }
            }
        }
        if (project.episode.isNotBlank()) text("EP.${project.episode}", 74, 1745, 510, 34, gray, 1)
        text("@jogic_", 770, 1745, 200, 34, gray, 1)
    }

    private fun text(
        value: String, x: Int, y: Int, width: Int, size: Int, color: Int, lines: Int, bold: Boolean = false
    ): Int {
        if (value.isBlank()) return y
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size.toFloat()
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
        val layout = StaticLayout.Builder.obtain(value, 0, value.length, textPaint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false)
            .setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).build()
        canvas.save()
        canvas.translate(x.toFloat(), y.toFloat())
        layout.draw(canvas)
        canvas.restore()
        return y + layout.height
    }

    private fun cover(value: String, x: Int, y: Int, width: Int, height: Int) {
        val target = RectF(x.toFloat(), y.toFloat(), (x + width).toFloat(), (y + height).toFloat())
        paint.color = Color.rgb(34, 34, 34)
        canvas.drawRoundRect(target, 20f, 20f, paint)
        if (value.isBlank()) return
        val uri = Uri.parse(value)
        val image = try {
            if (Build.VERSION.SDK_INT >= 28) {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val longest = maxOf(info.size.width, info.size.height)
                    if (longest > 1600) decoder.setTargetSampleSize(((longest - 1) / 1600) + 1)
                }
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                val options = BitmapFactory.Options().apply {
                    inSampleSize = 1
                    while (maxOf(bounds.outWidth, bounds.outHeight) / inSampleSize > 1600) inSampleSize *= 2
                }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            }
        } catch (error: Exception) {
            throw IllegalArgumentException("앨범 커버를 읽을 수 없어. 커버를 다시 선택해줘.", error)
        } ?: error("앨범 커버를 읽을 수 없어. 커버를 다시 선택해줘.")

        try {
            val scale = maxOf(width.toFloat() / image.width, height.toFloat() / image.height)
            val cropWidth = (width / scale).toInt().coerceIn(1, image.width)
            val cropHeight = (height / scale).toInt().coerceIn(1, image.height)
            val left = (image.width - cropWidth) / 2
            val top = (image.height - cropHeight) / 2
            val clip = android.graphics.Path().apply { addRoundRect(target, 20f, 20f, android.graphics.Path.Direction.CW) }
            canvas.save()
            canvas.clipPath(clip)
            canvas.drawBitmap(image, Rect(left, top, left + cropWidth, top + cropHeight), target, paint)
            canvas.restore()
        } finally {
            image.recycle()
        }
    }
}
