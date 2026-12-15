package com.clinton18rotich.kabeat

import java.io.File

data class AudioLayer(
    val id: Int,
    val file: File,
    val isInstrument: Boolean = false,
    val label: String = "Layer $id"
)
