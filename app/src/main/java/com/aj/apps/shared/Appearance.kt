package com.aj.apps.shared

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map

enum class Appearance { System, Light, Dark;
    fun isDark(systemDark: Boolean) = this == Dark || (this == System && systemDark)
    companion object { fun restore(value: String?) = entries.firstOrNull { it.name == value } ?: System }
}
private val Context.appearanceStore by preferencesDataStore("appearance")
class AppearanceStore(context: Context) {
    private val store = context.applicationContext.appearanceStore
    private val key = stringPreferencesKey("appearance")
    val appearance = store.data.map { Appearance.restore(it[key]) }
    suspend fun set(value: Appearance) { store.edit { it[key] = value.name } }
}
