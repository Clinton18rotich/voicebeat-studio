package com.clinton18rotich.kabeat

import android.media.MediaPlayer
import java.io.File

data class AudioLayer(
    val id: Int,
    val file: File,
    var player: MediaPlayer? = null
)
