package com.jogic.studio

/** Cubic smoothstep envelope. The same curve is used for preview and PCM export.
 *  time units can be milliseconds or sample frames. Overlapping fades are scaled proportionally.
 */
internal class FadeEnvelope(duration: Long, fadeIn: Long, fadeOut: Long, volume: Float) {
    private val end = duration.coerceAtLeast(1).toDouble()
    private val level = volume.coerceIn(0f, 1f)
    private val requestedIn = fadeIn.coerceAtLeast(0).toDouble()
    private val requestedOut = fadeOut.coerceAtLeast(0).toDouble()
    private val fit = if (requestedIn + requestedOut > end) end / (requestedIn + requestedOut) else 1.0
    private val inLength = requestedIn * fit
    private val outLength = requestedOut * fit

    fun gainAt(time: Long): Float {
        val t = time.toDouble().coerceIn(0.0, end)
        val ratio = when {
            inLength > 0 && t < inLength -> t / inLength
            outLength > 0 && t > end - outLength -> (end - t) / outLength
            else -> 1.0
        }
        val x = ratio.coerceIn(0.0, 1.0)
        return (level * x * x * (3.0 - 2.0 * x)).toFloat()
    }
}
