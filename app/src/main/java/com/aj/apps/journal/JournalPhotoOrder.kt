package com.aj.apps.journal

import org.json.JSONArray
import org.json.JSONObject

internal fun journalOrderedPhotos(entry: JSONObject): List<JSONObject> {
    val media = entry.optJSONArray("media") ?: JSONArray()
    val order = entry.optJSONArray("photoOrder") ?: JSONArray()
    val ranks = (0 until order.length()).associate { order.getString(it) to it }
    return (0 until media.length()).map { media.getJSONObject(it) }.filter { it.optString("kind") == "photo" }
        .sortedWith(compareBy<JSONObject> { ranks[it.getString("id")] ?: order.length() }.thenBy { it.optInt("sequence") })
}
internal fun <T> moveJournalPhoto(photos: List<T>, index: Int, delta: Int): List<T> {
    val target = index + delta
    if (index !in photos.indices || target !in photos.indices) return photos
    return photos.toMutableList().apply { val item = removeAt(index); add(target, item) }
}
internal fun journalEditorChanged(original: JSONObject, edited: JSONObject, date: String, picked: List<String>): Boolean {
    val originalDate = runCatching { java.time.Instant.parse(original.getString("createdAt")).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString() }.getOrDefault(date)
    return picked.isNotEmpty() || date != originalDate || listOf("title", "body").any { original.optString(it) != edited.optString(it) } ||
        uniqueJournalTags(original.optJSONArray("tags")?.let { tags -> (0 until tags.length()).map { tags.getString(it) } } ?: emptyList()) !=
        uniqueJournalTags(edited.optJSONArray("tags")?.let { tags -> (0 until tags.length()).map { tags.getString(it) } } ?: emptyList()) ||
        journalOrderedPhotos(original).map { it.getString("id") } != journalOrderedPhotos(edited).map { it.getString("id") }
}
