package com.clinton18rotich.kabeat

import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

object VoiceTuner {

    enum class Strength { SUBTLE, STRONG, ROBOT }

    /**
     * Rough frame-based pitch snap. Each ~80ms frame is pitch-detected,
     * snapped to nearest scale note, and replayed shifted (naive autotune).
     */
    fun tune(file: File, key: String, strength: Strength): Boolean {
        return try {
            val input = WavUtils.readWav(file) ?: return false
            if (input.size < 2000) return false
            val sr = WavUtils.SAMPLE_RATE
            val frameSize = (sr * 0.08).toInt() // 80ms
            val hopSize = (sr * 0.04).toInt()   // 40ms hop
            val out = ShortArray(input.size)

            var i = 0
            while (i < input.size) {
                val end = minOf(i + frameSize, input.size)
                val frame = input.copyOfRange(i, end)

                // Check if voice is present (RMS)
                var sum = 0L
                for (s in frame) sum += s.toLong() * s
                val rms = kotlin.math.sqrt(sum.toDouble() / frame.size)
                if (rms < 500.0) {
                    // silence — copy as-is
                    System.arraycopy(input, i, out, i, frame.size)
                    i += hopSize
                    continue
                }

                val pitch = detectPitch(frame, sr)
                if (pitch == null) {
                    System.arraycopy(input, i, out, i, frame.size)
                    i += hopSize
                    continue
                }
                val target = MusicTheory.snapFreqToScale(pitch, key)
                val ratio = when (strength) {
                    Strength.SUBTLE -> 1.0 + (target / pitch - 1.0) * 0.6
                    Strength.STRONG -> target / pitch
                    Strength.ROBOT -> target / pitch
                }
                val shifted = resampleFrame(frame, ratio)
                // overlap-add window (Hann-ish)
                for (j in shifted.indices) {
                    val pos = i + j
                    if (pos >= out.size) break
                    val w = hannWindow(j, shifted.size)
                    out[pos] = (out[pos] + shifted[j] * w).toInt().coerceIn(-32768, 32767).toShort()
                }
                i += hopSize
            }

            WavUtils.writeWav(file, out)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun detectPitch(frame: ShortArray, sr: Int): Double? {
        // Autocorrelation for pitch
        val minLag = (sr / 900.0).toInt()  // 900 Hz max
        val maxLag = (sr / 80.0).toInt()   // 80 Hz min
        val max = minOf(maxLag, frame.size / 2)
        var bestLag = -1
        var bestCorr = 0.0

        for (lag in minLag until max) {
            var corr = 0.0
            for (i in 0 until frame.size - lag) {
                corr += frame[i].toDouble() * frame[i + lag].toDouble()
            }
            if (corr > bestCorr) {
                bestCorr = corr
                bestLag = lag
            }
        }
        if (bestLag <= 0) return null
        return sr.toDouble() / bestLag
    }

    private fun resampleFrame(frame: ShortArray, ratio: Double): ShortArray {
        val newLen = (frame.size / ratio).toInt().coerceAtLeast(1)
        val out = ShortArray(newLen)
        for (i in 0 until newLen) {
            val srcIdx = i * ratio
            val i0 = srcIdx.toInt().coerceIn(0, frame.size - 1)
            val i1 = (i0 + 1).coerceIn(0, frame.size - 1)
            val frac = srcIdx - i0
            out[i] = ((frame[i0] * (1 - frac) + frame[i1] * frac).roundToInt()).toShort()
        }
        return out
    }

    private fun hannWindow(i: Int, n: Int): Float {
        if (n <= 1) return 1f
        return (0.5 - 0.5 * kotlin.math.cos(2.0 * kotlin.math.PI * i / (n - 1))).toFloat()
    }
}
