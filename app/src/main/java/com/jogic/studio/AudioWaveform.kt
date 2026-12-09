package com.jogic.studio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max

@Composable
internal fun AudioWaveformTrack(
    uri: String,
    startMs: Long,
    durationMs: Long,
    color: Color,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var peaks by remember(uri, startMs, durationMs) { mutableStateOf(emptyList<Float>()) }
    var failed by remember(uri, startMs, durationMs) { mutableStateOf(false) }
    LaunchedEffect(uri, startMs, durationMs) {
        peaks = emptyList()
        failed = false
        val decoded = withContext(Dispatchers.IO) {
            runCatching { decodeAudioPeaks(context, Uri.parse(uri), startMs, durationMs) }.getOrNull()
        }
        peaks = decoded.orEmpty()
        failed = decoded.isNullOrEmpty()
    }
    Canvas(modifier.fillMaxWidth().height(46.dp)) {
        if (peaks.isEmpty()) {
            val center = size.height / 2f
            val step = 7.dp.toPx()
            var x = step / 2f
            while (x < size.width) {
                drawLine(color.copy(alpha = if (failed) .22f else .42f), Offset(x, center - 3.dp.toPx()),
                    Offset(x, center + 3.dp.toPx()), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                x += step
            }
        } else {
            val step = size.width / peaks.size
            val stroke = (step * .48f).coerceAtLeast(1.dp.toPx())
            peaks.forEachIndexed { index, peak ->
                val halfHeight = (peak.coerceIn(0f, 1f) * size.height * .46f).coerceAtLeast(2.dp.toPx())
                val x = step * (index + .5f)
                drawLine(color, Offset(x, size.height / 2f - halfHeight),
                    Offset(x, size.height / 2f + halfHeight), strokeWidth = stroke, cap = StrokeCap.Round)
            }
        }
    }
}

private fun decodeAudioPeaks(context: Context, uri: Uri, startMs: Long, durationMs: Long): List<Float> {
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    try {
        extractor.setDataSource(context, uri, null)
        val track = (0 until extractor.trackCount).firstOrNull { index ->
            extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: return emptyList()
        val format = extractor.getTrackFormat(track)
        val mime = format.getString(MediaFormat.KEY_MIME) ?: return emptyList()
        val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
        val sourceDuration = format.getLong(MediaFormat.KEY_DURATION)
        val fromUs = startMs.coerceAtLeast(0L) * 1_000
        val untilUs = (fromUs + durationMs.coerceAtLeast(1L) * 1_000).coerceAtMost(sourceDuration)
        if (untilUs <= fromUs) return emptyList()
        extractor.selectTrack(track)
        extractor.seekTo(fromUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        val decoder = MediaCodec.createDecoderByType(mime)
        codec = decoder
        decoder.configure(format, null, null, 0)
        decoder.start()

        val bars = FloatArray(120)
        val counts = IntArray(120)
        val info = MediaCodec.BufferInfo()
        var inputEnded = false
        var outputEnded = false
        var pcmEncoding = 2
        var guard = 0
        while (!outputEnded && guard++ < 200_000) {
            if (!inputEnded) {
                val inputIndex = decoder.dequeueInputBuffer(10_000)
                if (inputIndex >= 0) {
                    val input = decoder.getInputBuffer(inputIndex) ?: continue
                    input.clear()
                    val size = extractor.readSampleData(input, 0)
                    val time = extractor.sampleTime
                    if (size < 0 || time < 0 || time >= untilUs) {
                        decoder.queueInputBuffer(inputIndex, 0, 0, max(time, 0L), MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputEnded = true
                    } else {
                        decoder.queueInputBuffer(inputIndex, 0, size, time, 0)
                        extractor.advance()
                    }
                }
            }
            when (val outputIndex = decoder.dequeueOutputBuffer(info, 10_000)) {
                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    pcmEncoding = runCatching { decoder.outputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING) }.getOrDefault(2)
                }
                MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                else -> if (outputIndex >= 0) {
                    val output = decoder.getOutputBuffer(outputIndex)
                    if (output != null && info.size > 0) {
                        output.position(info.offset)
                        output.limit(info.offset + info.size)
                        val pcm = output.slice().order(ByteOrder.LITTLE_ENDIAN)
                        if (pcmEncoding == 4) {
                            val floats = pcm.asFloatBuffer()
                            val count = floats.remaining()
                            for (sample in 0 until count) {
                                val timeUs = info.presentationTimeUs + sample.toLong() * 1_000_000L / (sampleRate * channels)
                                if (timeUs in fromUs until untilUs) addPeak(bars, counts, timeUs, fromUs, untilUs, abs(floats.get(sample)))
                            }
                        } else {
                            val shorts = pcm.asShortBuffer()
                            val count = shorts.remaining()
                            for (sample in 0 until count) {
                                val timeUs = info.presentationTimeUs + sample.toLong() * 1_000_000L / (sampleRate * channels)
                                if (timeUs in fromUs until untilUs) addPeak(bars, counts, timeUs, fromUs, untilUs,
                                    abs(shorts.get(sample).toInt()) / 32768f)
                            }
                        }
                    }
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputEnded = true
                    decoder.releaseOutputBuffer(outputIndex, false)
                }
            }
        }
        return bars.mapIndexed { index, value -> if (counts[index] == 0) 0f else value }
    } finally {
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        runCatching { extractor.release() }
    }
}

private fun addPeak(bars: FloatArray, counts: IntArray, timeUs: Long, startUs: Long, endUs: Long, amplitude: Float) {
    val index = (((timeUs - startUs).toDouble() / (endUs - startUs)) * bars.size)
        .toInt().coerceIn(0, bars.lastIndex)
    bars[index] = max(bars[index], amplitude)
    counts[index]++
}
