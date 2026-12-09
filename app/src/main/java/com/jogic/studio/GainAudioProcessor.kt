package com.jogic.studio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import kotlin.math.roundToInt

/** Applies a clip-level gain and optional linear fades to decoded PCM samples. */
@OptIn(UnstableApi::class)
internal class GainAudioProcessor(
    private val volume: Float,
    private val durationMs: Long,
    private val fadeInMs: Long = 0,
    private val fadeOutMs: Long = 0
) : BaseAudioProcessor() {
    private var sampleRate = 0
    private var channelCount = 0
    private var pcmEncoding = C.ENCODING_INVALID
    private var samplePosition = 0L

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.pcmEncoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.pcmEncoding != C.ENCODING_PCM_FLOAT
        ) throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        sampleRate = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        pcmEncoding = inputAudioFormat.pcmEncoding
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: java.nio.ByteBuffer) {
        val outputBuffer = replaceOutputBuffer(inputBuffer.remaining())
        val totalFrames = (durationMs.coerceAtLeast(1L) * sampleRate / 1_000L).coerceAtLeast(1L)
        val fadeInFrames = fadeInMs.coerceAtLeast(0L) * sampleRate / 1_000L
        val fadeOutFrames = fadeOutMs.coerceAtLeast(0L) * sampleRate / 1_000L

        if (pcmEncoding == C.ENCODING_PCM_FLOAT) {
            while (inputBuffer.remaining() >= Float.SIZE_BYTES) {
                val gain = gainAt(samplePosition / channelCount, totalFrames, fadeInFrames, fadeOutFrames)
                outputBuffer.putFloat((inputBuffer.float * gain).coerceIn(-1f, 1f))
                samplePosition++
            }
        } else {
            while (inputBuffer.remaining() >= Short.SIZE_BYTES) {
                val gain = gainAt(samplePosition / channelCount, totalFrames, fadeInFrames, fadeOutFrames)
                outputBuffer.putShort((inputBuffer.short * gain).roundToInt().coerceIn(-32768, 32767).toShort())
                samplePosition++
            }
        }
        inputBuffer.position(inputBuffer.limit())
        outputBuffer.flip()
    }

    private fun gainAt(frame: Long, totalFrames: Long, fadeInFrames: Long, fadeOutFrames: Long): Float {
        var gain = volume.coerceIn(0f, 1f)
        if (fadeInFrames > 0L && frame < fadeInFrames) {
            gain *= (frame.toFloat() / fadeInFrames).coerceIn(0f, 1f)
        }
        if (fadeOutFrames > 0L && frame >= totalFrames - fadeOutFrames) {
            gain *= ((totalFrames - frame).toFloat() / fadeOutFrames).coerceIn(0f, 1f)
        }
        return gain
    }
}
