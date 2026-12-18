package com.aj.apps.journal

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

/** Fixed 16 kHz mono PCM16: independently playable segments and bounded-memory concatenation. */
object PcmWave {
    const val SAMPLE_RATE = 16_000
    const val BYTES_PER_SECOND = SAMPLE_RATE * 2
    const val SEGMENT_BYTES = BYTES_PER_SECOND * 5
    const val HEADER_BYTES = 44

    fun header(bytes: Long): ByteArray {
        require(bytes in 0..0xffffffffL - 36 && bytes % 2 == 0L)
        return ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt((bytes + 36).toInt()); put("WAVEfmt ".toByteArray())
            putInt(16); putShort(1); putShort(1); putInt(SAMPLE_RATE); putInt(BYTES_PER_SECOND)
            putShort(2); putShort(16); put("data".toByteArray()); putInt(bytes.toInt())
        }.array()
    }

    fun payload(file: File): Long {
        val bytes = file.length() - HEADER_BYTES
        require(bytes > 0 && bytes % 2 == 0L) { "Incomplete audio segment" }
        RandomAccessFile(file, "r").use { input ->
            val actual = ByteArray(HEADER_BYTES)
            input.readFully(actual)
            require(actual.contentEquals(header(bytes))) { "Invalid audio segment" }
        }
        return bytes
    }

    fun hash(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun concatenate(segments: List<File>, destination: File) {
        require(segments.isNotEmpty()) { "No finalized audio to play" }
        val sizes = segments.map(::payload)
        RandomAccessFile(destination, "rw").use { output ->
            output.setLength(0)
            output.write(header(sizes.sum()))
            segments.forEachIndexed { index, file ->
                RandomAccessFile(file, "r").use { input ->
                    input.seek(HEADER_BYTES.toLong())
                    val buffer = ByteArray(8192)
                    var remaining = sizes[index]
                    while (remaining > 0) {
                        val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                        check(read > 0) { "Audio changed while reading" }
                        output.write(buffer, 0, read)
                        remaining -= read
                    }
                }
            }
            output.fd.sync()
        }
    }
}
