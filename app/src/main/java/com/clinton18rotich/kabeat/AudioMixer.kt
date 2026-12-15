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

    fun playLoop(tracksFiles: List<File>, loopSamples: Int, onStopped: (() -> Unit)? = null) {
        stop()

        val pcmTracks = tracksFiles.mapNotNull { WavUtils.readWav(it) }
        if (pcmTracks.isEmpty()) return

        val mix = WavUtils.mixTracks(pcmTracks, loopSamples)

        val audioTrack = AudioTrack.Builder()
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
            .setBufferSizeInBytes(maxOf(mix.size * 2, 8192))
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        track = audioTrack
        audioTrack.write(mix, 0, mix.size)
        audioTrack.setLoopPoints(0, mix.size, -1)
        playing.set(true)
        audioTrack.play()

        worker = Thread {
            while (playing.get()) {
                Thread.sleep(100)
            }
            try {
                audioTrack.stop()
                audioTrack.release()
            } catch (_: Exception) {}
            track = null
            handler.post { onStopped?.invoke() }
        }.also { it.start() }
    }

    fun playOnce(file: File, onDone: (() -> Unit)? = null) {
        stop()
        val pcm = WavUtils.readWav(file) ?: return
        val audioTrack = AudioTrack.Builder()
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
            .setBufferSizeInBytes(maxOf(pcm.size * 2, 8192))
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        track = audioTrack
        audioTrack.write(pcm, 0, pcm.size)
        playing.set(true)
        audioTrack.play()

        val durationMs = (pcm.size.toLong() * 1000 / WavUtils.SAMPLE_RATE)
        handler.postDelayed({
            if (playing.get()) {
                try {
                    audioTrack.stop()
                    audioTrack.release()
                } catch (_: Exception) {}
                track = null
                playing.set(false)
                onDone?.invoke()
            }
        }, durationMs)
    }

    fun stop() {
        playing.set(false)
        worker?.join(200)
        worker = null
        try {
            track?.stop()
            track?.release()
        } catch (_: Exception) {}
        track = null
    }
}
