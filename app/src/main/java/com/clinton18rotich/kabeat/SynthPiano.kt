package com.clinton18rotich.kabeat

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

object SynthPiano {

    fun note(freq: Double, sampleRate: Int, durationSec: Double, velocity: Float = 0.8f): ShortArray {
        val total = (durationSec * sampleRate).toInt()
        val out = FloatArray(total)
        val inharm = 0.0002
        val partials = 8
        for (p in 1..partials) {
            val partialFreq = freq * p * kotlin.math.sqrt(1.0 + inharm * p * p)
            if (partialFreq > sampleRate / 2.0) break
            val amp = (1.0 / p.toDouble().pow(1.4)) * velocity
            val decay = 1.2 + p * 0.55
            for (i in 0 until total) {
                val t = i.toDouble() / sampleRate
                val env = exp(-t * decay)
                val attack = if (i < 80) i / 80.0 else 1.0
                out[i] += (sin(2 * PI * partialFreq * t) * env * attack * amp).toFloat()
            }
        }
        for (i in 0 until minOf(total, 400)) {
            val t = i.toDouble() / sampleRate
            val click = (Random.nextFloat() * 2f - 1f) * exp(-t * 90.0).toFloat() * 0.12f * velocity
            out[i] += click
        }
        return ShortArray(total) { (out[it].coerceIn(-1f, 1f) * 32767f).roundToInt().toShort() }
    }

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

        // Pianist-style: chord changes every 2 beats (half-bar) for real progression movement
        val chordEvents = mutableListOf<Pair<Int, Int>>() // (beatOffset, chordRootMidi)
        for (bar in 0 until bars) {
            val root1 = chordRoots[(bar * 2) % chordRoots.size]
            val root2 = chordRoots[(bar * 2 + 1) % chordRoots.size]
            chordEvents.add(Pair(bar * 4, root1))
            chordEvents.add(Pair(bar * 4 + 2, root2))
        }

        var prevVoicing: IntArray? = null
        for ((beatStart, chordRoot) in chordEvents) {
            val onset = beatStart * beatSamples
            val chord = MusicTheory.chordNotes(chordRoot, minor, isMinorChord = false)
            val voiced = voiceLeadChord(chord, prevVoicing)
            prevVoicing = voiced

            val chordFreqs = voiced.map { MusicTheory.midiToFreq(it) }

            // Left hand: bass root on beat 1 of this half-bar, fifth on beat 2
            val bass1 = MusicTheory.midiToFreq(voiced[0] - 12)
            val bass2 = MusicTheory.midiToFreq(voiced[2] - 12)
            addTo(mix, note(bass1, sr, 1.1, 0.72f), onset, 0.55f)
            addTo(mix, note(bass2, sr, 0.9, 0.55f), onset + beatSamples, 0.40f)

            when (style) {
                "Afrobeats" -> {
                    // Comping stabs: 0, 0.75, 1.5, 2.25 within the half-bar
                    for (b in doubleArrayOf(0.0, 0.75, 1.5)) {
                        for (f in chordFreqs) {
                            addTo(mix, note(f, sr, 0.45, 0.6f), onset + (b * beatSamples).toInt(), 0.32f)
                        }
                    }
                }
                "Gospel" -> {
                    // Rich 4-note voicing + 8th-note runs on top
                    for (f in chordFreqs) addTo(mix, note(f, sr, 1.5, 0.5f), onset, 0.28f)
                    addTo(mix, note(chordFreqs[0] * 2.0, sr, 0.6, 0.55f), onset, 0.20f)
                    // Run: quick ascending scale notes on the last beat
                    for (k in 0 until 4) {
                        val scaleStep = chord[0] + (k * 2)
                        val f = MusicTheory.midiToFreq(scaleStep + 12)
                        addTo(mix, note(f, sr, 0.15, 0.55f), onset + ((1.5 + k * 0.125) * beatSamples).toInt(), 0.22f)
                    }
                }
                "Emotional" -> {
                    // Slow arpeggio: root-third-fifth-octave, spread over 2 beats
                    val arp = doubleArrayOf(0.0, 0.5, 1.0, 1.5)
                    for ((idx, b) in arp.withIndex()) {
                        val f = when (idx % 4) {
                            0 -> chordFreqs[0]
                            1 -> chordFreqs[1]
                            2 -> chordFreqs[2]
                            else -> chordFreqs[0] * 2.0
                        }
                        addTo(mix, note(f, sr, 0.9, 0.55f), onset + (b * beatSamples).toInt(), 0.35f)
                    }
                }
                else -> { // Pop
                    // Block chord on beat 1, light re-hit on beat 2
                    for (f in chordFreqs) addTo(mix, note(f, sr, 1.1, 0.62f), onset, 0.35f)
                    for (f in chordFreqs) addTo(mix, note(f, sr, 0.7, 0.45f), onset + beatSamples, 0.25f)
                }
            }
        }
        return toShort(mix)
    }

    /** Voice leading: move each note to the closest pitch to previous voicing */
    private fun voiceLeadChord(chord: IntArray, prev: IntArray?): IntArray {
        if (prev == null) return chord
        return IntArray(chord.size) { i ->
            val target = chord[i]
            val prevNote = prev[i % prev.size]
            var best = target
            var bestDist = Int.MAX_VALUE
            // Try target, target ± 12
            for (delta in intArrayOf(0, -12, 12)) {
                val candidate = target + delta
                val d = kotlin.math.abs(candidate - prevNote)
                if (d < bestDist && candidate >= 36) {
                    bestDist = d
                    best = candidate
                }
            }
            best
        }
    }

    fun generateMelody(key: String, progression: String, bpm: Int, bars: Int, complexity: String = "Normal"): ShortArray {
        val sr = WavUtils.SAMPLE_RATE
        val beatSamples = (60.0 / bpm * sr).toInt()
        val total = beatSamples * 4 * bars
        val mix = FloatArray(total)
        val notes = MusicTheory.scaleMidiNotes(key, octaves = 3)
        val chordRoots = MusicTheory.progressionChordRoots(key, progression, bars)
        val rng = Random(42 + bpm)
        val density = when (complexity) {
            "Simple" -> 0.5
            "Busy" -> 1.0
            else -> 0.75
        }
        for (bar in 0 until bars) {
            val chordRoot = chordRoots[(bar * 2) % chordRoots.size]
            val chordPitches = setOf(chordRoot, chordRoot + 4, chordRoot + 7, chordRoot + 12)
            for (step in 0 until 8) {
                if (rng.nextFloat() > density) continue
                val onset = step * (beatSamples / 2)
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
