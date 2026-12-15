package com.clinton18rotich.kabeat

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

class AudioMixer {

    private val playing = AtomicBoolean(false)
    private var track: AudioTrack? = null
    private var worker: Thread? = null
    private val handler = Handler(Looper.getMainLooper())

    private fun buildTrack(): AudioTrack {
        val minBuf = AudioTrack.getMinBufferSize(
            WavUtils.SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val bufferSize = maxOf(minBuf, 8192)
        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(WavUtils.SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(bufferSize)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    fun playLoop(tracksFiles: List<File>, loopSamples: Int, onStopped: (() -> Unit)? = null) {
        stop()

        val pcmTracks = tracksFiles.mapNotNull { WavUtils.readWav(it) }
        if (pcmTracks.isEmpty()) return

        val mix = WavUtils.mixTracks(pcmTracks, loopSamples)
        if (mix.isEmpty()) return

        val audioTrack = buildTrack()
        track = audioTrack
        playing.set(true)

        worker = Thread {
            try {
                audioTrack.play()
                val chunk = 2048
                var offset = 0
                while (playing.get()) {
                    val remaining = mix.size - offset
                    val toWrite = minOf(chunk, remaining)
                    val written = audioTrack.write(mix, offset, toWrite)
                    if (written <= 0) break
                    offset += written
                    if (offset >= mix.size) offset = 0
                }
            } catch (_: Exception) {
            } finally {
                try {
                    audioTrack.stop()
                    audioTrack.release()
                } catch (_: Exception) {}
                track = null
                handler.post { onStopped?.invoke() }
            }
        }.also { it.start() }
    }

    fun playOnce(file: File, onDone: (() -> Unit)? = null) {
        stop()
        val pcm = WavUtils.readWav(file) ?: return
        if (pcm.isEmpty()) return

        val audioTrack = buildTrack()
        track = audioTrack
        playing.set(true)

        worker = Thread {
            try {
                audioTrack.play()
                val chunk = 2048
                var offset = 0
                while (playing.get() && offset < pcm.size) {
                    val toWrite = minOf(chunk, pcm.size - offset)
                    val written = audioTrack.write(pcm, offset, toWrite)
                    if (written <= 0) break
                    offset += written
                }
                // let the buffer drain
                Thread.sleep(200)
            } catch (_: Exception) {
            } finally {
                try {
                    audioTrack.stop()
                    audioTrack.release()
                } catch (_: Exception) {}
                track = null
                playing.set(false)
                handler.post { onDone?.invoke() }
            }
        }.also { it.start() }
    }

    fun stop() {
        playing.set(false)
        try {
            worker?.join(500)
        } catch (_: Exception) {}
        worker = null
        try {
            track?.pause()
            track?.flush()
            track?.stop()
            track?.release()
        } catch (_: Exception) {}
        track = null
    }
}
