package com.filmritual.camera

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

internal enum class LookOrder(val title: String) { FAVORITES("收藏优先"), FREQUENT("常用优先"), CUSTOM("自定义"), ORIGINAL("原始顺序") }
internal data class LookOrganization(val favorites: Set<String> = emptySet(), val uses: Map<String, Long> = emptyMap(),
    val order: List<String> = emptyList(), val mode: LookOrder = LookOrder.FAVORITES)

internal class LookArrangement(private val preferences: SharedPreferences) {
    var state by mutableStateOf(read())
        private set
    private fun read(): LookOrganization = runCatching {
        val j = JSONObject(preferences.getString("look-organization-v1", "{}") ?: "{}")
        fun strings(name: String): List<String> = j.optJSONArray(name)?.let { a -> (0 until a.length()).map { a.getString(it) }.distinct() }.orEmpty()
        val uses = j.optJSONObject("uses")?.let { u -> u.keys().asSequence().associateWith { u.optLong(it, 0).coerceAtLeast(0) } }.orEmpty()
        LookOrganization(strings("favorites").toSet(), uses, strings("order"), LookOrder.entries.firstOrNull { it.name == j.optString("mode") } ?: LookOrder.FAVORITES)
    }.getOrDefault(LookOrganization())
    private fun save(value: LookOrganization) {
        state = value
        preferences.edit().putString("look-organization-v1", JSONObject().apply {
            put("favorites", JSONArray(value.favorites.toList())); put("uses", JSONObject(value.uses));
            put("order", JSONArray(value.order)); put("mode", value.mode.name)
        }.toString()).apply()
    }
    // A formerly imported CUBE can now have a permanent key on the same shelf.
    fun adoptBundledLooks(resolve: (String) -> String?) {
        val old = state
        val aliases = (old.favorites + old.order + old.uses.keys)
            .filter { it.startsWith("user-") }
            .mapNotNull { key -> resolve(key)?.takeIf { it != key }?.let { key to it } }
            .toMap()
        if (aliases.isEmpty()) return
        fun canonical(key: String) = aliases[key] ?: key
        val counts = old.uses.toMutableMap()
        for ((key, target) in aliases) {
            val uses = counts.remove(key) ?: continue
            counts[target] = (counts[target] ?: 0L).coerceAtMost(1_000_000_000L) +
                uses.coerceAtMost(1_000_000_000L)
        }
        save(old.copy(favorites = old.favorites.map(::canonical).toSet(),
            order = old.order.map(::canonical).distinct(), uses = counts))
    }
    fun starred(key: String) = key in state.favorites
    fun toggleStar(key: String) = save(state.copy(favorites = if (starred(key)) state.favorites - key else state.favorites + key))
    fun used(key: String) = save(state.copy(uses = state.uses + (key to ((state.uses[key] ?: 0L).coerceIn(0L, 999_999_999L) + 1))))
    fun <T> sort(values: List<T>, key: (T) -> String): List<T> {
        val snapshot = state
        val positions = snapshot.order.withIndex().associate { it.value to it.index }
        return when (snapshot.mode) {
            LookOrder.FAVORITES -> values.sortedBy { key(it) !in snapshot.favorites }
            LookOrder.FREQUENT -> values.sortedWith(compareByDescending<T> { snapshot.uses[key(it)] ?: 0L }.thenBy { key(it) !in snapshot.favorites })
            LookOrder.CUSTOM -> values.sortedBy { positions[key(it)] ?: Int.MAX_VALUE }
            LookOrder.ORIGINAL -> values
        }
    }
    fun choose(mode: LookOrder, known: List<String>) {
        val initial = if (mode == LookOrder.CUSTOM && state.order.isEmpty()) sort(known.distinct()) { it } else state.order
        save(state.copy(mode = mode, order = initial))
    }
    fun move(key: String, delta: Int, known: List<String>) {
        val ordered = sort(known.distinct()) { it }.toMutableList()
        val old = ordered.indexOf(key); if (old < 0) return
        val next = (old + delta).coerceIn(0, ordered.lastIndex)
        ordered.removeAt(old); ordered.add(next, key)
        save(state.copy(mode = LookOrder.CUSTOM, order = ordered))
    }
    fun first(key: String, known: List<String>) {
        val ordered = sort(known.distinct()) { it }.toMutableList(); if (!ordered.remove(key)) return
        ordered.add(0, key); save(state.copy(mode = LookOrder.CUSTOM, order = ordered))
    }
}
