package com.clinton18rotich.kabeat

import java.io.File
import kotlin.math.roundToInt
import kotlin.random.Random

object IntroComposer {

    private val templates = listOf(
        "Piano Hook (Pop)", "Guitar Anthem", "Afrobeats Groove",
        "Emotional Ballad", "Gospel Run", "Lo-Fi Keys"
    )

    fun generateIntro(
        file: File,
        key: String,
        style: String,
        bpm: Int,
        seed: Long = System.nanoTime()
    ): Boolean {
        return try {
            val sr = WavUtils.SAMPLE_RATE
            val beatSamples = (60.0 / bpm * sr).toInt()
            val total = beatSamples * 5 // 1 bar + 1 beat turnaround
            val mix = FloatArray(total)
            val rng = Random(seed)

            val root = MusicTheory.keyRoot(key)
            val scale = MusicTheory.scaleMidiNotes(key, octaves = 4)
            val minor = MusicTheory.isMinorKey(key)
            val template = templates[rng.nextInt(templates.size)]

            // Base octave for melody
            val baseIdx = scale.indexOfFirst { it >= root + 12 }.coerceAtLeast(0)

            // --- HARMONY PAD (enters beat 2) ---
            val chord = MusicTheory.chordNotes(root, minor, isMinorChord = false)
            for ((i, m) in chord.withIndex()) {
                val freq = MusicTheory.midiToFreq(m)
                val pad = SynthPiano.note(freq, sr, 2.4, 0.4f)
                val onset = ((1.5 + i * 0.1) * beatSamples).toInt()
                addTo(mix, pad, onset, 0.28f)
            }

            // --- BASS IMPACT (beat 1) ---
            val bass = SynthGuitar.pluck(MusicTheory.midiToFreq(root - 12), sr, 1.4, 0.3)
            addTo(mix, bass, 0, 0.5f)

            // --- TEMPLATE SPECIFIC MELODY ---
            when (template) {
                "Piano Hook (Pop)" -> {
                    // Famous 4-note ascending hook (e.g. "Clocks"/"Someone Like You" feel)
                    val degrees = intArrayOf(0, 2, 4, 2, 4, 5, 4)
                    val beats = doubleArrayOf(0.0, 0.5, 1.0, 1.5, 2.0, 2.5, 3.0)
                    for ((i, b) in beats.withIndex()) {
                        val midi = scale[(baseIdx + degrees[i] + rng.nextInt(-1, 2)).coerceIn(0, scale.lastIndex)]
                        val n = SynthPiano.note(MusicTheory.midiToFreq(midi), sr, 0.55, 0.75f)
                        addTo(mix, n, (b * beatSamples).toInt(), 0.55f)
                    }
                }
                "Guitar Anthem" -> {
                    // Strummed chord build + single-note riff
                    val chordFreqs = chord.map { MusicTheory.midiToFreq(it) } +
                        MusicTheory.midiToFreq(chord[0] - 12)
                    for (b in doubleArrayOf(0.0, 1.0, 2.0, 3.0)) {
                        val strum = SynthGuitar.strumChord(chordFreqs.toDoubleArray(), sr, 1.1, true)
                        addTo(mix, strum, (b * beatSamples).toInt(), 0.55f)
                    }
                    val riffDegrees = intArrayOf(4, 5, 4, 2)
                    for ((i, d) in riffDegrees.withIndex()) {
                        val midi = scale[(baseIdx + d).coerceIn(0, scale.lastIndex)]
                        val n = SynthGuitar.pluck(MusicTheory.midiToFreq(midi), sr, 0.5, 0.55)
                        addTo(mix, n, ((1.5 + i * 0.5) * beatSamples).toInt(), 0.5f)
                    }
                }
                "Afrobeats Groove" -> {
                    // Syncopated piano stabs + catchy high riff
                    val stabBeats = doubleArrayOf(0.0, 0.75, 1.5, 2.25, 3.0)
                    for (b in stabBeats) {
                        for (m in chord) {
                            val n = SynthPiano.note(MusicTheory.midiToFreq(m), sr, 0.5, 0.6f)
                            addTo(mix, n, (b * beatSamples).toInt(), 0.32f)
                        }
                    }
                    val riffDegrees = intArrayOf(7, 5, 4, 2, 4)
                    for ((i, d) in riffDegrees.withIndex()) {
                        val midi = scale[(baseIdx + d).coerceIn(0, scale.lastIndex)]
                        val n = SynthPiano.note(MusicTheory.midiToFreq(midi), sr, 0.35, 0.65f)
                        addTo(mix, n, ((1.0 + i * 0.4) * beatSamples).toInt(), 0.55f)
                    }
                }
                "Emotional Ballad" -> {
                    // Slow arpeggio + high melody
                    val arp = intArrayOf(0, 1, 2, 1, 0, 2, 1, 2)
                    for ((i, deg) in arp.withIndex()) {
                        val m = chord[deg % chord.size]
                        val n = SynthPiano.note(MusicTheory.midiToFreq(m), sr, 0.9, 0.55f)
                        addTo(mix, n, ((i * 0.5) * beatSamples).toInt(), 0.35f)
                    }
                    val melody = intArrayOf(7, 5, 4, 5, 4)
                    for ((i, d) in melody.withIndex()) {
                        val midi = scale[(baseIdx + d).coerceIn(0, scale.lastIndex)]
                        val n = SynthPiano.note(MusicTheory.midiToFreq(midi), sr, 1.0, 0.7f)
                        addTo(mix, n, ((1.0 + i * 0.75) * beatSamples).toInt(), 0.55f)
                    }
                }
                "Gospel Run" -> {
                    // Rich chord + fast ascending run on beat 4
                    val rich = chord.map { MusicTheory.midiToFreq(it) } +
                        chord.map { MusicTheory.midiToFreq(it + 12) }
                    for (f in rich) addTo(mix, SynthPiano.note(f, sr, 2.2, 0.5f), 0, 0.25f)
                    for (i in 0 until 6) {
                        val midi = scale[(baseIdx + i + 2).coerceIn(0, scale.lastIndex)]
                        val n = SynthPiano.note(MusicTheory.midiToFreq(midi), sr, 0.25, 0.65f)
                        addTo(mix, n, ((3.5 + i * 0.2) * beatSamples).toInt(), 0.55f)
                    }
                }
                else -> { // Lo-Fi Keys
                    // Mellow chord + sparse notes
                    for (b in doubleArrayOf(0.0, 2.0)) {
                        for (m in chord) {
                            val n = SynthPiano.note(MusicTheory.midiToFreq(m), sr, 2.0, 0.45f)
                            addTo(mix, n, (b * beatSamples).toInt(), 0.3f)
                        }
                    }
                    val notes = intArrayOf(4, 2, 0, 2)
                    for ((i, d) in notes.withIndex()) {
                        val midi = scale[(baseIdx + d + 2).coerceIn(0, scale.lastIndex)]
                        val n = SynthPiano.note(MusicTheory.midiToFreq(midi), sr, 0.8, 0.5f)
                        addTo(mix, n, ((1.0 + i * 0.6) * beatSamples).toInt(), 0.5f)
                    }
                }
            }

            // --- TURNAROUND FILL (beat 4.25 → 4.75) ---
            for (i in 0 until 3) {
                val midi = scale[(baseIdx + i + 1).coerceIn(0, scale.lastIndex)]
                val n = SynthPiano.note(MusicTheory.midiToFreq(midi), sr, 0.2, 0.6f)
                addTo(mix, n, ((4.25 + i * 0.2) * beatSamples).toInt(), 0.4f)
            }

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
