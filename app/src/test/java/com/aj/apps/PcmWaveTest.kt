package com.aj.apps

import com.aj.apps.journal.PcmWave
import com.aj.apps.journal.NativeCredentials
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class PcmWaveTest {
    @Test fun joinsPayloadsWithoutRepeatingWaveHeaders() {
        val directory = Files.createTempDirectory("journal-wave").toFile()
        try {
            val first = File(directory, "0.wav").apply { writeBytes(PcmWave.header(4) + byteArrayOf(1, 2, 3, 4)) }
            val second = File(directory, "1.wav").apply { writeBytes(PcmWave.header(2) + byteArrayOf(5, 6)) }
            val output = File(directory, "joined.wav")
            PcmWave.concatenate(listOf(first, second), output)
            assertEquals(6L, PcmWave.payload(output))
            assertArrayEquals(PcmWave.header(6) + byteArrayOf(1, 2, 3, 4, 5, 6), output.readBytes())
            assertEquals(64, PcmWave.hash(output).length)
        } finally { directory.deleteRecursively() }
    }
    @Test fun rejectsTruncatedOrAlteredSegmentsWithoutChangingOriginals() {
        val file = File.createTempFile("journal-truncated", ".wav")
        try {
            file.writeBytes(PcmWave.header(4) + byteArrayOf(1, 2))
            val original = file.readBytes()
            assertThrows(IllegalArgumentException::class.java) { PcmWave.payload(file) }
            assertArrayEquals(original, file.readBytes())
            file.writeBytes(PcmWave.header(2) + byteArrayOf(1))
            assertThrows(IllegalArgumentException::class.java) { PcmWave.payload(file) }
        } finally { file.delete() }
    }
    @Test fun serverOriginsCannotCarryCredentialsPathsOrCleartext() {
        assertEquals("https://journal.ajoseph.dev", NativeCredentials.serverUrl(" https://journal.ajoseph.dev/ "))
        listOf("http://journal.ajoseph.dev", "https://owner:secret@journal.ajoseph.dev", "https://journal.ajoseph.dev/path", "https://journal.ajoseph.dev?token=secret").forEach { value ->
            assertThrows(IllegalArgumentException::class.java) { NativeCredentials.serverUrl(value) }
        }
    }
}
