package com.clinton18rotich.kabeat

import java.io.File
import kotlin.math.roundToInt
import kotlin.random.Random

object AiHypnoticIntro {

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
    private const val A2 = 45
    private const val C3 = 48

    private val bassCycle = intArrayOf(G2, D3, G3, A2)
    private val safePool = intArrayOf(E4, Fsh4, G4, A4, B4, D4)

    fun generate(file: File, bpm: Int, seed: Long): Boolean {
        return try {
            val sr = WavUtils.SAMPLE_RATE
            val beatSamples = (60.0 / bpm * sr).toInt()
            val total = beatSamples * 8
            val mix = FloatArray(total)
            val rng = Random(seed)

            val center = if (rng.nextBoolean()) G4 else E4
            val motif = buildMotif(center, rng)
            val swing = rng.nextBoolean()
            placePhrase(mix, beatSamples, sr, motif, 0.0, swing)
            val varied = varyMotif(motif, rng)
            placePhrase(mix, beatSamples, sr, varied, 4.0, swing)

            for (i in 0 until 4)
                addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(bassCycle[i]), sr, 1.8, 0.55f), ((i * 2.0) * beatSamples).toInt(), 0.5f)

            val chords = listOf(
                intArrayOf(E3 + 12, G3 + 12, B4),
                intArrayOf(Fsh3 + 12, A3 + 12, D4 + 12),
                intArrayOf(G3 + 12, B4, D4 + 12),
                intArrayOf(C3 + 12, E4, G4)
            )
            for (i in 0 until 4) for (m in chords[i])
                addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(m), sr, 1.8, 0.4f), ((i * 2.0) * beatSamples).toInt(), 0.22f)

            if (rng.nextFloat() < 0.5f) {
                val sparkList: List<Int> = listOf(B4 + 12, E4 + 12, G4 + 12)
                val spark = sparkList[rng.nextInt(sparkList.size)]
                addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(spark), sr, 0.2, 0.45f), (7.5 * beatSamples).toInt(), 0.22f)
            }

            WavUtils.writeWav(file, toShort(mix))
            true
        } catch (_: Exception) { false }
    }

    private fun buildMotif(center: Int, rng: Random): IntArray {
        val intervals = intArrayOf(-2, -1, 1, 2)
        val notes = IntArray(5)
        notes[0] = center
        for (i in 1 until 5) {
            if (i == 4) {
                notes[i] = if (rng.nextBoolean()) center else snapToSafePool(center - 5)
            } else {
                val iv = intervals[rng.nextInt(intervals.size)]
                notes[i] = snapToSafePool(notes[i - 1] + iv)
            }
        }
        return notes
    }

    private fun varyMotif(motif: IntArray, rng: Random): IntArray {
        val out = motif.copyOf()
        val changes = rng.nextInt(1, 3)
        for (c in 0 until changes) {
            val idx = 1 + rng.nextInt(3)
            val shift = if (rng.nextBoolean()) 2 else -2
            out[idx] = snapToSafePool(out[idx] + shift)
        }
        return out
    }

    private fun snapToSafePool(midi: Int): Int {
        var best = safePool[0]
        var bestDist = Int.MAX_VALUE
        for (n in safePool) {
            val d = kotlin.math.abs(n - midi)
            if (d < bestDist) { bestDist = d; best = n }
        }
        return best
    }

    private fun placePhrase(
        mix: FloatArray, beatSamples: Int, sr: Int,
        motif: IntArray, startBeats: Double, swing: Boolean
    ) {
        var cursor = startBeats
        for (i in motif.indices) {
            val midi = motif[i]
            val durBeats = if (i == motif.lastIndex) 1.0 else 0.5
            val durAdj = if (swing && i % 2 == 0) durBeats * 0.72 else durBeats * 1.05
            val onset = (cursor * beatSamples).toInt()
            if (onset < mix.size) {
                val vel = if (i == 0 || i == motif.lastIndex) 0.75f else 0.62f
                addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(midi), sr, durAdj * 0.85, vel), onset, 0.62f)
                val bassMidi = when (midi) {
                    G4 -> G3; A4 -> A3; Fsh4 -> Fsh3; D4 -> D3; E4 -> E3; B4 -> G3; else -> midi - 12
                }
                addTo(mix, SynthPiano.note(MusicTheory.midiToFreq(bassMidi), sr, durAdj * 1.1, vel * 0.8f), onset, 0.30f)
            }
            cursor += durAdj
        }
    }

    private fun addTo(mix: FloatArray, note: ShortArray, onset: Int, gain: Float) {
        for (i in note.indices) { val pos = onset + i; if (pos >= mix.size) break; mix[pos] += note[i] / 32767f * gain }
    }

    private fun toShort(buf: FloatArray): ShortArray =
        ShortArray(buf.size) { (buf[it].coerceIn(-1f, 1f) * 32767f).roundToInt().toShort() }
}
