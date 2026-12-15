package com.clinton18rotich.kabeat

import java.io.File
import kotlin.math.roundToInt
import kotlin.random.Random

object IntroComposer {

    // Scale degree helpers for Em / G major (same key as Vybz "Hi")
    // MIDI references (C4 = 60)
    private const val E4 = 64
    private const val G4 = 67
    private const val Fsh4 = 66
    private const val A4 = 69
    private const val D4 = 62
    private const val B4 = 71
    private const val E3 = 52
    private const val G3 = 55
    private const val Fsh3 = 54
    private const val A3 = 57
    private const val D3 = 50
    private const val G2 = 43
    private const val E2 = 40
    private const val D2 = 38
    private const val C3 = 48

    /**
     * Smart AI Hi Intro Generator.
     * Randomly produces a new variation of the Vybz Kartel "Hi" intro every click.
     * Skeleton: Em -> D -> G -> C, 2 bars at given BPM, melody centered on E4/G4/F#4/A4/D4,
     * bass centered on G2/F#3/G3/A2/C3.
     */
    fun generateSmartHiIntro(
        file: File,
        bpm: Int,
        seed: Long = System.nanoTime()
    ): Boolean {
        return try {
            val sr = WavUtils.SAMPLE_RATE
            val beatSamples = (60.0 / bpm * sr).toInt()
            val total = beatSamples * 8 // 2 bars
            val mix = FloatArray(total)
            val rng = Random(seed)

            // Choose one of 4 rhythm feels for the melody
            val feel = rng.nextInt(4)
            // Chord voicing variant
            val voicing = rng.nextInt(4)

            // Melody generator: 8–10 notes across 2 bars
            generateHiMelody(mix, beatSamples, sr, rng, feel)

            // Chord + bass layer
            generateHiHarmony(mix, beatSamples, sr, rng, voicing)

            // Occasional sparkle/pickup note
            if (rng.nextFloat() < 0.4f) {
                val sparkMidi = listOf(B4, E4 + 12, G4 + 12).random(rng)
                val note = SynthPiano.note(MusicTheory.midiToFreq(sparkMidi), sr, 0.25, 0.5f)
                addTo(mix, note, (rng.nextDouble(1.5, 3.0) * beatSamples).toInt(), 0.25f)
            }

            WavUtils.writeWav(file, toShort(mix))
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun generateHiMelody(
        mix: FloatArray, beatSamples: Int, sr: Int, rng: Random, feel: Int
    ) {
        // Em -> D -> G -> C bass cycle with melody built on the known "Hi" note set
        val eMinorNotes = intArrayOf(E4, G4, B4, E4 + 12)
        val dMajorNotes = intArrayOf(Fsh4, A4, D4, A4 + 12)
        val gMajorNotes = intArrayOf(G4, B4, D4 + 12, G4)
        val cMajorNotes = intArrayOf(E4, G4, C3 + 24, E4 + 12)

        val bars = listOf(eMinorNotes, dMajorNotes, gMajorNotes, cMajorNotes)

        // Timing template per "feel" (beats within 2-bar = 8 beats)
        val beatPositions: List<Double> = when (feel) {
            0 -> listOf(0.0, 0.5, 1.0, 1.5, 2.0, 2.5, 3.0, 3.5, 4.0, 4.5, 5.0, 5.5, 6.0, 6.5, 7.0, 7.5) // full 8ths
            1 -> listOf(0.0, 0.75, 1.5, 2.0, 2.75, 3.5, 4.0, 4.75, 5.5, 6.0, 6.75, 7.5) // syncopated
            2 -> listOf(0.0, 1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0) // straight quarters
            else -> listOf(0.0, 0.5, 1.0, 1.5, 2.0, 3.0, 3.5, 4.0, 4.5, 5.0, 5.5, 6.0, 7.0) // mixed
        }

        for (b in beatPositions) {
            val barIdx = ((b / 2.0).toInt()).coerceIn(0, 3) // each chord = 2 beats
            val pool = bars[barIdx]
            // Choose melody note — mostly G4/E4 like the hum
            val midi = when (rng.nextInt(10)) {
                0, 1, 2 -> G4
                3, 4 -> E4
                5 -> Fsh4
                6 -> A4
                7 -> D4
                8 -> pool.random(rng)
                else -> B4
            }
            val durBeats = when {
                b % 1.0 == 0.0 -> 0.9
                else -> 0.4
            }
            val vel = if (b % 1.0 == 0.0) 0.8f else 0.6f
            val note = SynthPiano.note(MusicTheory.midiToFreq(midi), sr, durBeats, vel)
            addTo(mix, note, (b * beatSamples).toInt(), 0.6f)
        }
    }

    private fun generateHiHarmony(
        mix: FloatArray, beatSamples: Int, sr: Int, rng: Random, voicing: Int
    ) {
        // 4 chords, 2 beats each = 8 beats total
        // Em, D, G, C
        val chords = listOf(
            Triple(intArrayOf(E3 + 12, G3 + 12, B4), G2, 0),          // Em
            Triple(intArrayOf(Fsh3 + 12, A3 + 12, D4 + 12), D2, 1),   // D
            Triple(intArrayOf(G3 + 12, B4, D4 + 12), G2, 2),          // G
            Triple(intArrayOf(C3 + 12, E4, G4), C3, 3)                // C
        )

        for ((i, chord) in chords.withIndex()) {
            val onsetBeats = i * 2.0
            val (chordMidis, bassMidi, _) = chord

            // Bass note
            val bassNote = SynthPiano.note(MusicTheory.midiToFreq(bassMidi), sr, 1.8, 0.65f)
            addTo(mix, bassNote, (onsetBeats * beatSamples).toInt(), 0.5f)

            // Chord voicing variant
            val chosen = when (voicing) {
                0 -> chordMidis.toList()
                1 -> listOf(chordMidis[0], chordMidis[2])
                2 -> chordMidis.toList() + (chordMidis[0] + 12)
                else -> listOf(chordMidis[1], chordMidis[2])
            }

            // Place chord notes on beat 1 of each chord (soft sustain)
            for (m in chosen) {
                val n = SynthPiano.note(MusicTheory.midiToFreq(m), sr, 1.8, 0.45f)
                addTo(mix, n, (onsetBeats * beatSamples).toInt(), 0.28f)
            }
        }
    }

    /**
     * General random intro generator (all other templates keep working).
     */
    private val templates = listOf(
        "Vybz Hi Piano Intro", "Vybz Hi Piano Intro", "Vybz Hi Piano Intro",
        "Jamaican Hi Drop", "Dancehall Riddim", "Reggae Skank",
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
            val rng = Random(seed)
            val template = templates[rng.nextInt(templates.size)]
            if (template == "Vybz Hi Piano Intro") {
                return generateSmartHiIntro(file, bpm, seed)
            }

            val sr = WavUtils.SAMPLE_RATE
            val beatSamples = (60.0 / bpm * sr).toInt()
            val total = beatSamples * 8
            val mix = FloatArray(total)

            val root = MusicTheory.keyRoot(key)
            val scale = MusicTheory.scaleMidiNotes(key, octaves = 4)
            val minor = MusicTheory.isMinorKey(key)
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

    // ===== OTHER TEMPLATES (kept) =====

    private fun jamaicanHiDrop(mix: FloatArray, beatSamples: Int, sr: Int, root: Int, chord: IntArray, rng: Random) {
        val hiFreq = MusicTheory.midiToFreq(root + 24)
        val hi1 = SynthPiano.note(hiFreq, sr, 0.15, 0.85f)
        addTo(mix, hi1, 0, 0.75f)
        addTo(mix, hi1, (0.25 * beatSamples).toInt(), 0.35f)
        addTo(mix, hi1, (0.50 * beatSamples).toInt(), 0.18f)
        val chordFreqs = chord.map { MusicTheory.midiToFreq(it) }
        for (b in doubleArrayOf(1.5, 3.0)) for (f in chordFreqs)
            addTo(mix, SynthPiano.note(f, sr, 0.35, 0.75f), (b * beatSamples).toInt(), 0.4f)
        val bassPattern = doubleArrayOf(0.5, 1.0, 2.0, 3.5); val bassSemis = intArrayOf(0, 3, 7, 0)
        for ((i, b) in bassPattern.withIndex())
            addTo(mix, SynthGuitar.pluck(MusicTheory.midiToFreq(root - 12 + bassSemis[i]), sr, 0.55, 0.25),
                (b * beatSamples).toInt(), 0.65f)
    }

    private fun dancehallRiddim(mix: FloatArray, beatSamples: Int, sr: Int, root: Int, chord: IntArray, scale: List<Int>, baseIdx: Int, rng: Random) {
        val bassSemis = intArrayOf(0, 0, 7, 5, 3, 0); val bassBeats = doubleArrayOf(0.0, 0.5, 1.0, 1.5, 2.0, 3.0)
        for ((i, b) in bassBeats.withIndex())
            addTo(mix, SynthGuitar.pluck(MusicTheory.midiToFreq(root - 12 + bassSemis[i]), sr, 0.7, 0.2),
                (b * beatSamples).toInt(), 0.6f)
        val chordFreqs = chord.map { MusicTheory.midiToFreq(it) }
        for (b in doubleArrayOf(0.5, 1.5, 2.5, 3.5)) for (f in chordFreqs)
            addTo(mix, SynthPiano.note(f, sr, 0.25, 0.75f), (b * beatSamples).toInt(), 0.32f)
        val hookDegs = intArrayOf(5, 3, 5, 7, 5, 3)
        for ((i, d) in hookDegs.withIndex()) {
            val midi = scale[(baseIdx + d).coerceIn(0, scale.lastIndex)]
            addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(midi), sr, 0.3, 0.6f), ((1.0 + i * 0.35) * beatSamples).toInt(), 0.45f)
        }
    }

    private fun reggaeSkank(mix: FloatArray, beatSamples: Int, sr: Int, root: Int, chord: IntArray, scale: List<Int>, baseIdx: Int, rng: Random) {
        val bassBeats = doubleArrayOf(0.0, 1.5, 2.0, 3.5)
        for ((i, b) in bassBeats.withIndex()) {
            val semi = if (i % 2 == 0) 0 else 5
            addTo(mix, SynthGuitar.pluck(MusicTheory.midiToFreq(root - 12 + semi), sr, 0.8, 0.25), (b * beatSamples).toInt(), 0.62f)
        }
        val chordFreqs = chord.map { MusicTheory.midiToFreq(it) } + MusicTheory.midiToFreq(chord[0] - 12)
        for (b in doubleArrayOf(1.0, 3.0)) for (f in chordFreqs)
            addTo(mix, SynthGuitar.pluck(f, sr, 0.35, 0.35), (b * beatSamples).toInt(), 0.42f)
        val melDegs = intArrayOf(4, 5, 4, 2, 0)
        for ((i, d) in melDegs.withIndex()) {
            val midi = scale[(baseIdx + d).coerceIn(0, scale.lastIndex)]
            addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(midi), sr, 0.35, 0.65f), ((1.5 + i * 0.5) * beatSamples).toInt(), 0.42f)
        }
    }

    private fun pianoHookPop(mix: FloatArray, beatSamples: Int, sr: Int, scale: List<Int>, baseIdx: Int, rng: Random) {
        val degrees = intArrayOf(0, 2, 4, 2, 4, 5, 4); val beats = doubleArrayOf(0.0, 0.5, 1.0, 1.5, 2.0, 2.5, 3.0)
        for ((i, b) in beats.withIndex()) {
            val midi = scale[(baseIdx + degrees[i] + rng.nextInt(-1, 2)).coerceIn(0, scale.lastIndex)]
            addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(midi), sr, 0.55, 0.75f), (b * beatSamples).toInt(), 0.55f)
        }
    }

    private fun guitarAnthem(mix: FloatArray, beatSamples: Int, sr: Int, chord: IntArray, scale: List<Int>, baseIdx: Int, rng: Random) {
        val chordFreqs = chord.map { MusicTheory.midiToFreq(it) } + MusicTheory.midiToFreq(chord[0] - 12)
        for (b in doubleArrayOf(0.0, 1.0, 2.0, 3.0))
            addTo(mix, SynthGuitar.strumChord(chordFreqs.toDoubleArray(), sr, 1.1, true), (b * beatSamples).toInt(), 0.55f)
        val riffDegrees = intArrayOf(4, 5, 4, 2)
        for ((i, d) in riffDegrees.withIndex()) {
            val midi = scale[(baseIdx + d).coerceIn(0, scale.lastIndex)]
            addTo(mix, SynthGuitar.pluck(MusicTheory.midiToFreq(midi), sr, 0.5, 0.55), ((1.5 + i * 0.5) * beatSamples).toInt(), 0.5f)
        }
    }

    private fun afrobeatsGroove(mix: FloatArray, beatSamples: Int, sr: Int, chord: IntArray, scale: List<Int>, baseIdx: Int, rng: Random) {
        for (b in doubleArrayOf(0.0, 0.75, 1.5, 2.25, 3.0)) for (m in chord)
            addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(m), sr, 0.5, 0.6f), (b * beatSamples).toInt(), 0.32f)
        val riffDegrees = intArrayOf(7, 5, 4, 2, 4)
        for ((i, d) in riffDegrees.withIndex()) {
            val midi = scale[(baseIdx + d).coerceIn(0, scale.lastIndex)]
            addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(midi), sr, 0.35, 0.65f), ((1.0 + i * 0.4) * beatSamples).toInt(), 0.55f)
        }
    }

    private fun emotionalBallad(mix: FloatArray, beatSamples: Int, sr: Int, chord: IntArray, scale: List<Int>, baseIdx: Int, rng: Random) {
        val arp = intArrayOf(0, 1, 2, 1, 0, 2, 1, 2)
        for ((i, deg) in arp.withIndex()) {
            val m = chord[deg % chord.size]
            addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(m), sr, 0.9, 0.55f), ((i * 0.5) * beatSamples).toInt(), 0.35f)
        }
        for ((i, d) in intArrayOf(7, 5, 4, 5, 4).withIndex()) {
            val midi = scale[(baseIdx + d).coerceIn(0, scale.lastIndex)]
            addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(midi), sr, 1.0, 0.7f), ((1.0 + i * 0.75) * beatSamples).toInt(), 0.55f)
        }
    }

    private fun gospelRun(mix: FloatArray, beatSamples: Int, sr: Int, chord: IntArray, scale: List<Int>, baseIdx: Int, rng: Random) {
        val rich = chord.map { MusicTheory.midiToFreq(it) } + chord.map { MusicTheory.midiToFreq(it + 12) }
        for (f in rich) addTo(mix, SynthPiano.note(f, sr, 2.2, 0.5f), 0, 0.25f)
        for (i in 0 until 6) {
            val midi = scale[(baseIdx + i + 2).coerceIn(0, scale.lastIndex)]
            addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(midi), sr, 0.25, 0.65f), ((3.5 + i * 0.2) * beatSamples).toInt(), 0.55f)
        }
    }

    private fun loFiKeys(mix: FloatArray, beatSamples: Int, sr: Int, chord: IntArray, scale: List<Int>, baseIdx: Int, rng: Random) {
        for (b in doubleArrayOf(0.0, 2.0)) for (m in chord)
            addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(m), sr, 2.0, 0.45f), (b * beatSamples).toInt(), 0.3f)
        for ((i, d) in intArrayOf(4, 2, 0, 2).withIndex()) {
            val midi = scale[(baseIdx + d + 2).coerceIn(0, scale.lastIndex)]
            addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(midi), sr, 0.8, 0.5f), ((1.0 + i * 0.6) * beatSamples).toInt(), 0.5f)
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
