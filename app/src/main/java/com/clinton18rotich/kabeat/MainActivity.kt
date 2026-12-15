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
    private lateinit var bpmInput: EditText
    private lateinit var barsGroup: RadioGroup
    private lateinit var layersList: ListView

    private val engine = LoopEngine()
    private val handler = Handler(Looper.getMainLooper())

    private val layers = mutableListOf<AudioLayer>()
    private lateinit var layersAdapter: ArrayAdapter<String>

    private var recorder: MediaRecorder? = null
    private var currentOutputFile: File? = null
    private var isRecording = false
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
        bpmInput = findViewById(R.id.bpmInput)
        barsGroup = findViewById(R.id.barsGroup)
        layersList = findViewById(R.id.layersList)

        layersAdapter = object : ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, mutableListOf()) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getView(position, convertView, parent)
                val tv = view as TextView
                tv.textSize = 15f
                return view
            }
        }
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
            if (isRecording) stopRecordingEarly()
            else checkPermissionAndRecord()
        }
        playAllButton.setOnClickListener { startLoopPlayback() }
        stopPlaybackButton.setOnClickListener { stopAllPlayback() }
    }

    private fun getSelectedBars(): Int {
        return when (barsGroup.checkedRadioButtonId) {
            R.id.bar1 -> 1
            R.id.bar4 -> 4
            else -> 2
        }
    }

    private fun getBpm(): Int {
        return bpmInput.text.toString().toIntOrNull()?.coerceIn(40, 240) ?: 90
    }

    private fun checkPermissionAndRecord() {
        val granted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) beginRecordingSequence()
        else requestPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun beginRecordingSequence() {
        stopAllPlayback()
        val bpm = getBpm()
        val bars = getSelectedBars()
        val beatMs = 60000L / bpm
        val totalMs = beatMs * 4 * bars

        val file = File(filesDir, "layer_${nextLayerId}_${System.currentTimeMillis()}.m4a")
        currentOutputFile = file

        statusText.text = "Get ready (1 bar count-in)..."
        recordButton.text = getString(R.string.stop)

        // 1 bar count-in (4 beats)
        engine.start(bpm, 1, { beat, _ ->
            statusText.text = "Count-in: ${beat + 1}/4"
        }, {
            // Start actual recording on loop start
            startActualRecording(file)
            statusText.text = "Recording layer $nextLayerId..."
            isRecording = true

            // Schedule exact stop after totalMs
            handler.postDelayed({
                if (isRecording) finishRecording(file)
            }, totalMs)
        })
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
        handler.removeCallbacksAndMessages(null)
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
        statusText.text = "Saved layer ${layer.id} (${layers.size} total) — looping!"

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
        val loopMs = engine.getLoopDurationMs().takeIf { it > 0 } ?: (60000L / bpm * 4 * bars)

        isPlayingLoop = true
        stopPlaybackButton.isEnabled = true
        statusText.text = "Looping ${layers.size} layer(s)..."
        recordButton.isEnabled = true

        loopRunnable = object : Runnable {
            override fun run() {
                if (!isPlayingLoop) return
                layers.forEach { layer ->
                    try {
                        layer.player?.release()
                        layer.player = MediaPlayer().apply {
                            setDataSource(layer.file.absolutePath)
                            prepare()
                            start()
                        }
                    } catch (_: Exception) {}
                }
                handler.postDelayed(this, loopMs)
            }
        }
        handler.post(loopRunnable!!)
    }

    private fun stopAllPlayback(updateStatus: Boolean = true) {
        isPlayingLoop = false
        loopRunnable?.let { handler.removeCallbacks(it) }
        loopRunnable = null
        layers.forEach { layer ->
            try {
                layer.player?.stop()
                layer.player?.release()
            } catch (_: Exception) {}
            layer.player = null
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
            statusText.text = "Playing layer ${layer.id}"
        } catch (_: Exception) {}
    }

    private fun deleteLayer(layer: AudioLayer) {
        stopAllPlayback(false)
        try {
            layer.player?.release()
        } catch (_: Exception) {}
        layer.file.delete()
        layers.remove(layer)
        updateLayersUi()
        playAllButton.isEnabled = layers.isNotEmpty()
        statusText.text = "Deleted layer ${layer.id}"
    }

    override fun onDestroy() {
        super.onDestroy()
        stopAllPlayback(false)
        engine.release()
        recorder?.release()
    }
}
