package com.aj.apps.journal

import com.aj.apps.shared.NativeCredentials
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class JournalHttp(private val account: NativeCredentials.Account) {
    class Failure(val status: Int, message: String) : IOException(message)
    fun call(method: String, path: String, body: JSONObject? = null): String = request("${account.server}/api/native/$path", method, account.token, body?.toString()?.toByteArray())
    fun json(method: String, path: String, body: JSONObject? = null) = JSONObject(call(method, path, body))
    fun upload(url: String, file: File, mime: String) {
        connection(url, "PUT").let { connection ->
            try {
                connection.setRequestProperty("Content-Type", mime)
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(file.length())
                file.inputStream().use { input -> connection.outputStream.use { input.copyTo(it) } }
                checkResponse(connection)
            } finally { connection.disconnect() }
        }
    }
    fun download(url: String, destination: File, expected: Long) {
        require(expected in 1..25_000_000) { "Unsupported media size" }
        val part = File(destination.path + ".part")
        val connection = connection(url, "GET")
        try {
            checkResponse(connection)
            var total = 0L
            part.outputStream().use { output -> connection.inputStream.use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    check(total <= expected) { "Media exceeds expected size" }
                    output.write(buffer, 0, count)
                }
                output.fd.sync()
            } }
            check(total == expected) { "Media download incomplete" }
            check(part.renameTo(destination)) { "Could not save downloaded media" }
        } finally { connection.disconnect(); part.delete() }
    }
    companion object {
        fun exchange(server: String, body: JSONObject): JSONObject = JSONObject(request("$server/api/native/exchange", "POST", null, body.toString().toByteArray()))
        private fun connection(url: String, method: String): HttpURLConnection {
            val target = URL(url)
            require(target.protocol == "https" && target.userInfo == null) { "HTTPS is required" }
            return (target.openConnection() as HttpURLConnection).apply {
                requestMethod = method; connectTimeout = 15_000; readTimeout = 45_000; instanceFollowRedirects = false
            }
        }
        private fun checkResponse(connection: HttpURLConnection) {
            val code = connection.responseCode
            if (code !in 200..299) throw Failure(code, "Server request failed ($code)")
        }
        private fun request(url: String, method: String, token: String?, bytes: ByteArray?): String {
            val connection = connection(url, method)
            try {
                if (token != null) connection.setRequestProperty("Authorization", "Bearer $token")
                if (bytes != null) {
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.doOutput = true
                    connection.setFixedLengthStreamingMode(bytes.size)
                    connection.outputStream.use { it.write(bytes) }
                }
                checkResponse(connection)
                connection.inputStream.use { input ->
                    val bytesOut = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        check(bytesOut.size() + count <= 32 * 1024 * 1024) { "Server response too large" }
                        bytesOut.write(buffer, 0, count)
                    }
                    return bytesOut.toString("UTF-8")
                }
            } finally { connection.disconnect() }
        }
    }
}
