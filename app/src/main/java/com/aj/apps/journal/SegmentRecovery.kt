package com.aj.apps.journal

import java.io.File

object SegmentRecovery {
    data class Expected(val bytes: Long, val hash: String)
    data class Result(val orphans: List<Int>, val partial: Boolean, val damaged: Boolean)
    fun inspect(directory: File, expected: Map<Int, Expected>): Result {
        val files = directory.listFiles()?.toList() ?: emptyList()
        val finalized = files.filter { it.name.matches(Regex("[0-9]{6}\\.wav")) }.associateBy { it.name.substringBefore('.').toInt() }
        val orphans = mutableListOf<Int>()
        var damaged = expected.keys.any { it !in finalized }
        finalized.forEach { (sequence, file) ->
            try {
                val bytes = PcmWave.payload(file)
                expected[sequence]?.let { check(it.bytes == bytes && it.hash == PcmWave.hash(file)) }
                    ?: orphans.add(sequence)
            } catch (_: Exception) { damaged = true }
        }
        val sequences = (expected.keys + orphans).sorted()
        if (sequences != sequences.indices.toList()) damaged = true
        return Result(orphans.sorted(), files.any { it.extension == "part" }, damaged)
    }
}
