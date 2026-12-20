package com.aj.apps.library

import com.aj.apps.shared.NativeCredentials
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale

object LibraryDictionary {
    private var owner = ""
    private val dictionaries = mutableMapOf<String, JSONObject>()
    fun normalize(word: String) = Normalizer.normalize(word, Normalizer.Form.NFC).trim().lowercase(Locale.ROOT)
        .replace(Regex("^[^\\p{L}\\p{M}\\p{N}]+|[^\\p{L}\\p{M}\\p{N}]+$"), "")

    private fun parse(input: String): JSONObject {
        val raw = JSONObject(input)
        require(raw.length() in 1..200000) { "Invalid dictionary format" }
        raw.keys().forEach { word ->
            val meaning = raw.get(word)
            require(word.length in 1..150 && meaning is String && meaning.isNotBlank() && meaning.length <= 20000) { "Invalid dictionary entry" }
        }
        return raw
    }

    @Synchronized
    fun load(store: LibraryStore, account: NativeCredentials.Account, language: String): JSONObject {
        if (owner != account.scope) { dictionaries.clear(); owner = account.scope }
        dictionaries[language]?.let { return it }
        val code = if (language == "Malayalam") "ml" else "en"
        val dictionary = store.context.assets.open("dictionaries/$code.json").bufferedReader().use { input ->
            parse(input.readText())
        }
        dictionaries[language] = dictionary
        return dictionary
    }

    fun lookup(store: LibraryStore, account: NativeCredentials.Account, language: String, selection: String): String? {
        if (selection.length > 150) return null
        return load(store, account, language).optString(normalize(selection)).takeIf { it.isNotBlank() }
    }
}
