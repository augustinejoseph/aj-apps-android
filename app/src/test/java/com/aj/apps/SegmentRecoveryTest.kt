package com.aj.apps

import com.aj.apps.journal.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SegmentRecoveryTest {
    @Test fun adoptsOnlyFinalizedOrphansAndPreservesPartialFiles() {
        val directory = Files.createTempDirectory("journal-recovery").toFile()
        try {
            val first = File(directory, "000000.wav").apply { writeBytes(PcmWave.header(2) + byteArrayOf(1, 2)) }
            File(directory, "000001.wav").writeBytes(PcmWave.header(2) + byteArrayOf(3, 4))
            val partial = File(directory, "000002.part").apply { writeBytes(byteArrayOf(5, 6)) }
            val result = SegmentRecovery.inspect(directory, mapOf(0 to SegmentRecovery.Expected(2, PcmWave.hash(first))))
            assertEquals(listOf(1), result.orphans)
            assertTrue(result.partial)
            assertFalse(result.damaged)
            assertArrayEquals(byteArrayOf(5, 6), partial.readBytes())
            assertTrue(first.exists())
        } finally { directory.deleteRecursively() }
    }
    @Test fun flagsMissingAndCorruptSegmentsWithoutDeletingAnything() {
        val directory = Files.createTempDirectory("journal-damaged").toFile()
        try {
            val corrupt = File(directory, "000000.wav").apply { writeText("damaged") }
            val result = SegmentRecovery.inspect(directory, mapOf(0 to SegmentRecovery.Expected(2, "hash"), 1 to SegmentRecovery.Expected(2, "hash")))
            assertTrue(result.damaged)
            assertTrue(result.orphans.isEmpty())
            assertTrue(corrupt.exists())
        } finally { directory.deleteRecursively() }
    }
    @Test fun joinsExistingBrowserContainerChunksWithoutChangingTheirBytes() {
        val directory = Files.createTempDirectory("journal-browser").toFile()
        try {
            val first = File(directory, "0").apply { writeText("header") }
            val second = File(directory, "1").apply { writeText("continuation") }
            val output = File(directory, "combined")
            JournalAudio.concatenate(listOf(first to "audio/webm;codecs=opus", second to "audio/webm;codecs=opus"), output)
            assertEquals("headercontinuation", output.readText())
        } finally { directory.deleteRecursively() }
    }
}
