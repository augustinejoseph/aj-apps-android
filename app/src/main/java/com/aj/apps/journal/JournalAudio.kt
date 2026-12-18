package com.aj.apps.journal

import java.io.File

object JournalAudio {
    fun concatenate(parts: List<Pair<File, String>>, output: File) {
        require(parts.isNotEmpty() && parts.all { it.first.isFile }) { "Download this entry’s audio first" }
        val formats = parts.map { it.second.substringBefore(';') }.distinct()
        require(formats.size == 1) { "Audio formats differ between segments" }
        if (formats.single() == "audio/wav") {
            PcmWave.concatenate(parts.map { it.first }, output)
        } else {
            // Browser MediaRecorder chunks share a container header; join their original bytes in order.
            require(formats.single() in listOf("audio/webm", "audio/mp4", "audio/ogg")) { "Unsupported audio format" }
            output.outputStream().use { destination ->
                parts.forEach { (file, _) -> file.inputStream().use { it.copyTo(destination) } }
                destination.fd.sync()
            }
        }
    }
}
