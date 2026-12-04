package com.filmritual.camera

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

internal data class QuickSetup(val name: String, val medium: RecordingMedium, val model: String, val filmKey: String,
    val settings: Map<String, String> = emptyMap())

internal class QuickSetupLibrary(private val preferences: SharedPreferences) {
    var slots by mutableStateOf(read())
        private set
    private fun read(): List<QuickSetup?> {
        val array = runCatching { JSONArray(preferences.getString("quick-setups-v1", "[]")) }.getOrNull()
        return List(4) { index -> runCatching {
            val j = array?.optJSONObject(index) ?: return@runCatching null
            val fields = j.optJSONObject("settings")
            QuickSetup(j.getString("name"), RecordingMedium.valueOf(j.getString("medium")), j.getString("model"), j.getString("filmKey"),
                fields?.keys()?.asSequence()?.associateWith { fields.getString(it) }.orEmpty())
        }.getOrNull() }
    }
    private fun write(next: List<QuickSetup?>) {
        require(next.size == 4)
        slots = next
        val array = JSONArray()
        next.forEach { value -> array.put(value?.let { JSONObject().apply {
            put("name", it.name); put("medium", it.medium.name); put("model", it.model); put("filmKey", it.filmKey)
            put("settings", JSONObject(it.settings))
        } } ?: JSONObject.NULL) }
        preferences.edit().putString("quick-setups-v1", array.toString()).apply()
    }
    fun save(index: Int, setup: QuickSetup) {
        require(index in 0..3)
        write(slots.toMutableList().apply { set(index, setup.copy(name = setup.name.trim().take(32).ifBlank { "C${index + 1}" }, settings = setup.settings.toMap())) })
    }
    fun rename(index: Int, name: String) { slots.getOrNull(index)?.let { save(index, it.copy(name = name)) } }
    fun clear(index: Int) { require(index in 0..3); write(slots.toMutableList().apply { set(index, null) }) }
}
