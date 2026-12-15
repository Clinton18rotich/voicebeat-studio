package com.clinton18rotich.kabeat

import java.io.File

object IntroStore {

    fun dir(baseDir: File): File {
        val d = File(baseDir, "saved_intros")
        if (!d.exists()) d.mkdirs()
        return d
    }

    fun saveIntro(fromFile: File, baseDir: File): File {
        val d = dir(baseDir)
        val name = "intro_${System.currentTimeMillis()}.wav"
        val dest = File(d, name)
        fromFile.copyTo(dest, overwrite = true)
        return dest
    }

    fun listIntros(baseDir: File): List<File> {
        val d = dir(baseDir)
        return d.listFiles { f -> f.isFile && f.name.endsWith(".wav") }
            ?.sortedByDescending { it.lastModified() } ?: emptyList()
    }

    fun delete(file: File): Boolean = file.delete()
}
