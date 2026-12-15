package com.clinton18rotich.kabeat

import java.io.File
import kotlin.math.roundToInt
import kotlin.random.Random

object IntroComposer {

    private const val E4 = 64
    private const val Fsh4 = 66
    private const val G4 = 67
    private const val A4 = 69
    private const val B4 = 71
    private const val D4 = 62
    private const val E3 = 52
    private const val G3 = 55
    private const val Fsh3 = 54
    private const val A3 = 57
    private const val D3 = 50
    private const val G2 = 43
    private const val C3 = 48
    private const val A2 = 45

    private val hiPhrase1 = listOf(
        Triple(E4, 0.5, 0.75f), Triple(G4, 0.5, 0.70f),
        Triple(Fsh4, 0.25, 0.65f), Triple(Fsh4, 0.25, 0.65f),
        Triple(A4, 0.5, 0.75f), Triple(A4, 0.5, 0.70f),
        Triple(G4, 0.5, 0.70f), Triple(G4, 0.5, 0.70f),
        Triple(D4, 1.0, 0.80f)
    )
    private val hiPhrase2 = listOf(
        Triple(E4, 0.5, 0.75f), Triple(G4, 0.5, 0.70f),
        Triple(E4, 0.5, 0.70f), Triple(G4, 0.5, 0.70f),
        Triple(E4, 0.5, 0.70f), Triple(G3, 0.5, 0.65f),
        Triple(A3, 0.5, 0.65f), Triple(G4, 0.5, 0.70f),
        Triple(E4, 1.0, 0.80f)
    )
    private val hiBassCycle = intArrayOf(G2, D3, G3, A2)

    private val templates = listOf(
        "AI Hypnotic Intro", "AI Hypnotic Intro", "AI Hypnotic Intro",
        "Vybz Hi Piano Intro", "Vybz Hi Piano Intro",
        "Jamaican Hi Drop", "Dancehall Riddim", "Reggae Skank",
        "Piano Hook (Pop)", "Guitar Anthem", "Afrobeats Groove",
        "Emotional Ballad", "Gospel Run", "Lo-Fi Keys"
    )

    fun generateIntro(
        file: File, key: String, style: String, bpm: Int, seed: Long = System.nanoTime()
    ): Boolean {
        return try {
            val rng = Random(seed)
            val template = templates[rng.nextInt(templates.size)]
            when (template) {
                "AI Hypnotic Intro" -> return AiHypnoticIntro.generate(file, bpm, seed)
                "Vybz Hi Piano Intro" -> return generateSmartHiIntro(file, bpm, seed)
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
                val pad = SynthPiano.note(MusicTheory.midiToFreq(m), sr, 2.4, 0.4f)
                addTo(mix, pad, ((1.5 + i * 0.1) * beatSamples).toInt(), 0.26f)
            }
            addTo(mix, SynthGuitar.pluck(MusicTheory.midiToFreq(root - 12), sr, 1.4, 0.3), 0, 0.5f)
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
        } catch (_: Exception) { false }
    }

