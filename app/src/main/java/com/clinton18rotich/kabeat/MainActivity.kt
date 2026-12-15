package com.clinton18rotich.kabeat

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var recordButton: Button
    private lateinit var playButton: Button

    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null
    private var outputFile: File? = null
    private var isRecording = false

    private val requestPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startRecording() else statusText.text = "Mic permission denied"
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.status)
        recordButton = findViewById(R.id.recordButton)
        playButton = findViewById(R.id.playButton)

        recordButton.setOnClickListener {
            if (isRecording) stopRecording() else ensurePermissionAndRecord()
        }
        playButton.setOnClickListener { playRecording() }
    }

    private fun ensurePermissionAndRecord() {
        val granted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) startRecording()
        else requestPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    @Suppress("DEPRECATION")
    private fun startRecording() {
        val file = File(filesDir, "recording_${System.currentTimeMillis()}.m4a")
        outputFile = file

        recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(this)
        } else {
            MediaRecorder()
        }.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }

        isRecording = true
        recordButton.text = getString(R.string.stop)
        playButton.isEnabled = false
        statusText.text = "Recording..."
    }

    private fun stopRecording() {
        try {
            recorder?.stop()
            recorder?.release()
        } catch (e: Exception) {
            statusText.text = "Stop error: ${e.message}"
        } finally {
            recorder = null
        }
        isRecording = false
        recordButton.text = getString(R.string.record)
        playButton.isEnabled = true
        statusText.text = "Recorded: ${outputFile?.name}"
    }

    private fun playRecording() {
        val file = outputFile ?: return
        try {
            player?.release()
            player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                start()
            }
            statusText.text = "Playing..."
        } catch (e: Exception) {
            statusText.text = "Play error: ${e.message}"
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        recorder?.release()
        player?.release()
    }
}
