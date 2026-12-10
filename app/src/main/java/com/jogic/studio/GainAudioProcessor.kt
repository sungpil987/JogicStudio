package com.jogic.studio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import kotlin.math.roundToInt

/** Applies a clip-level gain and optional smooth fades to decoded PCM samples. */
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
    private var envelope = FadeEnvelope(1, 0, 0, volume)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        sampleRate = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        pcmEncoding = inputAudioFormat.encoding
        val lastFrame = (durationMs.coerceAtLeast(1L) * sampleRate / 1000L - 1).coerceAtLeast(1)
        envelope = FadeEnvelope(lastFrame, fadeInMs * sampleRate / 1000L, fadeOutMs * sampleRate / 1000L, volume)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: java.nio.ByteBuffer) {
        val outputBuffer = replaceOutputBuffer(inputBuffer.remaining())

        if (pcmEncoding == C.ENCODING_PCM_FLOAT) {
            while (inputBuffer.remaining() >= Float.SIZE_BYTES) {
                val gain = envelope.gainAt(samplePosition / channelCount)
                outputBuffer.putFloat((inputBuffer.float * gain).coerceIn(-1f, 1f))
                samplePosition++
            }
        } else {
            while (inputBuffer.remaining() >= Short.SIZE_BYTES) {
                val gain = envelope.gainAt(samplePosition / channelCount)
                outputBuffer.putShort((inputBuffer.short * gain).roundToInt().coerceIn(-32768, 32767).toShort())
                samplePosition++
            }
        }
        inputBuffer.position(inputBuffer.limit())
        outputBuffer.flip()
    }

    override fun onFlush() { samplePosition = 0L }
}
