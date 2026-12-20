package com.aj.apps.journal

import java.util.Locale

internal fun cleanJournalTag(value: String) = value.replace(Regex("[\\s\\p{Z}\\uFEFF]+"), " ").trim()
internal fun journalTagKey(value: String) = cleanJournalTag(value).lowercase(Locale.ROOT)
internal fun uniqueJournalTags(values: List<String>) = values.map(::cleanJournalTag).filter { it.isNotEmpty() }.distinctBy(::journalTagKey)
internal fun journalTagScore(name: String, query: String): Int {
    val tag = journalTagKey(name)
    val text = journalTagKey(query)
    if (text.isEmpty()) return 1
    if (tag == text) return 100
    if (tag.startsWith(text)) return 90
    if (tag.contains(text)) return 80
    if (text.length < 3) return 0
    var index = 0
    for (letter in tag) if (index < text.length && letter == text[index]) index++
    if (index == text.length) return 50
    if (text.length < 4 || kotlin.math.abs(tag.length - text.length) > 2) return 0
    var row = IntArray(text.length + 1) { it }
    for (i in tag.indices) {
        val next = IntArray(text.length + 1)
        next[0] = i + 1
        for (j in text.indices) next[j + 1] = minOf(next[j] + 1, row[j + 1] + 1, row[j] + if (tag[i] == text[j]) 0 else 1)
        row = next
    }
    val distance = row[text.length]
    return if (distance <= if (text.length >= 7) 2 else 1) 40 - distance else 0
}
internal fun journalTagSuggestions(known: List<String>, selected: List<String>, query: String, content: String): List<String> {
    val keys = selected.map(::journalTagKey).toSet()
    val text = journalTagKey(content)
    val words = Regex("[\\p{L}\\p{N}]+").findAll(text).map { it.value }.distinct().toList()
    return uniqueJournalTags(known).filter { journalTagKey(it) !in keys }.map { name ->
        val score = if (query.isNotBlank()) journalTagScore(name, query)
            else if (text.contains(journalTagKey(name))) 100
            else words.maxOfOrNull { journalTagScore(name, it) } ?: 0
        name to score
    }.filter { query.isBlank() || it.second > 0 }.sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { journalTagKey(it.first) }).map { it.first }
}
