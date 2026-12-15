package com.clinton18rotich.kabeat

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

object SynthPiano {

    /**
     * One piano note: additive partials with slight inharmonicity (real piano strings are stiff).
     */
    fun note(freq: Double, sampleRate: Int, durationSec: Double, velocity: Float = 0.8f): ShortArray {
        val total = (durationSec * sampleRate).toInt()
        val out = FloatArray(total)

        // inharmonicity coefficient (real pianos ~0.0001–0.0004)
        val inharm = 0.0002
        val partials = 8

        for (p in 1..partials) {
            val partialFreq = freq * p * kotlin.math.sqrt(1.0 + inharm * p * p)
            if (partialFreq > sampleRate / 2.0) break
            // amplitude rolls off with partial number (brighter at attack, mellow later)
            val amp = (1.0 / p.toDouble().pow(1.4)) * velocity
            val decay = 1.2 + p * 0.55 // higher partials decay faster
            for (i in 0 until total) {
                val t = i.toDouble() / sampleRate
                val env = exp(-t * decay)
                val attack = if (i < 80) i / 80.0 else 1.0 // 1.8ms attack
                out[i] += (sin(2 * PI * partialFreq * t) * env * attack * amp).toFloat()
            }
        }

        // hammer transient (short bright click at onset)
        for (i in 0 until minOf(total, 400)) {
            val t = i.toDouble() / sampleRate
            val click = (Random.nextFloat() * 2f - 1f) * exp(-t * 90.0).toFloat() * 0.12f * velocity
            out[i] += click
        }

        return ShortArray(total) { (out[it].coerceIn(-1f, 1f) * 32767f).roundToInt().toShort() }
    }

    /** Chords + left-hand bass with proper voicing */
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

        for (bar in 0 until bars) {
            val chordRoot = chordRoots[bar % chordRoots.size]
            val chord = MusicTheory.chordNotes(chordRoot, minor, isMinorChord = false)
            val chordFreqs = chord.map { MusicTheory.midiToFreq(it) }

            // Left hand: bass root on beat 1, fifth on beat 3 (voice-led)
            val bass1 = MusicTheory.midiToFreq(chord[0] - 12)
            val bass2 = MusicTheory.midiToFreq(chord[2] - 12)
            addTo(mix, note(bass1, sr, 2.4, 0.75f), 0, 0.55f)
            addTo(mix, note(bass2, sr, 2.0, 0.6f), beatSamples * 2, 0.45f)

            // Right hand: chord voicing
            when (style) {
                "Gospel" -> {
                    // rich 6-note voicing
                    val rich = chordFreqs + chordFreqs.map { it * 2.0 }
                    for (f in rich) addTo(mix, note(f, sr, 2.6, 0.55f), 0, 0.35f)
                    // rhythmic stabs on off-beats
                    for (b in doubleArrayOf(1.5, 2.5, 3.5)) {
                        for (f in chordFreqs) {
                            addTo(mix, note(f, sr, 0.9, 0.5f), (b * beatSamples).toInt(), 0.28f)
                        }
                    }
                }
                "Afrobeats" -> {
                    // syncopated comping: hits on 1, 1.75, 2.5, 3.25
                    for (b in doubleArrayOf(0.0, 0.75, 1.5, 2.25, 3.0)) {
                        for (f in chordFreqs) {
                            val vel = if (b == 0.0) 0.65f else 0.5f
                            addTo(mix, note(f, sr, 1.0, vel), (b * beatSamples).toInt(), 0.35f)
                        }
                    }
                }
                "Emotional" -> {
                    // arpeggio flowing upward
                    val pattern = doubleArrayOf(0.0, 0.5, 1.0, 1.5, 2.0, 2.5, 3.0, 3.5)
                    for ((idx, b) in pattern.withIndex()) {
                        val f = when (idx % 4) {
                            0 -> chordFreqs[0]
                            1 -> chordFreqs[1]
                            2 -> chordFreqs[2]
                            else -> chordFreqs[0] * 2.0
                        }
                        addTo(mix, note(f, sr, 1.5, 0.55f), (b * beatSamples).toInt(), 0.38f)
                    }
                }
                else -> { // Pop: block chord on beat 1, short re-hit on 3
                    for (f in chordFreqs) addTo(mix, note(f, sr, 2.4, 0.65f), 0, 0.4f)
                    for (f in chordFreqs) addTo(mix, note(f, sr, 1.4, 0.5f), beatSamples * 2, 0.3f)
                }
            }
        }
        return toShort(mix)
    }

    /** Simple standalone melody generator on top of the progression (returns ShortArray) */
    fun generateMelody(key: String, progression: String, bpm: Int, bars: Int, complexity: String = "Normal"): ShortArray {
        val sr = WavUtils.SAMPLE_RATE
        val beatSamples = (60.0 / bpm * sr).toInt()
        val total = beatSamples * 4 * bars
        val mix = FloatArray(total)
        val notes = MusicTheory.scaleMidiNotes(key, octaves = 3)
        val chordRoots = MusicTheory.progressionChordRoots(key, progression, bars)

        val rng = Random(42 + bpm)
        // Build a simple 4-bar motif
        val density = when (complexity) {
            "Simple" -> 0.5
            "Busy" -> 1.0
            else -> 0.75
        }
        for (bar in 0 until bars) {
            val chordRoot = chordRoots[bar % chordRoots.size]
            val chordPitches = setOf(chordRoot, chordRoot + 4, chordRoot + 7, chordRoot + 12)
            // 8 eighth-note slots
            for (step in 0 until 8) {
                if (rng.nextFloat() > density) continue
                val onset = step * (beatSamples / 2)
                // Prefer chord tones on strong beats (step % 4 == 0), scale tones elsewhere
                val strongBeat = (step % 4 == 0)
                val candidates = if (strongBeat) {
                    notes.filter { it % 12 in chordPitches.map { p -> p % 12 } }
                } else notes.filter { it >= 60 && it <= 84 }
                if (candidates.isEmpty()) continue
                val midi = candidates.random(rng)
                val freq = MusicTheory.midiToFreq(midi)
                val dur = if (strongBeat) 0.9 else 0.45
                val n = note(freq, sr, dur, 0.6f)
                addTo(mix, n, onset, 0.5f)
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
