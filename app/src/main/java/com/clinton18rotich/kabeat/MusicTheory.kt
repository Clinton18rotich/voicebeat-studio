package com.clinton18rotich.kabeat

object MusicTheory {

    // MIDI note numbers for root of each key (C4 = 60)
    private val rootMidi = mapOf(
        "C Major" to 60, "D Major" to 62, "E Major" to 64, "F Major" to 65,
        "G Major" to 67, "A Major" to 69, "B Major" to 71,
        "A Minor" to 57, "D Minor" to 62, "E Minor" to 64, "B Minor" to 71
    )

    private val isMinor = setOf("A Minor", "D Minor", "E Minor", "B Minor")

    private val majorScale = intArrayOf(0, 2, 4, 5, 7, 9, 11)
    private val minorScale = intArrayOf(0, 2, 3, 5, 7, 8, 10)

    // Diatonic chord degrees (semitones from root for each chord root)
    private val majorDegrees = intArrayOf(0, 2, 4, 5, 7, 9, 11)
    private val minorDegrees = intArrayOf(0, 2, 3, 5, 7, 8, 10)

    fun midiToFreq(midi: Int): Double = 440.0 * Math.pow(2.0, (midi - 69) / 12.0)

    fun keyRoot(key: String): Int = rootMidi[key] ?: 60

    fun keyScale(key: String): IntArray =
        if (key in isMinor) minorScale else majorScale

    fun isMinorKey(key: String): Boolean = key in isMinor

    fun scaleMidiNotes(key: String, octaves: Int = 3): List<Int> {
        val root = keyRoot(key)
        val scale = keyScale(key)
        val out = mutableListOf<Int>()
        for (o in 0 until octaves) {
            for (s in scale) out.add(root + o * 12 + s)
        }
        return out
    }

    /** Snap any frequency to nearest MIDI note in the key's scale */
    fun snapFreqToScale(freq: Double, key: String): Double {
        if (freq <= 0) return freq
        val midi = 69.0 + 12.0 * Math.log(freq / 440.0) / Math.log(2.0)
        val notes = scaleMidiNotes(key, octaves = 6)
        var best = notes[0].toDouble()
        var bestDist = Double.MAX_VALUE
        for (n in notes) {
            val d = Math.abs(midi - n)
            if (d < bestDist) { bestDist = d; best = n.toDouble() }
        }
        return midiToFreq(best.toInt())
    }

    /** Returns chord roots (as MIDI notes) for a progression in a key */
    fun progressionChordRoots(key: String, progression: String, bars: Int): List<Int> {
        val root = keyRoot(key)
        val minor = isMinorKey(key)
        val deg = if (minor) minorDegrees else majorDegrees

        val roman = when (progression) {
            "Emotional" -> listOf(5, 3, 0, 4)   // vi IV I V
            "Afrobeats" -> listOf(0, 6, 5, 6)   // i VII VI VII
            "Gospel"    -> listOf(0, 3, 0, 4)   // I IV I V
            "Blues"     -> listOf(0, 0, 3, 3, 0, 0, 4, 4, 0, 0, 3, 4)
            else        -> listOf(0, 4, 5, 3)   // Pop: I V vi IV
        }
        return (0 until bars).map { bar ->
            val r = roman[bar % roman.size]
            root + deg[r.coerceIn(0, deg.size - 1)]
        }
    }

    /** Build a 3-note triad (root, third, fifth) for a chord root in the key */
    fun chordNotes(chordRootMidi: Int, minorKey: Boolean, isMinorChord: Boolean): IntArray {
        val scale = if (isMinorChord) minorScale else majorScale
        return intArrayOf(
            chordRootMidi,
            chordRootMidi + scale[2],
            chordRootMidi + scale[4]
        )
    }
}
