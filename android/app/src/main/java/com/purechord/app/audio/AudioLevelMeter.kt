package com.purechord.app.audio

import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

data class MeterReading(
    val normalizedLevel: Float,
    val isClipping: Boolean,
)

/**
 * Computes studio-calibrated RMS dBFS (-60 dBFS..0 dBFS -> 0f..1f) and peak clipping
 * detection directly from 16-bit little-endian PCM buffers.
 */
object AudioLevelMeter {

    private const val MIN_DB = -58.0
    private const val CLIP_THRESHOLD = 0.96f

    fun measurePcm16(bytes: ByteArray): MeterReading {
        val sampleCount = bytes.size / 2
        if (sampleCount == 0) return MeterReading(0f, false)

        var sumSquares = 0.0
        var peak = 0
        var i = 0
        while (i + 1 < bytes.size) {
            val lo = bytes[i].toInt() and 0xFF
            val hi = bytes[i + 1].toInt()
            val sample = (hi shl 8) or lo
            val absSample = abs(sample)
            if (absSample > peak) peak = absSample
            val norm = sample / 32768.0
            sumSquares += norm * norm
            i += 2
        }
        return toReading(sumSquares, sampleCount, peak)
    }

    fun measurePcm16Buffer(buffer: ByteBuffer, bitsPerSample: Int, sampleCount: Int): MeterReading {
        if (bitsPerSample != 16 || sampleCount <= 0) return MeterReading(0f, false)
        val duplicate = buffer.duplicate()
        val maxBytes = minOf(duplicate.remaining(), sampleCount * 2)
        if (maxBytes < 2) return MeterReading(0f, false)

        var sumSquares = 0.0
        var peak = 0
        var readSamples = 0
        while (duplicate.remaining() >= 2 && readSamples < sampleCount) {
            val lo = duplicate.get().toInt() and 0xFF
            val hi = duplicate.get().toInt()
            val sample = (hi shl 8) or lo
            val absSample = abs(sample)
            if (absSample > peak) peak = absSample
            val norm = sample / 32768.0
            sumSquares += norm * norm
            readSamples++
        }
        return toReading(sumSquares, readSamples, peak)
    }

    private fun toReading(sumSquares: Double, count: Int, peak: Int): MeterReading {
        if (count <= 0) return MeterReading(0f, false)
        val rms = sqrt(sumSquares / count)
        val db = if (rms > 1e-6) 20.0 * log10(rms) else MIN_DB
        val normalized = ((db - MIN_DB) / -MIN_DB).toFloat().coerceIn(0f, 1f)
        val peakNorm = peak / 32768f
        return MeterReading(
            normalizedLevel = normalized,
            isClipping = peakNorm >= CLIP_THRESHOLD,
        )
    }
}
