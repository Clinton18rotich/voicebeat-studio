package com.clinton18rotich.kabeat

import java.io.File
import kotlin.math.roundToInt
import kotlin.random.Random

object IntroComposer {

    private val templates = listOf(
        "Vybz Hi Piano Intro",
        "Vybz Hi Piano Intro",
        "Vybz Hi Piano Intro",
        "Vybz Hi Piano Intro",
        "Jamaican Hi Drop",
        "Dancehall Riddim",
        "Reggae Skank",
        "Piano Hook (Pop)",
        "Guitar Anthem",
        "Afrobeats Groove",
        "Emotional Ballad",
        "Gospel Run",
        "Lo-Fi Keys"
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
            val total = beatSamples * 8 // 2 bars
            val mix = FloatArray(total)
            val rng = Random(seed)

            val root = MusicTheory.keyRoot(key)
            val scale = MusicTheory.scaleMidiNotes(key, octaves = 4)
            val minor = MusicTheory.isMinorKey(key)
            val template = templates[rng.nextInt(templates.size)]
            val baseIdx = scale.indexOfFirst { it >= root + 12 }.coerceAtLeast(0)

            val chord = MusicTheory.chordNotes(root, minor, isMinorChord = false)
            for ((i, m) in chord.withIndex()) {
                val freq = MusicTheory.midiToFreq(m)
                val pad = SynthPiano.note(freq, sr, 2.4, 0.4f)
                addTo(mix, pad, ((1.5 + i * 0.1) * beatSamples).toInt(), 0.26f)
            }

            val bass = SynthGuitar.pluck(MusicTheory.midiToFreq(root - 12), sr, 1.4, 0.3)
            addTo(mix, bass, 0, 0.5f)

            when (template) {
                "Vybz Hi Piano Intro" -> vybzHiPianoIntro(mix, beatSamples, sr, rng)
                "Jamaican Hi Drop" -> jamaicanHiDrop(mix, beatSamples, sr, root, chord, rng)
                "Dancehall Riddim" -> dancehallRiddim(mix, beatSamples, sr, root, chord, scale, baseIdx, rng)
                "Reggae Skank" -> reggaeSkank(mix, beatSamples, sr, root, chord, scale, baseIdx, rng)
                "Piano Hook (Pop)" -> pianoHookPop(mix, beatSamples, sr, scale, baseIdx, rng)
                "Guitar Anthem" -> guitarAnthem(mix, beatSamples, sr, chord, scale, baseIdx, rng)
                "Afrobeats Groove" -> afrobeatsGroove(mix, beatSamples, sr, chord, scale, baseIdx, rng)
                "Emotional Ballad" -> emotionalBallad(mix, beatSamples, sr, chord, scale, baseIdx, rng)
                "Gospel Run" -> gospelRun(mix, beatSamples, sr, chord, scale, baseIdx, rng)
                else -> loFiKeys(mix, beatSamples, sr, chord, scale, baseIdx, rng)
            }

            WavUtils.writeWav(file, toShort(mix))
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Vybz Kartel "Hi" intro — based on actual user-hummed analysis:
     * Detected notes: E4 → G4 → F#4 → F#4 → A4 → A4 → G4 → G4 → D4
     * Most frequent: G4, F#4, E4, A4, D4
     * Key: G major / E minor
     * BPM: 95
     * Structure: 2 bars of 8 notes each (each note = 1/4 beat = 16th-ish)
     */
    private fun vybzHiPianoIntro(mix: FloatArray, beatSamples: Int, sr: Int, rng: Random) {
        // MIDI note numbers for detected pitches
        val E4 = 64
        val Fsh4 = 66
        val G4 = 67
        val A4 = 69
        val D4 = 62
        val D3 = 50
        val Fsh3 = 54
        val A3 = 57
        val G3 = 55

        // Detected melody sequence (from user hum)
        val melody = listOf(
            Triple(E4, 0.5, 0.75f),   // E4
            Triple(G4, 0.5, 0.7f),    // G4
            Triple(Fsh4, 0.25, 0.65f), // F#4 (quick)
            Triple(Fsh4, 0.25, 0.65f), // F#4
            Triple(A4, 0.5, 0.75f),   // A4
            Triple(A4, 0.5, 0.7f),    // A4
            Triple(G4, 0.5, 0.7f),    // G4
            Triple(G4, 0.5, 0.7f),    // G4
            Triple(D4, 1.0, 0.8f),    // D4 (longer)
        )

        var cursor = 0.0 // in beats
        for ((midi, durBeats, vel) in melody) {
            val onset = (cursor * beatSamples).toInt()
            if (onset < mix.size) {
                val n = SynthPiano.note(MusicTheory.midiToFreq(midi), sr, durBeats * 0.7, vel)
                addTo(mix, n, onset, 0.6f)
            }
            // Left-hand bass octave below on every other note
            if (midi >= D4) {
                val bassMidi = when (midi) {
                    G4 -> G3
                    A4 -> A3
                    Fsh4 -> Fsh3
                    D4 -> D3
                    else -> midi - 12
                }
                val bassNote = SynthPiano.note(MusicTheory.midiToFreq(bassMidi), sr, durBeats * 1.2, 0.55f)
                addTo(mix, bassNote, onset, 0.35f)
            }
            cursor += durBeats
        }

        // Repeat the melody once more for the 2nd bar
        cursor = 0.0
        for ((midi, durBeats, vel) in melody) {
            val onset = (cursor * beatSamples).toInt() + beatSamples * 4
            if (onset < mix.size) {
                val n = SynthPiano.note(MusicTheory.midiToFreq(midi), sr, durBeats * 0.7, vel)
                addTo(mix, n, onset, 0.55f)
            }
            cursor += durBeats
        }
    }

    // ===== OTHER TEMPLATES (unchanged) =====

    private fun jamaicanHiDrop(
        mix: FloatArray, beatSamples: Int, sr: Int,
        root: Int, chord: IntArray, rng: Random
    ) {
        val hiFreq = MusicTheory.midiToFreq(root + 24)
        val hi1 = SynthPiano.note(hiFreq, sr, 0.15, 0.85f)
        addTo(mix, hi1, 0, 0.75f)
        addTo(mix, hi1, (0.25 * beatSamples).toInt(), 0.35f)
        addTo(mix, hi1, (0.50 * beatSamples).toInt(), 0.18f)

        val chordFreqs = chord.map { MusicTheory.midiToFreq(it) }
        for (b in doubleArrayOf(1.5, 3.0)) {
            for (f in chordFreqs) {
                addTo(mix, SynthPiano.note(f, sr, 0.35, 0.75f), (b * beatSamples).toInt(), 0.4f)
            }
        }

        val bassPattern = doubleArrayOf(0.5, 1.0, 2.0, 3.5)
        val bassSemis = intArrayOf(0, 3, 7, 0)
        for ((i, b) in bassPattern.withIndex()) {
            val freq = MusicTheory.midiToFreq(root - 12 + bassSemis[i])
            val n = SynthGuitar.pluck(freq, sr, 0.55, 0.25)
            addTo(mix, n, (b * beatSamples).toInt(), 0.65f)
        }

        for (b in doubleArrayOf(1.0, 3.0)) {
            val rim = SynthPiano.note(MusicTheory.midiToFreq(root + 36), sr, 0.05, 0.9f)
            addTo(mix, rim, (b * beatSamples).toInt(), 0.45f)
        }
    }

    private fun dancehallRiddim(
        mix: FloatArray, beatSamples: Int, sr: Int,
        root: Int, chord: IntArray, scale: List<Int>, baseIdx: Int, rng: Random
    ) {
        val bassSemis = intArrayOf(0, 0, 7, 5, 3, 0)
        val bassBeats = doubleArrayOf(0.0, 0.5, 1.0, 1.5, 2.0, 3.0)
        for ((i, b) in bassBeats.withIndex()) {
            val freq = MusicTheory.midiToFreq(root - 12 + bassSemis[i])
            val n = SynthGuitar.pluck(freq, sr, 0.7, 0.2)
            addTo(mix, n, (b * beatSamples).toInt(), 0.6f)
        }

        val chordFreqs = chord.map { MusicTheory.midiToFreq(it) }
        for (b in doubleArrayOf(0.5, 1.5, 2.5, 3.5)) {
            for (f in chordFreqs) {
                val n = SynthPiano.note(f, sr, 0.25, 0.75f)
                addTo(mix, n, (b * beatSamples).toInt(), 0.32f)
            }
        }

        val hookDegs = intArrayOf(5, 3, 5, 7, 5, 3)
        for ((i, d) in hookDegs.withIndex()) {
            val midi = scale[(baseIdx + d).coerceIn(0, scale.lastIndex)]
            val n = SynthPiano.note(MusicTheory.midiToFreq(midi), sr, 0.3, 0.6f)
            addTo(mix, n, ((1.0 + i * 0.35) * beatSamples).toInt(), 0.45f)
        }
    }

    private fun reggaeSkank(
        mix: FloatArray, beatSamples: Int, sr: Int,
        root: Int, chord: IntArray, scale: List<Int>, baseIdx: Int, rng: Random
    ) {
        val bassBeats = doubleArrayOf(0.0, 1.5, 2.0, 3.5)
        for ((i, b) in bassBeats.withIndex()) {
            val semi = if (i % 2 == 0) 0 else 5
            val freq = MusicTheory.midiToFreq(root - 12 + semi)
            val n = SynthGuitar.pluck(freq, sr, 0.8, 0.25)
            addTo(mix, n, (b * beatSamples).toInt(), 0.62f)
        }

        val chordFreqs = chord.map { MusicTheory.midiToFreq(it) } + MusicTheory.midiToFreq(chord[0] - 12)
        for (b in doubleArrayOf(1.0, 3.0)) {
            for (f in chordFreqs) {
                val n = SynthGuitar.pluck(f, sr, 0.35, 0.35)
                addTo(mix, n, (b * beatSamples).toInt(), 0.42f)
            }
        }
        for (b in doubleArrayOf(1.25, 3.25)) {
            for (f in chordFreqs) {
                val n = SynthPiano.note(f, sr, 0.15, 0.6f)
                addTo(mix, n, (b * beatSamples).toInt(), 0.28f)
            }
        }

        val melDegs = intArrayOf(4, 5, 4, 2, 0)
        for ((i, d) in melDegs.withIndex()) {
            val midi = scale[(baseIdx + d).coerceIn(0, scale.lastIndex)]
            val n = SynthPiano.note(MusicTheory.midiToFreq(midi), sr, 0.35, 0.65f)
            addTo(mix, n, ((1.5 + i * 0.5) * beatSamples).toInt(), 0.42f)
        }
    }

    private fun pianoHookPop(mix: FloatArray, beatSamples: Int, sr: Int, scale: List<Int>, baseIdx: Int, rng: Random) {
        val degrees = intArrayOf(0, 2, 4, 2, 4, 5, 4)
        val beats = doubleArrayOf(0.0, 0.5, 1.0, 1.5, 2.0, 2.5, 3.0)
        for ((i, b) in beats.withIndex()) {
            val midi = scale[(baseIdx + degrees[i] + rng.nextInt(-1, 2)).coerceIn(0, scale.lastIndex)]
            val n = SynthPiano.note(MusicTheory.midiToFreq(midi), sr, 0.55, 0.75f)
            addTo(mix, n, (b * beatSamples).toInt(), 0.55f)
        }
    }

    private fun guitarAnthem(mix: FloatArray, beatSamples: Int, sr: Int, chord: IntArray, scale: List<Int>, baseIdx: Int, rng: Random) {
        val chordFreqs = chord.map { MusicTheory.midiToFreq(it) } + MusicTheory.midiToFreq(chord[0] - 12)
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

    private fun afrobeatsGroove(mix: FloatArray, beatSamples: Int, sr: Int, chord: IntArray, scale: List<Int>, baseIdx: Int, rng: Random) {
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

    private fun emotionalBallad(mix: FloatArray, beatSamples: Int, sr: Int, chord: IntArray, scale: List<Int>, baseIdx: Int, rng: Random) {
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

    private fun gospelRun(mix: FloatArray, beatSamples: Int, sr: Int, chord: IntArray, scale: List<Int>, baseIdx: Int, rng: Random) {
        val rich = chord.map { MusicTheory.midiToFreq(it) } + chord.map { MusicTheory.midiToFreq(it + 12) }
        for (f in rich) addTo(mix, SynthPiano.note(f, sr, 2.2, 0.5f), 0, 0.25f)
        for (i in 0 until 6) {
            val midi = scale[(baseIdx + i + 2).coerceIn(0, scale.lastIndex)]
            val n = SynthPiano.note(MusicTheory.midiToFreq(midi), sr, 0.25, 0.65f)
            addTo(mix, n, ((3.5 + i * 0.2) * beatSamples).toInt(), 0.55f)
        }
    }

    private fun loFiKeys(mix: FloatArray, beatSamples: Int, sr: Int, chord: IntArray, scale: List<Int>, baseIdx: Int, rng: Random) {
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
