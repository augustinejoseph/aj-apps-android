package com.aj.apps.library

import com.aj.apps.shared.NativeCredentials
import org.json.JSONObject
import java.io.File
import java.text.Normalizer
import java.util.Locale

object LibraryDictionary {
    private var owner = ""
    private val dictionaries = mutableMapOf<String, JSONObject>()
    fun normalize(word: String) = Normalizer.normalize(word, Normalizer.Form.NFC).trim().lowercase(Locale.ROOT)
        .replace(Regex("^[^\\p{L}\\p{M}\\p{N}]+|[^\\p{L}\\p{M}\\p{N}]+$"), "")

    private fun parse(file: File): JSONObject {
        val raw = JSONObject(file.readText())
        require(raw.length() in 1..200000) { "Invalid dictionary format" }
        val result = JSONObject()
        raw.keys().forEach { word ->
            val key = normalize(word)
            val meaning = raw.get(word)
            require(key.length in 1..150 && meaning is String && meaning.isNotBlank() && meaning.length <= 20000) { "Invalid dictionary entry" }
            result.put(key, (meaning as String).trim())
        }
        return result
    }

    @Synchronized
    fun load(store: LibraryStore, account: NativeCredentials.Account, language: String): JSONObject {
        if (owner != account.scope) { dictionaries.clear(); owner = account.scope }
        dictionaries[language]?.let { return it }
        val code = if (language == "Malayalam") "ml" else "en"
        val file = File(store.directory(account.scope), "dictionary-$code.json")
        val cached = if (file.isFile) runCatching { parse(file) }.getOrNull() else null
        val dictionary = cached ?: run {
            file.delete()
            LibraryHttp(account).download("${account.server}/dictionaries/$code.json", file, 40L * 1024 * 1024)
            try { parse(file) } catch (e: Exception) { file.delete(); throw e }
        }
        dictionaries[language] = dictionary
        return dictionary
    }

    fun lookup(store: LibraryStore, account: NativeCredentials.Account, language: String, selection: String): String? {
        if (selection.length > 150) return null
        return load(store, account, language).optString(normalize(selection)).takeIf { it.isNotBlank() }
    }
}
