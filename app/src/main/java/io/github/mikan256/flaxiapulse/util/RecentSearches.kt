package io.github.mikan256.flaxiapulse.util

import android.content.Context
import io.github.mikan256.flaxiapulse.data.api.FlaxiaJson
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer

/**
 * Persistent recent-search history stored in a dedicated preferences file
 * (`flaxia_search_prefs`). Entries are trimmed, non-blank, newest first,
 * de-duplicated exactly (case-sensitive), and capped at [MAX_ENTRIES].
 */
class RecentSearchesStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun load(): List<String> = decodeHistory(prefs.getString(KEY_HISTORY, null))

    @Synchronized
    fun add(query: String) {
        val updated = updateHistory(load(), query)
        prefs.edit().putString(KEY_HISTORY, encodeHistory(updated)).apply()
    }

    @Synchronized
    fun remove(query: String) {
        val target = query.trim()
        val updated = load().filterNot { it == target }
        prefs.edit().putString(KEY_HISTORY, encodeHistory(updated)).apply()
    }

    @Synchronized
    fun clear() {
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    companion object {
        const val PREFS_NAME = "flaxia_search_prefs"
        const val KEY_HISTORY = "recent_searches"
        const val MAX_ENTRIES = 10

        private val stringListSerializer = ListSerializer(String.serializer())

        fun encodeHistory(entries: List<String>): String =
            FlaxiaJson.encodeToString(stringListSerializer, entries)

        fun decodeHistory(raw: String?): List<String> {
            if (raw.isNullOrBlank()) return emptyList()
            val decoded = runCatching {
                FlaxiaJson.decodeFromString(stringListSerializer, raw)
            }.getOrNull() ?: return emptyList()
            return normalizeHistory(decoded)
        }

        fun updateHistory(current: List<String>, query: String): List<String> {
            val normalized = normalizeHistory(current)
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return normalized
            return (listOf(trimmed) + normalized.filterNot { it == trimmed }).take(MAX_ENTRIES)
        }

        private fun normalizeHistory(entries: List<String>): List<String> =
            entries.asSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(MAX_ENTRIES)
                .toList()
    }
}
