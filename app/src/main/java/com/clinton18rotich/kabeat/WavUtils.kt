package com.clinton18rotich.kabeat

import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

object WavUtils {

    const val SAMPLE_RATE = 44100
    const val BITS_PER_SAMPLE = 16
    const val CHANNELS = 1

    fun writeWav(file: File, samples: ShortArray, sampleRate: Int = SAMPLE_RATE) {
        val dataSize = samples.size * 2
        val totalSize = 36 + dataSize
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray())
        header.putInt(totalSize)
        header.put("WAVE".toByteArray())
        header.put("fmt ".toByteArray())
        header.putInt(16)
        header.putShort(1) // PCM
        header.putShort(CHANNELS.toShort())
        header.putInt(sampleRate)
        header.putInt(sampleRate * CHANNELS * (BITS_PER_SAMPLE / 8))
        header.putShort((CHANNELS * (BITS_PER_SAMPLE / 8)).toShort())
        header.putShort(BITS_PER_SAMPLE.toShort())
        header.put("data".toByteArray())
        header.putInt(dataSize)

        FileOutputStream(file).use { out ->
            out.write(header.array())
            val data = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
            for (s in samples) data.putShort(s)
            out.write(data.array())
        }
    }

    fun readWav(file: File): ShortArray? {
        if (!file.exists()) return null
        val bytes = file.readBytes()
        if (bytes.size < 44) return null
        // Assume standard 44-byte header for files we wrote
        val dataLen = bytes.size - 44
        val count = dataLen / 2
        val buf = ByteBuffer.wrap(bytes, 44, dataLen).order(ByteOrder.LITTLE_ENDIAN)
        val out = ShortArray(count)
        for (i in 0 until count) out[i] = buf.short
        return out
    }

    /**
     * Mixes multiple tracks into one buffer of fixed length (targetSamples).
     * Each track is looped/truncated to fit targetSamples.
     */
    fun mixTracks(tracks: List<ShortArray>, targetSamples: Int): ShortArray {
        val mix = FloatArray(targetSamples)
        for (track in tracks) {
            if (track.isEmpty()) continue
            for (i in 0 until targetSamples) {
                mix[i] += track[i % track.size].toFloat()
            }
        }
        val out = ShortArray(targetSamples)
        for (i in 0 until targetSamples) {
            out[i] = mix[i].coerceIn(-32768f, 32767f).toInt().toShort()
        }
        return out
    }
}
