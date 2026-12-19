package com.aj.apps.library

import org.json.JSONObject
import java.io.File
import java.text.Normalizer
import java.util.Locale

object LibraryDictionary {
    fun lookup(store: LibraryStore, language: String, word: String): String {
        require(word.length <= 150 && !word.trim().contains(Regex("\\s"))) { "Select one word to look up" }
        val account = store.account()
        val file = File(store.directory(account.scope), "dictionary-${if (language == "Malayalam") "ml" else "en"}.json")
        if (!file.isFile) LibraryHttp(account).download("${account.server}/dictionaries/${file.name.removePrefix("dictionary-")}", file, 40L * 1024 * 1024)
        val dictionary = JSONObject(file.readText())
        val key = Normalizer.normalize(word, Normalizer.Form.NFC).trim().lowercase(Locale.ROOT).replace(Regex("^[^\\p{L}\\p{M}\\p{N}]+|[^\\p{L}\\p{M}\\p{N}]+$"), "")
        return dictionary.optString(key).ifBlank { "No $language definition found for this word." }
    }
}
