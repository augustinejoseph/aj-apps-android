package com.aj.apps.library

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.util.UUID

fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }
fun JSONObject.array(key: String) = optJSONArray(key) ?: JSONArray()
fun JSONObject.text(key: String) = if (isNull(key)) "" else optString(key)
fun emptyReadingState() = JSONObject().put("progress", JSONObject()).put("annotations", JSONArray())

object LibraryModel {
    private val iso = java.time.format.DateTimeFormatterBuilder().appendInstant(3).toFormatter()
    fun apply(state: JSONObject, mutation: JSONObject): JSONObject {
        val next = JSONObject(state.toString())
        if (mutation.getString("kind") == "progress") {
            val progress = next.optJSONObject("progress") ?: JSONObject().also { next.put("progress", it) }
            val version = mutation.getString("version"); val old = progress.optJSONObject(version)
            val epoch = mutation.getString("epoch")
            if (old != null && (old.getString("epoch") > epoch || old.getString("epoch") < epoch && !mutation.optBoolean("reset"))) return next
            val same = old?.getString("epoch") == epoch
            val latest = !same || mutation.getString("at") >= old!!.getString("locationAt")
            progress.put(version, JSONObject().put("epoch", epoch)
                .put("completed", JSONArray(((if (same) old!!.array("completed").strings() else emptyList()) + mutation.array("completed").strings()).distinct()))
                .put("furthest", maxOf(if (same) old!!.optDouble("furthest", 0.0) else 0.0, mutation.getDouble("furthest")))
                .put("location", if (latest) mutation.getString("location") else old!!.getString("location"))
                .put("locationAt", if (latest) mutation.getString("at") else old!!.getString("locationAt"))
                .put("finished", mutation.optBoolean("finished") || same && old!!.optBoolean("finished")))
        } else {
            val annotations = next.array("annotations").objects().toMutableList()
            if (annotations.any { it.text("id") == mutation.text("id") && it.text("conflictOf").isNotBlank() }) return next
            if (mutation.getString("kind") == "bookmark" && !mutation.optBoolean("deleted") && annotations.any {
                    it.text("kind") == "bookmark" && it.text("target") == mutation.text("target") && it.text("version") == mutation.text("version") && !it.optBoolean("deleted") }) return next
            val index = annotations.indexOfFirst { it.text("id") == mutation.text("annotationId") }
            val old = annotations.getOrNull(index)
            if (old != null) require(listOf("kind", "target", "version").all { old.text(it) == mutation.text(it) }) { "Annotation identity cannot change" }
            val conflict = old != null && old.optInt("revision") != mutation.optInt("baseRevision")
            if (conflict && old!!.text("text") == mutation.text("text") && old.optBoolean("deleted") == mutation.optBoolean("deleted")) return next
            val item = JSONObject().put("id", mutation.text(if (conflict) "id" else "annotationId")).put("kind", mutation.text("kind"))
                .put("target", mutation.text("target")).put("version", mutation.text("version")).put("text", mutation.text("text"))
                .put("deleted", mutation.optBoolean("deleted")).put("revision", if (conflict) 1 else (old?.optInt("revision") ?: 0) + 1)
            if (conflict) item.put("conflictOf", old!!.text("id"))
            if (index < 0 || conflict) annotations.add(item) else annotations[index] = item
            next.put("annotations", JSONArray(annotations))
        }
        return next
    }
    fun progress(state: JSONObject, version: String, location: String, fraction: Double, completed: List<String> = emptyList(), finished: Boolean = false, reset: Boolean = false): JSONObject {
        val old = state.optJSONObject("progress")?.optJSONObject(version)
        val now = Instant.now()
        val epoch = if (reset) maxOf(now, Instant.parse(old?.text("epoch") ?: "1970-01-01T00:00:00.000Z").plusMillis(1)).let(iso::format)
            else old?.text("epoch") ?: "1970-01-01T00:00:00.000Z"
        return JSONObject().put("id", UUID.randomUUID().toString()).put("kind", "progress").put("version", version).put("epoch", epoch)
            .put("reset", reset).put("completed", JSONArray(completed)).put("furthest", fraction.coerceIn(0.0, 1.0)).put("location", location)
            .put("at", iso.format(now)).put("finished", finished)
    }
}
