package com.clinton18rotich.kabeat

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper

class LoopEngine {

    private val handler = Handler(Looper.getMainLooper())
    private var toneGen: ToneGenerator? = null
    private var isRunning = false
    private var currentBeat = 0

    private var bpm: Int = 90
    private var beatsPerBar: Int = 4
    private var totalBars: Int = 2

    private var onBeat: ((Int, Boolean, Int) -> Unit)? = null
    private var onLoopComplete: (() -> Unit)? = null

    fun getLoopDurationMs(bpm: Int, bars: Int): Long {
        return (60000L / bpm) * 4 * bars
    }

    fun start(
        bpm: Int,
        bars: Int,
        onBeat: (beatIndex: Int, isDownbeat: Boolean, totalBeats: Int) -> Unit,
        onComplete: () -> Unit
    ) {
        stop()
        this.bpm = bpm
        this.beatsPerBar = 4
        this.totalBars = bars
        this.onBeat = onBeat
        this.onLoopComplete = onComplete

        if (toneGen == null) {
            toneGen = ToneGenerator(AudioManager.STREAM_MUSIC, 100)
        }

        isRunning = true
        currentBeat = 0
        val beatMs = 60000L / bpm
        val totalBeats = beatsPerBar * bars

        val runnable = object : Runnable {
            override fun run() {
                if (!isRunning) return

                val isDownbeat = (currentBeat % beatsPerBar == 0)
                val tone = if (isDownbeat) ToneGenerator.TONE_PROP_BEEP else ToneGenerator.TONE_PROP_BEEP2
                try {
                    toneGen?.startTone(tone, 80)
                } catch (_: Exception) {}

                onBeat?.invoke(currentBeat, isDownbeat, totalBeats)

                currentBeat++
                if (currentBeat >= totalBeats) {
                    isRunning = false
                    onLoopComplete?.invoke()
                } else {
                    handler.postDelayed(this, beatMs)
                }
            }
        }
        handler.post(runnable)
    }

    fun stop() {
        isRunning = false
        handler.removeCallbacksAndMessages(null)
        try {
            toneGen?.stopTone()
        } catch (_: Exception) {}
    }

    fun release() {
        stop()
        toneGen?.release()
        toneGen = null
    }
}
