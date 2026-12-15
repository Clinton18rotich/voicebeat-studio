package com.clinton18rotich.kabeat

import java.io.File
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

object InstrumentGenerator {

    // Chord frequency tables (MIDI-like frequencies in Hz)
    private val chords: Map<String, List<DoubleArray>> = mapOf(
        "C"  to listOf(doubleArrayOf(261.63, 329.63, 392.00), doubleArrayOf(293.66, 349.23, 440.00), doubleArrayOf(329.63, 392.00, 493.88), doubleArrayOf(349.23, 440.00, 523.25)),
        "D"  to listOf(doubleArrayOf(293.66, 369.99, 440.00), doubleArrayOf(311.13, 392.00, 466.16), doubleArrayOf(369.99, 440.00, 554.37), doubleArrayOf(392.00, 493.88, 587.33)),
        "E"  to listOf(doubleArrayOf(329.63, 415.30, 493.88), doubleArrayOf(369.99, 440.00, 554.37), doubleArrayOf(415.30, 493.88, 622.25), doubleArrayOf(440.00, 554.37, 659.25)),
        "F"  to listOf(doubleArrayOf(349.23, 440.00, 523.25), doubleArrayOf(392.00, 493.88, 587.33), doubleArrayOf(440.00, 523.25, 698.46), doubleArrayOf(466.16, 587.33, 698.46)),
        "G"  to listOf(doubleArrayOf(392.00, 493.88, 587.33), doubleArrayOf(440.00, 554.37, 659.25), doubleArrayOf(493.88, 587.33, 739.99), doubleArrayOf(523.25, 659.25, 783.99)),
        "A"  to listOf(doubleArrayOf(440.00, 554.37, 659.25), doubleArrayOf(493.88, 622.25, 739.99), doubleArrayOf(554.37, 659.25, 830.61), doubleArrayOf(587.33, 739.99, 880.00)),
        "Am" to listOf(doubleArrayOf(440.00, 523.25, 659.25), doubleArrayOf(493.88, 587.33, 739.99), doubleArrayOf(523.25, 659.25, 783.99), doubleArrayOf(587.33, 698.46, 880.00)),
        "Dm" to listOf(doubleArrayOf(293.66, 349.23, 440.00), doubleArrayOf(349.23, 415.30, 523.25), doubleArrayOf(392.00, 466.16, 587.33), doubleArrayOf(440.00, 523.25, 659.25)),
        "Em" to listOf(doubleArrayOf(329.63, 392.00, 493.88), doubleArrayOf(392.00, 466.16, 587.33), doubleArrayOf(440.00, 523.25, 659.25), doubleArrayOf(493.88, 587.33, 739.99))
    )

    fun generate(
        file: File,
        key: String,
        style: String,
        bpm: Int,
        bars: Int
    ): Boolean {
        return try {
            val progression = chords[key] ?: chords["C"]!!
            val samples = when (style) {
                "Guitar Strum" -> generateGuitar(progression, bpm, bars)
                "Piano Arpeggio" -> generatePiano(progression, bpm, bars)
                else -> { // Guitar + Piano mix
                    val g = generateGuitar(progression, bpm, bars)
                    val p = generatePiano(progression, bpm, bars)
                    WavUtils.mixTracks(listOf(g, p), maxOf(g.size, p.size))
                }
            }
            WavUtils.writeWav(file, samples)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun generateGuitar(progression: List<DoubleArray>, bpm: Int, bars: Int): ShortArray {
        val beatMs = 60000.0 / bpm
        val beatSamples = (beatMs / 1000.0 * WavUtils.SAMPLE_RATE).toInt()
        val totalSamples = beatSamples * 4 * bars
        val buffer = FloatArray(totalSamples)

        for (bar in 0 until bars) {
            val chord = progression[bar % progression.size]
            // Strum on beat 1, 2.5, 4 (simple acoustic pattern)
            val strumBeats = doubleArrayOf(0.0, 1.5, 3.0)
            for (sb in strumBeats) {
                val startSample = (sb * beatSamples).toInt()
                for ((stringIdx, freq) in chord.withIndex()) {
                    val delay = stringIdx * (WavUtils.SAMPLE_RATE * 0.018).toInt() // 18ms strum offset
                    val onset = startSample + delay
                    val duration = (beatSamples * 1.6).toInt()
                    addPluckedString(buffer, onset, duration, freq, amp = 0.25f)
                }
            }
        }
        return floatToShort(buffer)
    }

    private fun addPluckedString(
        buffer: FloatArray,
        onset: Int,
        duration: Int,
        freq: Double,
        amp: Float
    ) {
        for (i in 0 until duration) {
            val idx = onset + i
            if (idx < 0 || idx >= buffer.size) continue
            val t = i.toDouble() / WavUtils.SAMPLE_RATE
            // Karplus-like pluck: fundamental + a few harmonics with exponential decay
            val env = exp(-t * 2.5)
            val attack = if (i < 200) i / 200.0 else 1.0 // 4.5ms attack to avoid clicks
            val sample =
                sin(2 * PI * freq * t) * 1.0 +
                sin(2 * PI * freq * 2 * t) * 0.45 +
                sin(2 * PI * freq * 3 * t) * 0.20 +
                sin(2 * PI * freq * 4 * t) * 0.08
            buffer[idx] += (sample * env * attack * amp).toFloat()
        }
    }

    private fun generatePiano(progression: List<DoubleArray>, bpm: Int, bars: Int): ShortArray {
        val beatMs = 60000.0 / bpm
        val beatSamples = (beatMs / 1000.0 * WavUtils.SAMPLE_RATE).toInt()
        val totalSamples = beatSamples * 4 * bars
        val buffer = FloatArray(totalSamples)

        for (bar in 0 until bars) {
            val chord = progression[bar % progression.size]
            // Piano arpeggio: 8 eighth notes per bar across chord tones
            val pattern = intArrayOf(0, 1, 2, 1, 0, 1, 2, 1)
            val eighth = beatSamples / 2
            for (step in 0 until 8) {
                val freq = chord[pattern[step] % chord.size]
                val onset = step * eighth
                val duration = (eighth * 2.2).toInt()
                addPianoNote(buffer, onset, duration, freq, amp = 0.22f)
            }
            // Bass root note on beat 1 & 3
            for (beatIdx in intArrayOf(0, 2)) {
                val onset = beatIdx * beatSamples
                addPianoNote(buffer, onset, (beatSamples * 1.8).toInt(), chord[0] / 2.0, amp = 0.18f)
            }
        }
        return floatToShort(buffer)
    }

    private fun addPianoNote(
        buffer: FloatArray,
        onset: Int,
        duration: Int,
        freq: Double,
        amp: Float
    ) {
        for (i in 0 until duration) {
            val idx = onset + i
            if (idx < 0 || idx >= buffer.size) continue
            val t = i.toDouble() / WavUtils.SAMPLE_RATE
            val env = exp(-t * 3.0)
            val attack = if (i < 150) i / 150.0 else 1.0
            val sample =
                sin(2 * PI * freq * t) * 1.0 +
                sin(2 * PI * freq * 2 * t) * 0.35 +
                sin(2 * PI * freq * 3 * t) * 0.12 +
                sin(2 * PI * freq * 5 * t) * 0.05
            buffer[idx] += (sample * env * attack * amp).toFloat()
        }
    }

    private fun floatToShort(buffer: FloatArray): ShortArray {
        val out = ShortArray(buffer.size)
        for (i in buffer.indices) {
            out[i] = (buffer[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
        }
        return out
    }
}
