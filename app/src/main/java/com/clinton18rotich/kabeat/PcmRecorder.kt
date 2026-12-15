package com.clinton18rotich.kabeat

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

class PcmRecorder {

    private var audioRecord: AudioRecord? = null
    private val recording = AtomicBoolean(false)
    private var worker: Thread? = null
    private val handler = Handler(Looper.getMainLooper())
    private var currentFile: File? = null
    private var onDoneCb: ((ShortArray) -> Unit)? = null

    /**
     * @param maxDurationMs if > 0, stops at that length (looped mode).
     *                      if <= 0, records indefinitely until stop() is called (free mode).
     */
    @SuppressLint("MissingPermission")
    fun start(
        file: File,
        maxDurationMs: Long,
        onDone: (ShortArray) -> Unit
    ) {
        stop()

        currentFile = file
        onDoneCb = onDone

        val sampleRate = WavUtils.SAMPLE_RATE
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val bufSize = maxOf(minBuf * 2, 4096)

        val rec = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufSize
        )
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            handler.post { onDone(ShortArray(0)) }
            return
        }
        audioRecord = rec
        recording.set(true)
        rec.startRecording()

        val freeMode = maxDurationMs <= 0
        val targetSamples = if (freeMode) Int.MAX_VALUE else (maxDurationMs / 1000.0 * sampleRate).toInt()

        worker = Thread {
            val builder = ArrayList<Short>(if (freeMode) 44100 * 30 else targetSamples.coerceAtMost(44100 * 60))
            val tmp = ShortArray(2048)
            var totalRead = 0

            while (recording.get() && totalRead < targetSamples) {
                val toRead = minOf(tmp.size, targetSamples - totalRead)
                val n = rec.read(tmp, 0, toRead)
                if (n > 0) {
                    for (i in 0 until n) builder.add(tmp[i])
                    totalRead += n
                }
            }
            try {
                rec.stop()
                rec.release()
            } catch (_: Exception) {}
            audioRecord = null

            val out = ShortArray(builder.size) { builder[it] }
            val finalSamples = if (freeMode) {
                out
            } else if (out.size < targetSamples) {
                val padded = ShortArray(targetSamples)
                System.arraycopy(out, 0, padded, 0, out.size)
                padded
            } else out

            if (finalSamples.isNotEmpty()) {
                WavUtils.writeWav(file, finalSamples)
            }
            handler.post { onDoneCb?.invoke(finalSamples) }
        }.also { it.start() }
    }

    /** Call this from free-record mode when the user taps Stop */
    fun stopAndFinalize() {
        if (!recording.get()) return
        recording.set(false)
    }

    fun stop() {
        recording.set(false)
        try { worker?.join(500) } catch (_: Exception) {}
        worker = null
    }

    fun release() {
        stop()
        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Exception) {}
        audioRecord = null
    }
}
