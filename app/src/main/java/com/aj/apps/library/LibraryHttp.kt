package com.aj.apps.library

import com.aj.apps.shared.NativeCredentials
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class LibraryHttp(private val account: NativeCredentials.Account) {
    class Failure(val status: Int, message: String) : IOException(message)
    fun call(method: String, path: String, body: Any? = null): String = request("${account.server}/api/native/$path", method, account.token, body?.toString())
    fun json(method: String, path: String, body: Any? = null) = JSONObject(call(method, path, body))
    fun upload(url: String, file: File, mime: String) {
        val c = connection(url, "PUT")
        try {
            c.setRequestProperty("Content-Type", mime); c.doOutput = true; c.setFixedLengthStreamingMode(file.length())
            file.inputStream().use { input -> c.outputStream.use { input.copyTo(it) } }; checkResponse(c)
        } finally { c.disconnect() }
    }
    fun download(url: String, file: File, maximum: Long, expected: Long? = null, hash: String? = null, onProgress: (Long, Long) -> Unit = { _, _ -> }) {
        val c = connection(url, "GET")
        val part = File(file.path + ".part")
        try {
            checkResponse(c)
            require(file.parentFile!!.usableSpace > maximum + 4_194_304) { "Not enough storage for this download" }
            val length = expected ?: c.contentLengthLong.takeIf { it > 0 } ?: 0L
            onProgress(0, length)
            var reportedAt = 0L
            var total = 0L
            val digest = MessageDigest.getInstance("SHA-256")
            part.outputStream().use { output -> c.inputStream.use { input ->
                val bytes = ByteArray(65536)
                while (true) {
                    val count = input.read(bytes); if (count < 0) break
                    total += count; check(total <= maximum) { "Download exceeds supported size" }
                    output.write(bytes, 0, count); digest.update(bytes, 0, count)
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (now - reportedAt >= 100) { onProgress(total, length); reportedAt = now }
                }
                output.fd.sync()
            } }
            check(expected == null || total == expected) { "Download was incomplete" }
            check(hash == null || digest.digest().joinToString("") { "%02x".format(it) } == hash) { "Book integrity check failed" }
            onProgress(total, length)
            check(part.renameTo(file)) { "Could not save download" }
        } finally { c.disconnect(); part.delete() }
    }
    companion object {
        fun exchange(server: String, body: JSONObject) = JSONObject(request("$server/api/native/exchange", "POST", null, body.toString()))
        private fun connection(url: String, method: String): HttpURLConnection {
            val target = URL(url)
            require(target.protocol == "https" && target.userInfo == null) { "HTTPS is required" }
            return (target.openConnection() as HttpURLConnection).apply {
                requestMethod = method; connectTimeout = 15000; readTimeout = 310000; instanceFollowRedirects = false
            }
        }
        private fun checkResponse(c: HttpURLConnection) {
            if (c.responseCode !in 200..299) {
                val message = c.errorStream?.use { String(ByteArray(4096).let { bytes -> bytes.copyOf(it.read(bytes).coerceAtLeast(0)) }, Charsets.UTF_8) }?.let { runCatching { JSONObject(it).optString("error") }.getOrNull() }
                throw Failure(c.responseCode, message?.takeIf { it.isNotBlank() } ?: "Server request failed (${c.responseCode})")
            }
        }
        private fun request(url: String, method: String, token: String?, body: String?): String {
            val c = connection(url, method)
            try {
                if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
                if (body != null) {
                    val bytes = body.toByteArray(); c.setRequestProperty("Content-Type", "application/json")
                    c.doOutput = true; c.setFixedLengthStreamingMode(bytes.size); c.outputStream.use { it.write(bytes) }
                }
                checkResponse(c)
                return c.inputStream.use { input ->
                    val out = java.io.ByteArrayOutputStream(); val bytes = ByteArray(65536)
                    while (true) {
                        val count = input.read(bytes); if (count < 0) break
                        check(out.size().toLong() + count <= 110L * 1024 * 1024) { "Response exceeds supported size" }; out.write(bytes, 0, count)
                    }
                    out.toString("UTF-8")
                }
            } finally { c.disconnect() }
        }
    }
}
