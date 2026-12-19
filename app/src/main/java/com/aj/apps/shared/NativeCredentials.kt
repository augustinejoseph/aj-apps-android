package com.aj.apps.shared

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.net.URI
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class NativeCredentials(context: Context, private val module: String = "journal") {
    private val preferences = context.getSharedPreferences("$module-credentials", Context.MODE_PRIVATE)
    data class Account(val server: String, val email: String, val accountId: String, val token: String, val expiresAt: String = "") {
        val scope: String get() = hash("$server|$accountId")
    }
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return (store.getKey("$module-device", null) as? SecretKey) ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder("$module-device", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    private fun read(name: String): JSONObject? {
        val encoded = preferences.getString(name, null) ?: return null
        val bytes = Base64.decode(encoded, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        return JSONObject(String(cipher.doFinal(bytes.copyOfRange(12, bytes.size)), Charsets.UTF_8))
    }
    private fun write(name: String, value: JSONObject) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        check(preferences.edit().putString(name, Base64.encodeToString(cipher.iv + cipher.doFinal(value.toString().toByteArray()), Base64.NO_WRAP)).commit()) { "Could not save credentials" }
    }
    fun account(): Account? = read("account")?.let { Account(it.getString("server"), it.getString("email"), it.getString("accountId"), it.getString("token"), it.optString("expiresAt")) }
    fun save(server: String, result: JSONObject) {
        require(result.getString("audience") == "aj-$module")
        write("account", JSONObject().put("server", server).put("email", result.getString("email")).put("accountId", result.getString("accountId")).put("token", result.getString("token")).put("expiresAt", result.getString("expiresAt")))
        preferences.edit().remove("pending").commit()
    }
    fun rotated(account: Account, result: JSONObject): Account {
        val stored = read("account") ?: error("Connection was removed")
        check(stored.getString("token") == account.token) { "Connection changed during rotation" }
        stored.put("token", result.getString("token")).put("expiresAt", result.getString("expiresAt"))
        write("account", stored)
        return checkNotNull(this.account())
    }
    fun clear() { check(preferences.edit().remove("account").remove("pending").commit()) }
    fun pending(): JSONObject? = read("pending")
    fun connect(serverInput: String): String {
        val server = serverUrl(serverInput)
        val verifier = random()
        val state = random()
        val challenge = Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()), Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        write("pending", JSONObject().put("server", server).put("verifier", verifier).put("state", state))
        return "$server/native/connect?challenge=$challenge&state=$state"
    }
    companion object {
        fun serverUrl(input: String): String {
            val uri = URI(input.trim().trimEnd('/'))
            require(uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null && uri.query == null && uri.fragment == null && uri.path.isNullOrEmpty()) { "Enter the server’s HTTPS origin, for example https://journal.example.com" }
            return uri.toString()
        }
        fun hash(value: String) = MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
        private fun random(): String = Base64.encodeToString(ByteArray(32).apply { SecureRandom().nextBytes(this) }, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }
}
