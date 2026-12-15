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

    @SuppressLint("MissingPermission")
    fun start(
        file: File,
        maxDurationMs: Long,
        onDone: (ShortArray) -> Unit
    ) {
        stop()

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

        val targetSamples = (maxDurationMs / 1000.0 * sampleRate).toInt()
        if (targetSamples <= 0) {
            handler.post { onDone(ShortArray(0)) }
            return
        }

        worker = Thread {
            val out = ShortArray(targetSamples)
            var offset = 0
            val tmp = ShortArray(2048)
            while (recording.get() && offset < targetSamples) {
                val toRead = minOf(tmp.size, targetSamples - offset)
                val n = rec.read(tmp, 0, toRead)
                if (n > 0) {
                    System.arraycopy(tmp, 0, out, offset, n)
                    offset += n
                }
            }
            try {
                rec.stop()
                rec.release()
            } catch (_: Exception) {}
            audioRecord = null

            val finalSamples = if (offset < targetSamples) {
                val padded = ShortArray(targetSamples)
                System.arraycopy(out, 0, padded, 0, offset)
                padded
            } else out

            WavUtils.writeWav(file, finalSamples)
            handler.post { onDone(finalSamples) }
        }.also { it.start() }
    }

    fun stop() {
        recording.set(false)
        try {
            worker?.join(500)
        } catch (_: Exception) {}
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
