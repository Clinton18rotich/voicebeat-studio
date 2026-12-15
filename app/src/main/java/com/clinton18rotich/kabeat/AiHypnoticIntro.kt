package com.clinton18rotich.kabeat

import java.io.File
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * AI composer for hypnotic "Hi-style" intros.
 * Follows the musical format of Vybz Kartel's "Hi" intro but generates fresh note sequences.
 *
 * Rules:
 *  - 4 to 6 note motif, centered on G4 or E4 (tonal center of the Em/G scale)
 *  - Stepwise / 3rd-based motion only (no wild leaps)
 *  - Descending resolution to G4 / E4 / D4 at end of phrase
 *  - Motif repeated with slight variation for hypnotic effect
 *  - Em -> D -> G -> C bass cycle
 *  - Optional swing feel on off-beats
 */
object AiHypnoticIntro {

    // MIDI constants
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

    // Safe pool of notes in G major / E minor scale that sound good together
    private val safePool = intArrayOf(E4, Fsh4, G4, A4, B4, D4)

    fun generate(file: File, bpm: Int, seed: Long): Boolean {
        return try {
            val sr = WavUtils.SAMPLE_RATE
            val beatSamples = (60.0 / bpm * sr).toInt()
            val total = beatSamples * 8   // 2 bars
            val mix = FloatArray(total)
            val rng = Random(seed)

            // 1. Choose tonal center for this variation
            val center = if (rng.nextBoolean()) G4 else E4

            // 2. Compose a 5-note motif using stepwise / 3rd motion from the center
            val motif = buildMotif(center, rng)

            // 3. Phrase A: motif as composed (beats 0..4)
            val swing = rng.nextBoolean()
            placePhrase(mix, beatSamples, sr, motif, startBeats = 0.0, swing = swing, rng = rng)

            // 4. Phrase B: same motif with slight variation + resolution (beats 4..8)
            val varied = varyMotif(motif, rng)
            placePhrase(mix, beatSamples, sr, varied, startBeats = 4.0, swing = swing, rng = rng)

            // 5. Bass cycle (hypnotic pulse)
            for (i in 0 until 4) {
                val note = SynthPiano.note(MusicTheory.midiToFreq(bassCycle[i]), sr, 1.8, 0.55f)
                addTo(mix, note, ((i * 2.0) * beatSamples).toInt(), 0.5f)
            }

            // 6. Soft pad underneath
            val chords = listOf(
                intArrayOf(E3 + 12, G3 + 12, B4),
                intArrayOf(Fsh3 + 12, A3 + 12, D4 + 12),
                intArrayOf(G3 + 12, B4, D4 + 12),
                intArrayOf(C3 + 12, E4, G4)
            )
            for (i in 0 until 4) {
                for (m in chords[i]) {
                    val n = SynthPiano.note(MusicTheory.midiToFreq(m), sr, 1.8, 0.4f)
                    addTo(mix, n, ((i * 2.0) * beatSamples).toInt(), 0.22f)
                }
            }

            // 7. Optional subtle sparkle at the very end
            if (rng.nextFloat() < 0.5f) {
                val spark = listOf<Int>(B4 + 12, E4 + 12, G4 + 12).random(rng)
                val s = SynthPiano.note(MusicTheory.midiToFreq(spark), sr, 0.2, 0.45f)
                addTo(mix, s, (7.5 * beatSamples).toInt(), 0.22f)
            }

            WavUtils.writeWav(file, toShort(mix))
            true
        } catch (_: Exception) { false }
    }

    /** Build a hypnotic 5-note motif using stepwise / 3rd-based motion. */
    private fun buildMotif(center: Int, rng: Random): IntArray {
        // Allowed intervals: -2, -1, 0, +1, +2 (2=semitone step, 1=minor 3rd, 2=major 2nd etc.)
        val intervals = intArrayOf(-2, -1, 1, 2)
        val notes = IntArray(5)
        notes[0] = center
        for (i in 1 until 5) {
            // Last note resolves down to center or D4
            if (i == 4) {
                notes[i] = if (rng.nextBoolean()) center else center - 5  // center or D4-ish
            } else {
                val iv = intervals[rng.nextInt(intervals.size)]
                val candidate = notes[i - 1] + iv
                // Keep within safe pool range
                notes[i] = snapToSafePool(candidate)
            }
        }
        return notes
    }

    private fun varyMotif(motif: IntArray, rng: Random): IntArray {
        val out = motif.copyOf()
        // Change 1 or 2 middle notes with small stepwise moves
        val changes = rng.nextInt(1, 3)
        for (c in 0 until changes) {
            val idx = 1 + rng.nextInt(3) // don't touch first or last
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
        motif: IntArray, startBeats: Double, swing: Boolean, rng: Random
    ) {
        var cursor = startBeats
        for (i in motif.indices) {
            val midi = motif[i]
            val durBeats = if (i == motif.lastIndex) 1.0 else 0.5
            val durAdj = if (swing && i % 2 == 0) durBeats * 0.72 else durBeats * 1.05
            val onset = (cursor * beatSamples).toInt()
            if (onset < mix.size) {
                val freq = MusicTheory.midiToFreq(midi)
                val vel = if (i == 0 || i == motif.lastIndex) 0.75f else 0.62f
                val n = SynthPiano.note(freq, sr, durAdj * 0.85, vel)
                addTo(mix, n, onset, 0.62f)
                // Bass octave below
                val bassMidi = when (midi) {
                    G4 -> G3; A4 -> A3; Fsh4 -> Fsh3; D4 -> D3; E4 -> E3; B4 -> G3
                    else -> midi - 12
                }
                val bn = SynthPiano.note(MusicTheory.midiToFreq(bassMidi), sr, durAdj * 1.1, vel * 0.8f)
                addTo(mix, bn, onset, 0.30f)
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
