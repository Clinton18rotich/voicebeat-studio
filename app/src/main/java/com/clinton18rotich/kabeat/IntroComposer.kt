package com.clinton18rotich.kabeat

import java.io.File
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

object IntroComposer {

    /**
     * Generates a complete one-shot intro (not looped) that ends cleanly with a fill.
     * Length = exactly 1 bar (4 beats) + 1 extra beat turnaround.
     */
    fun generateIntro(
        file: File,
        key: String,
        style: String,
        bpm: Int,
        seed: Long = System.currentTimeMillis()
    ): Boolean {
        return try {
            val sr = WavUtils.SAMPLE_RATE
            val beatSamples = (60.0 / bpm * sr).toInt()
            val total = beatSamples * 5 // 1 bar + 1 beat fill
            val mix = FloatArray(total)
            val rng = Random(seed)

            val root = MusicTheory.keyRoot(key)
            val scale = MusicTheory.scaleMidiNotes(key, octaves = 3)
            val minor = MusicTheory.isMinorKey(key)

            // 1. Opening hook: 3–5 notes from scale, catchy contour (up-down-up)
            val hookBeats = doubleArrayOf(0.0, 0.5, 1.0, 1.5, 2.0)
            val baseIdx = scale.indexOfFirst { it >= root + 12 }.coerceAtLeast(0)
            val contour = intArrayOf(0, 2, 1, 3, 2) // scale degree offsets
            for ((i, b) in hookBeats.withIndex()) {
                val deg = (baseIdx + contour[i] + rng.nextInt(-1, 2)).coerceIn(0, scale.size - 1)
                val midi = scale[deg]
                val freq = MusicTheory.midiToFreq(midi)
                val dur = if (i == hookBeats.lastIndex) 1.1 else 0.6
                val isGuitar = style.contains("Guitar")
                val noteSamples = if (isGuitar)
                    SynthGuitar.pluck(freq, sr, dur, 0.5)
                else
                    SynthPiano.note(freq, sr, dur, 0.7f)
                addTo(mix, noteSamples, (b * beatSamples).toInt(), 0.55f)
            }

            // 2. Harmony enters on beat 2: soft chord pad underneath
            val chordRoot = root
            val chord = MusicTheory.chordNotes(chordRoot, minor, isMinorChord = false)
            for (m in chord) {
                val freq = MusicTheory.midiToFreq(m)
                val pad = SynthPiano.note(freq, sr, 2.2, 0.45f)
                addTo(mix, pad, (2.0 * beatSamples).toInt(), 0.30f)
            }

            // 3. Turnaround fill on beat 4.5 → 5: quick ascending run
            val fillNotes = 4
            for (i in 0 until fillNotes) {
                val midi = scale[(baseIdx + i).coerceIn(0, scale.size - 1)]
                val freq = MusicTheory.midiToFreq(midi)
                val note = SynthPiano.note(freq, sr, 0.25, 0.6f)
                val onset = ((4.0 + i * 0.25) * beatSamples).toInt()
                addTo(mix, note, onset, 0.45f)
            }

            // 4. Bass thump on beat 1 for impact
            val bass = SynthGuitar.pluck(MusicTheory.midiToFreq(root - 12), sr, 1.2, 0.3)
            addTo(mix, bass, 0, 0.45f)

            WavUtils.writeWav(file, toShort(mix))
            true
        } catch (_: Exception) {
            false
        }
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