    private fun generateSmartHiIntro(file: File, bpm: Int, seed: Long): Boolean {
        return try {
            val sr = WavUtils.SAMPLE_RATE
            val beatSamples = (60.0 / bpm * sr).toInt()
            val total = beatSamples * 8
            val mix = FloatArray(total)
            val rng = Random(seed)
            val swing = rng.nextBoolean()
            val octaveDoubling = rng.nextFloat() < 0.6f
            val graceNote = rng.nextFloat() < 0.5f
            val chordVoicing = rng.nextInt(3)
            val startingPhrase = if (rng.nextFloat() < 0.5f) hiPhrase1 else hiPhrase2
            placeHiPhrase(mix, beatSamples, sr, startingPhrase, rng, swing, octaveDoubling, graceNote, 0.0)
            val secondPhrase = if (startingPhrase === hiPhrase1) hiPhrase2 else hiPhrase1
            placeHiPhrase(mix, beatSamples, sr, secondPhrase, rng, swing, octaveDoubling, graceNote, 4.0)
            for (i in 0 until 4) addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(hiBassCycle[i]), sr, 1.8, 0.55f), ((i * 2.0) * beatSamples).toInt(), 0.5f)
            val chords = listOf(
                intArrayOf(E3 + 12, G3 + 12, B4),
                intArrayOf(Fsh3 + 12, A3 + 12, D4 + 12),
                intArrayOf(G3 + 12, B4, D4 + 12),
                intArrayOf(C3 + 12, E4, G4)
            )
            for (i in 0 until 4) {
                val picked: List<Int> = when (chordVoicing) {
                    0 -> chords[i].take(2)
                    1 -> chords[i].take(3)
                    else -> chords[i].take(3) + listOf(chords[i][0] + 12)
                }
                for (m in picked) addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(m), sr, 1.8, 0.4f), ((i * 2.0) * beatSamples).toInt(), 0.22f)
            }
            if (rng.nextFloat() < 0.4f) {
                val sparkList: List<Int> = listOf(B4 + 12, E4 + 12, G4 + 12)
                val spark = sparkList[rng.nextInt(sparkList.size)]
                addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(spark), sr, 0.2, 0.45f), (7.5 * beatSamples).toInt(), 0.25f)
            }
            WavUtils.writeWav(file, toShort(mix))
            true
        } catch (_: Exception) { false }
    }

    private fun placeHiPhrase(
        mix: FloatArray, beatSamples: Int, sr: Int,
        phrase: List<Triple<Int, Double, Float>>, rng: Random,
        swing: Boolean, octaveDoubling: Boolean, graceNote: Boolean,
        startOffsetBeats: Double
    ) {
        var cursor = startOffsetBeats
        for ((idx, entry) in phrase.withIndex()) {
            val (midi, durBeats, vel) = entry
            val adjustedDur = if (swing && idx % 2 == 0) durBeats * 0.75 else durBeats * 1.05
            val onset = (cursor * beatSamples).toInt()
            if (onset < mix.size) {
                addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(midi), sr, adjustedDur * 0.85, vel), onset, 0.65f)
                if (midi >= D4) {
                    val bassMidi = when (midi) {
                        G4 -> G3; A4 -> A3; Fsh4 -> Fsh3; D4 -> D3; E4 -> E3; else -> midi - 12
                    }
                    addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(bassMidi), sr, adjustedDur * 1.1, vel * 0.8f), onset, 0.32f)
                }
                if (octaveDoubling && rng.nextFloat() < 0.25f)
                    addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(midi + 12), sr, 0.3, vel * 0.6f), onset, 0.22f)
                if (graceNote && rng.nextFloat() < 0.25f && onset > 0) {
                    val nb = if (rng.nextBoolean()) midi - 2 else midi + 2
                    addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(nb), sr, 0.12, vel * 0.5f), onset - (beatSamples / 8), 0.22f)
                }
            }
            cursor += adjustedDur
        }
    }

    private fun jamaicanHiDrop(mix: FloatArray, beatSamples: Int, sr: Int, root: Int, chord: IntArray, rng: Random) {
        val hi1 = SynthPiano.note(MusicTheory.midiToFreq(root + 24), sr, 0.15, 0.85f)
        addTo(mix, hi1, 0, 0.75f); addTo(mix, hi1, (0.25 * beatSamples).toInt(), 0.35f); addTo(mix, hi1, (0.50 * beatSamples).toInt(), 0.18f)
        for (b in doubleArrayOf(1.5, 3.0)) for (f in chord.map { MusicTheory.midiToFreq(it) })
            addTo(mix, SynthPiano.note(f, sr, 0.35, 0.75f), (b * beatSamples).toInt(), 0.4f)
        val bp = doubleArrayOf(0.5, 1.0, 2.0, 3.5); val bs = intArrayOf(0, 3, 7, 0)
        for ((i, b) in bp.withIndex())
            addTo(mix, SynthGuitar.pluck(MusicTheory.midiToFreq(root - 12 + bs[i]), sr, 0.55, 0.25), (b * beatSamples).toInt(), 0.65f)
    }

    private fun dancehallRiddim(mix: FloatArray, beatSamples: Int, sr: Int, root: Int, chord: IntArray, scale: List<Int>, baseIdx: Int, rng: Random) {
        val bs = intArrayOf(0, 0, 7, 5, 3, 0); val bb = doubleArrayOf(0.0, 0.5, 1.0, 1.5, 2.0, 3.0)
        for ((i, b) in bb.withIndex())
            addTo(mix, SynthGuitar.pluck(MusicTheory.midiToFreq(root - 12 + bs[i]), sr, 0.7, 0.2), (b * beatSamples).toInt(), 0.6f)
        for (b in doubleArrayOf(0.5, 1.5, 2.5, 3.5)) for (f in chord.map { MusicTheory.midiToFreq(it) })
            addTo(mix, SynthPiano.note(f, sr, 0.25, 0.75f), (b * beatSamples).toInt(), 0.32f)
        for ((i, d) in intArrayOf(5, 3, 5, 7, 5, 3).withIndex()) {
            val midi = scale[(baseIdx + d).coerceIn(0, scale.lastIndex)]
            addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(midi), sr, 0.3, 0.6f), ((1.0 + i * 0.35) * beatSamples).toInt(), 0.45f)
        }
    }

    private fun reggaeSkank(mix: FloatArray, beatSamples: Int, sr: Int, root: Int, chord: IntArray, scale: List<Int>, baseIdx: Int, rng: Random) {
        val bb = doubleArrayOf(0.0, 1.5, 2.0, 3.5)
        for ((i, b) in bb.withIndex()) {
            val semi = if (i % 2 == 0) 0 else 5
            addTo(mix, SynthGuitar.pluck(MusicTheory.midiToFreq(root - 12 + semi), sr, 0.8, 0.25), (b * beatSamples).toInt(), 0.62f)
        }
        val cf = chord.map { MusicTheory.midiToFreq(it) } + MusicTheory.midiToFreq(chord[0] - 12)
        for (b in doubleArrayOf(1.0, 3.0)) for (f in cf)
            addTo(mix, SynthGuitar.pluck(f, sr, 0.35, 0.35), (b * beatSamples).toInt(), 0.42f)
        for ((i, d) in intArrayOf(4, 5, 4, 2, 0).withIndex()) {
            val midi = scale[(baseIdx + d).coerceIn(0, scale.lastIndex)]
            addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(midi), sr, 0.35, 0.65f), ((1.5 + i * 0.5) * beatSamples).toInt(), 0.42f)
        }
    }

    private fun pianoHookPop(mix: FloatArray, beatSamples: Int, sr: Int, scale: List<Int>, baseIdx: Int, rng: Random) {
        for ((i, b) in doubleArrayOf(0.0, 0.5, 1.0, 1.5, 2.0, 2.5, 3.0).withIndex()) {
            val midi = scale[(baseIdx + intArrayOf(0, 2, 4, 2, 4, 5, 4)[i] + rng.nextInt(-1, 2)).coerceIn(0, scale.lastIndex)]
            addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(midi), sr, 0.55, 0.75f), (b * beatSamples).toInt(), 0.55f)
        }
    }

    private fun guitarAnthem(mix: FloatArray, beatSamples: Int, sr: Int, chord: IntArray, scale: List<Int>, baseIdx: Int, rng: Random) {
        val cf = chord.map { MusicTheory.midiToFreq(it) } + MusicTheory.midiToFreq(chord[0] - 12)
        for (b in doubleArrayOf(0.0, 1.0, 2.0, 3.0))
            addTo(mix, SynthGuitar.strumChord(cf.toDoubleArray(), sr, 1.1, true), (b * beatSamples).toInt(), 0.55f)
        for ((i, d) in intArrayOf(4, 5, 4, 2).withIndex()) {
            val midi = scale[(baseIdx + d).coerceIn(0, scale.lastIndex)]
            addTo(mix, SynthGuitar.pluck(MusicTheory.midiToFreq(midi), sr, 0.5, 0.55), ((1.5 + i * 0.5) * beatSamples).toInt(), 0.5f)
        }
    }

    private fun afrobeatsGroove(mix: FloatArray, beatSamples: Int, sr: Int, chord: IntArray, scale: List<Int>, baseIdx: Int, rng: Random) {
        for (b in doubleArrayOf(0.0, 0.75, 1.5, 2.25, 3.0)) for (m in chord)
            addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(m), sr, 0.5, 0.6f), (b * beatSamples).toInt(), 0.32f)
        for ((i, d) in intArrayOf(7, 5, 4, 2, 4).withIndex()) {
            val midi = scale[(baseIdx + d).coerceIn(0, scale.lastIndex)]
            addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(midi), sr, 0.35, 0.65f), ((1.0 + i * 0.4) * beatSamples).toInt(), 0.55f)
        }
    }

    private fun emotionalBallad(mix: FloatArray, beatSamples: Int, sr: Int, chord: IntArray, scale: List<Int>, baseIdx: Int, rng: Random) {
        for ((i, deg) in intArrayOf(0, 1, 2, 1, 0, 2, 1, 2).withIndex())
            addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(chord[deg % chord.size]), sr, 0.9, 0.55f), ((i * 0.5) * beatSamples).toInt(), 0.35f)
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
