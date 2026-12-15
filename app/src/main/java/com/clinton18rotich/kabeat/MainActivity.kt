package com.clinton18rotich.kabeat

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var recordButton: Button
    private lateinit var playAllButton: Button
    private lateinit var stopPlaybackButton: Button
    private lateinit var clearAllButton: Button
    private lateinit var bpmInput: EditText
    private lateinit var barsGroup: RadioGroup
    private lateinit var layersList: ListView

    private val engine = LoopEngine()
    // Separate handlers so they never cancel each other
    private val recordingHandler = Handler(Looper.getMainLooper())
    private val playbackHandler = Handler(Looper.getMainLooper())

    private val layers = mutableListOf<AudioLayer>()
    private lateinit var layersAdapter: ArrayAdapter<String>

    private var recorder: MediaRecorder? = null
    private var currentOutputFile: File? = null
    private var isRecording = false
    private var isInCountIn = false
    private var isPlayingLoop = false
    private var nextLayerId = 1

    private var loopRunnable: Runnable? = null

    private val requestPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) beginRecordingSequence()
            else statusText.text = "Mic permission denied"
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.status)
        recordButton = findViewById(R.id.recordButton)
        playAllButton = findViewById(R.id.playAllButton)
        stopPlaybackButton = findViewById(R.id.stopPlaybackButton)
        clearAllButton = findViewById(R.id.clearAllButton)
        bpmInput = findViewById(R.id.bpmInput)
        barsGroup = findViewById(R.id.barsGroup)
        layersList = findViewById(R.id.layersList)

        layersAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mutableListOf())
        layersList.adapter = layersAdapter
        layersList.setOnItemClickListener { _, _, position, _ ->
            if (position < layers.size) toggleLayerSoloPlayback(layers[position])
        }
        layersList.setOnItemLongClickListener { _, _, position, _ ->
            if (position < layers.size) {
                deleteLayer(layers[position])
                true
            } else false
        }

        recordButton.setOnClickListener {
            if (isInCountIn) {
                cancelCountIn()
            } else if (isRecording) {
                stopRecordingEarly()
            } else {
                checkPermissionAndRecord()
            }
        }

        playAllButton.setOnClickListener { startLoopPlayback() }
        stopPlaybackButton.setOnClickListener { stopAllPlayback() }

        clearAllButton.setOnClickListener {
            stopAllPlayback(false)
            layers.forEach {
                try { it.player?.release() } catch (_: Exception) {}
                it.file.delete()
            }
            layers.clear()
            nextLayerId = 1
            updateLayersUi()
            playAllButton.isEnabled = false
            statusText.text = "All layers cleared"
        }
    }

    private fun getSelectedBars(): Int = when (barsGroup.checkedRadioButtonId) {
        R.id.bar1 -> 1
        R.id.bar4 -> 4
        else -> 2
    }

    private fun getBpm(): Int =
        bpmInput.text.toString().toIntOrNull()?.coerceIn(40, 240) ?: 90

    private fun checkPermissionAndRecord() {
        val granted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) beginRecordingSequence()
        else requestPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun beginRecordingSequence() {
        stopAllPlayback(false)
        val bpm = getBpm()
        val bars = getSelectedBars()
        val recordMs = engine.getLoopDurationMs(bpm, bars)

        val file = File(filesDir, "layer_${nextLayerId}_${System.currentTimeMillis()}.m4a")
        currentOutputFile = file

        isInCountIn = true
        recordButton.text = "Cancel"
        statusText.text = "Get ready... 4 count-in beeps, then RECORDING for ${recordMs / 1000.0}s"

        // Count-in = 1 bar (4 beats)
        engine.start(bpm, 1, { beat, isDown, total ->
            statusText.text = "Count-in: ${beat + 1} / $total   (recording starts on next beep)"
        }, {
            isInCountIn = false
            startActualRecording(file)
            isRecording = true
            recordButton.text = getString(R.string.stop)

            // Count down visually during recording
            val barBeats = 4 * bars
            var recBeat = 0
            val beatMs = 60000L / bpm
            val visualRunnable = object : Runnable {
                override fun run() {
                    if (!isRecording) return
                    recBeat++
                    if (recBeat <= barBeats) {
                        statusText.text = "🔴 RECORDING NOW — beat $recBeat / $barBeats"
                        recordingHandler.postDelayed(this, beatMs)
                    }
                }
            }
            statusText.text = "🔴 RECORDING NOW — beat 1 / $barBeats"
            recordingHandler.postDelayed(visualRunnable, beatMs)

            // Stop recording exactly at end of loop
            recordingHandler.postDelayed({
                if (isRecording) finishRecording(file)
            }, recordMs)
        })
    }

    private fun cancelCountIn() {
        isInCountIn = false
        engine.stop()
        recordingHandler.removeCallbacksAndMessages(null)
        recordButton.text = getString(R.string.record)
        statusText.text = "Cancelled count-in"
    }

    @Suppress("DEPRECATION")
    private fun startActualRecording(file: File) {
        recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(this) else MediaRecorder()
        recorder?.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }
    }

    private fun stopRecordingEarly() {
        val file = currentOutputFile ?: return
        finishRecording(file)
    }

    private fun finishRecording(file: File) {
        engine.stop()
        recordingHandler.removeCallbacksAndMessages(null)
        isRecording = false
        try {
            recorder?.stop()
            recorder?.release()
        } catch (_: Exception) {
            file.delete()
            statusText.text = "Recording too short, discarded"
            recorder = null
            recordButton.text = getString(R.string.record)
            return
        }
        recorder = null

        val layer = AudioLayer(nextLayerId++, file)
        layers.add(layer)
        updateLayersUi()
        recordButton.text = getString(R.string.record)
        playAllButton.isEnabled = true
        clearAllButton.isEnabled = true
        statusText.text = "Saved Layer ${layer.id} — looping ${layers.size} layer(s)..."

        startLoopPlayback()
    }

    private fun updateLayersUi() {
        layersAdapter.clear()
        layers.forEach { layer ->
            layersAdapter.add("Layer ${layer.id} — ${layer.file.name}")
        }
        layersAdapter.notifyDataSetChanged()
    }

    private fun startLoopPlayback() {
        stopAllPlayback(false)
        if (layers.isEmpty()) return

        val bpm = getBpm()
        val bars = getSelectedBars()
        val loopMs = engine.getLoopDurationMs(bpm, bars)

        isPlayingLoop = true
        stopPlaybackButton.isEnabled = true
        statusText.text = "▶ Looping ${layers.size} layer(s)..."

        // Pre-prepare MediaPlayers once so loop start has zero latency
        layers.forEach { layer ->
            try {
                layer.player?.release()
                layer.player = MediaPlayer().apply {
                    setDataSource(layer.file.absolutePath)
                    prepare()
                }
            } catch (_: Exception) {}
        }

        loopRunnable = object : Runnable {
            override fun run() {
                if (!isPlayingLoop) return
                layers.forEach { layer ->
                    try {
                        layer.player?.seekTo(0)
                        layer.player?.start()
                    } catch (_: Exception) {}
                }
                playbackHandler.postDelayed(this, loopMs)
            }
        }
        playbackHandler.post(loopRunnable!!)
    }

    private fun stopAllPlayback(updateStatus: Boolean = true) {
        isPlayingLoop = false
        loopRunnable?.let { playbackHandler.removeCallbacks(it) }
        loopRunnable = null
        playbackHandler.removeCallbacksAndMessages(null)

        layers.forEach { layer ->
            try {
                layer.player?.pause()
                layer.player?.seekTo(0)
            } catch (_: Exception) {}
        }
        stopPlaybackButton.isEnabled = false
        if (updateStatus && layers.isNotEmpty()) {
            statusText.text = "Stopped. Tap Play All to loop."
        }
    }

    private fun toggleLayerSoloPlayback(layer: AudioLayer) {
        stopAllPlayback(false)
        try {
            layer.player?.release()
            layer.player = MediaPlayer().apply {
                setDataSource(layer.file.absolutePath)
                prepare()
                start()
            }
            statusText.text = "Solo: Layer ${layer.id}"
        } catch (_: Exception) {}
    }

    private fun deleteLayer(layer: AudioLayer) {
        stopAllPlayback(false)
        try { layer.player?.release() } catch (_: Exception) {}
        layer.file.delete()
        layers.remove(layer)
        updateLayersUi()
        playAllButton.isEnabled = layers.isNotEmpty()
        clearAllButton.isEnabled = layers.isNotEmpty()
        statusText.text = "Deleted Layer ${layer.id}"
    }

    override fun onDestroy() {
        super.onDestroy()
        stopAllPlayback(false)
        engine.release()
        recorder?.release()
    }
}
