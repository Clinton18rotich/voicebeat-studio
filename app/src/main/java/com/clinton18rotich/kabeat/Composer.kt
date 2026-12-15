package com.clinton18rotich.kabeat

import java.io.File

object Composer {

    fun generate(
        file: File,
        key: String,
        style: String,
        progression: String,
        bpm: Int,
        bars: Int,
        withMelody: Boolean
    ): Boolean {
        return try {
            val sr = WavUtils.SAMPLE_RATE
            val result: ShortArray = when (style) {
                "Guitar — Strum" -> SynthGuitar.generate(key, progression, bpm, bars, "Strum")
                "Guitar — Fingerpick" -> SynthGuitar.generate(key, progression, bpm, bars, "Fingerpick")
                "Piano — Afrobeats" -> SynthPiano.generate(key, progression, bpm, bars, "Afrobeats")
                "Piano — Gospel" -> SynthPiano.generate(key, progression, bpm, bars, "Gospel")
                "Piano — Emotional" -> SynthPiano.generate(key, progression, bpm, bars, "Emotional")
                "Piano — Pop" -> SynthPiano.generate(key, progression, bpm, bars, "Pop")
                "Guitar + Piano" -> {
                    val g = SynthGuitar.generate(key, progression, bpm, bars, "Strum")
                    val p = SynthPiano.generate(key, progression, bpm, bars, "Pop")
                    WavUtils.mixTracks(listOf(g, p), maxOf(g.size, p.size))
                }
                else -> SynthPiano.generate(key, progression, bpm, bars, "Afrobeats")
            }
            val final = if (withMelody) {
                val mel = SynthPiano.generateMelody(key, progression, bpm, bars, "Normal")
                WavUtils.mixTracks(listOf(result, mel), maxOf(result.size, mel.size))
            } else result
            WavUtils.writeWav(file, final)
            true
        } catch (_: Exception) {
            false
        }
    }
}
