package com.clinton18rotich.kabeat

import kotlin.math.roundToInt
import kotlin.random.Random

object SynthGuitar {

    /**
     * Karplus-Strong plucked string. Returns samples for one note.
     */
    fun pluck(freq: Double, sampleRate: Int, durationSec: Double, brightness: Double = 0.5): ShortArray {
        val delayLen = (sampleRate / freq).roundToInt().coerceAtLeast(2)
        val buf = FloatArray(delayLen)
        // excitation: noise burst filtered by brightness
        var prev = 0f
        for (i in 0 until delayLen) {
            val noise = Random.nextFloat() * 2f - 1f
            prev = prev * brightness.toFloat() + noise * (1f - brightness.toFloat())
            buf[i] = prev
        }
        val totalSamples = (durationSec * sampleRate).toInt()
        val out = ShortArray(totalSamples)
        var idx = 0
        var last = 0f
        for (i in 0 until totalSamples) {
            val cur = buf[idx]
            // low-pass averaging filter (string damping)
            val filtered = (cur + last) * 0.5f * 0.996f
            last = cur
            buf[idx] = filtered
            idx++
            if (idx >= delayLen) idx = 0
            val fade = if (i > totalSamples - 2000) (totalSamples - i) / 2000f else 1f
            out[i] = (cur * 0.6f * fade * 32767f).roundToInt().toShort()
        }
        return out
    }

    /** Mix a full strummed chord */
    fun strumChord(
        freqs: DoubleArray,
        sampleRate: Int,
        durationSec: Double,
        down: Boolean = true
    ): ShortArray {
        val total = (durationSec * sampleRate).toInt()
        val out = FloatArray(total)
        val strumDelay = (0.018 * sampleRate).toInt() // 18ms between strings
        val order = if (down) freqs.indices.toList() else freqs.indices.reversed().toList()
        order.forEachIndexed { i, idx ->
            val note = pluck(freqs[idx], sampleRate, durationSec, brightness = 0.45)
            val onset = i * strumDelay
            for (j in note.indices) {
                val pos = onset + j
                if (pos >= total) break
                out[pos] += note[j] / 32767f * 0.5f
            }
        }
        return ShortArray(total) { (out[it].coerceIn(-1f, 1f) * 32767f).roundToInt().toShort() }
    }

    /** Build a full progression arrangement with strum pattern */
    fun generate(
        key: String,
        progression: String,
        bpm: Int,
        bars: Int,
        style: String
    ): ShortArray {
        val sr = WavUtils.SAMPLE_RATE
        val beatSamples = (60.0 / bpm * sr).toInt()
        val total = beatSamples * 4 * bars
        val mix = FloatArray(total)
        val chordRoots = MusicTheory.progressionChordRoots(key, progression, bars)
        val minor = MusicTheory.isMinorKey(key)

        // strum pattern in beats (0 = beat 1, 0.5 = off-beat)
        val pattern = when (style) {
            "Fingerpick" -> doubleArrayOf(0.0, 0.5, 1.0, 1.5, 2.0, 2.5, 3.0, 3.5)
            else -> doubleArrayOf(0.0, 1.0, 1.5, 2.0, 3.0, 3.5) // Pop strum
        }

        for (bar in 0 until bars) {
            val chordRoot = chordRoots[bar % chordRoots.size]
            val chord = MusicTheory.chordNotes(chordRoot, minor, isMinorChord = false)
            // bass note an octave down
            val bassFreq = MusicTheory.midiToFreq(chord[0] - 12)
            val chordFreqs = chord.map { MusicTheory.midiToFreq(it) } +
                MusicTheory.midiToFreq(chord[0] - 12)

            for (p in pattern) {
                val onset = (p * beatSamples).toInt()
                val down = (p % 1.0 < 0.1)
                if (style == "Fingerpick") {
                    // pluck single note from chord or bass
                    val idx = ((p * 2).toInt()) % chordFreqs.size
                    val note = pluck(chordFreqs[idx], sr, 0.9, 0.4)
                    addTo(mix, note, onset, 0.55f)
                } else {
                    val strum = strumChord(chordFreqs.toDoubleArray(), sr, 1.1, down)
                    addTo(mix, strum, onset, if (down) 0.65f else 0.45f)
                }
            }
            // bass on beats 1 and 3
            for (b in intArrayOf(0, 2)) {
                val bass = pluck(bassFreq, sr, 1.4, 0.3)
                addTo(mix, bass, b * beatSamples, 0.5f)
            }
        }
        return toShort(mix)
    }

    private fun addTo(mix: FloatArray, note: ShortArray, onset: Int, gain: Float) {
        for (i in note.indices) {
            val pos = onset + i
            if (pos >= mix.size) break
            mix[pos] += note[i] / 32767f * gain
        }
    }

    private fun toShort(buf: FloatArray): ShortArray =
        ShortArray(buf.size) { (buf[it].coerceIn(-1f, 1f) * 32767f).roundToInt().toShort() }
}
