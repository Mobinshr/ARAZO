package com.mobinsharifi.arazo

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

internal data class BrowserEntry(
    val title: String,
    val url: String,
    val timestamp: Long
)

internal class BrowserStorage(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun searchEngine(): BrowserSearchEngine {
        return runCatching {
            BrowserSearchEngine.valueOf(
                preferences.getString(KEY_SEARCH_ENGINE, BrowserSearchEngine.GOOGLE.name)
                    ?: BrowserSearchEngine.GOOGLE.name
            )
        }.getOrDefault(BrowserSearchEngine.GOOGLE)
    }

    fun setSearchEngine(engine: BrowserSearchEngine) {
        preferences.edit().putString(KEY_SEARCH_ENGINE, engine.name).apply()
    }

    fun bookmarks(): List<BrowserEntry> = readEntries(KEY_BOOKMARKS)

    fun history(): List<BrowserEntry> = readEntries(KEY_HISTORY)

    fun homeShortcuts(): List<BrowserEntry> = readEntries(KEY_HOME_SHORTCUTS)

    fun addHomeShortcut(title: String, url: String) {
        val current = homeShortcuts().filterNot { it.url == url }.toMutableList()
        current.add(0, BrowserEntry(title.ifBlank { url }, url, System.currentTimeMillis()))
        writeEntries(KEY_HOME_SHORTCUTS, current.take(MAX_HOME_SHORTCUTS))
    }

    fun removeHomeShortcut(url: String) {
        writeEntries(KEY_HOME_SHORTCUTS, homeShortcuts().filterNot { it.url == url })
    }

    fun isBookmarked(url: String): Boolean = bookmarks().any { it.url == url }

    fun addBookmark(title: String, url: String) {
        val current = bookmarks().filterNot { it.url == url }.toMutableList()
        current.add(0, BrowserEntry(title.ifBlank { url }, url, System.currentTimeMillis()))
        writeEntries(KEY_BOOKMARKS, current.take(MAX_BOOKMARKS))
    }

    fun removeBookmark(url: String) {
        writeEntries(KEY_BOOKMARKS, bookmarks().filterNot { it.url == url })
    }

    fun addHistory(title: String, url: String) {
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) return
        val current = history().filterNot { it.url == url }.toMutableList()
        current.add(0, BrowserEntry(title.ifBlank { url }, url, System.currentTimeMillis()))
        writeEntries(KEY_HISTORY, current.take(MAX_HISTORY))
    }

    fun clearHistory() {
        preferences.edit().remove(KEY_HISTORY).apply()
    }

    fun clearBookmarks() {
        preferences.edit().remove(KEY_BOOKMARKS).apply()
    }

    private fun readEntries(key: String): List<BrowserEntry> {
        val raw = preferences.getString(key, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val url = item.optString("url")
                    if (url.isBlank()) continue
                    add(
                        BrowserEntry(
                            title = item.optString("title").ifBlank { url },
                            url = url,
                            timestamp = item.optLong("timestamp", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            preferences.edit().remove(key).apply()
            emptyList()
        }
    }

    private fun writeEntries(key: String, entries: List<BrowserEntry>) {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject()
                    .put("title", entry.title)
                    .put("url", entry.url)
                    .put("timestamp", entry.timestamp)
            )
        }
        preferences.edit().putString(key, array.toString()).apply()
    }

    companion object {
        private const val PREFERENCES_NAME = "arazo_browser_data"
        private const val KEY_SEARCH_ENGINE = "search_engine"
        private const val KEY_BOOKMARKS = "bookmarks"
        private const val KEY_HISTORY = "history"
        private const val KEY_HOME_SHORTCUTS = "home_shortcuts"
        private const val MAX_BOOKMARKS = 300
        private const val MAX_HISTORY = 500
        private const val MAX_HOME_SHORTCUTS = 16
    }
}
