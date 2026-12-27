package com.mobinsharifi.arazo

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

internal data class BrowserSessionTab(
    val url: String,
    val title: String
)

internal data class BrowserSessionSnapshot(
    val tabs: List<BrowserSessionTab>,
    val currentIndex: Int
)

/**
 * Persists only the URLs and titles of open tabs. WebView instances, cookies,
 * form data and navigation history are deliberately not serialized.
 */
internal class BrowserSessionStore(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun save(tabs: List<BrowserSessionTab>, currentIndex: Int) {
        val retained = tabs.takeLast(MAX_TABS)
        if (retained.isEmpty()) {
            clear()
            return
        }

        val offset = (tabs.size - retained.size).coerceAtLeast(0)
        val selected = (currentIndex - offset).coerceIn(0, retained.lastIndex)
        val array = JSONArray()
        retained.forEach { tab ->
            val url = tab.url.take(MAX_URL_LENGTH)
            if (url.isNotBlank() && !isRestorableUrl(url)) {
                array.put(JSONObject().put("url", "").put("title", "برگهٔ جدید"))
            } else {
                array.put(
                    JSONObject()
                        .put("url", url)
                        .put("title", tab.title.take(MAX_TITLE_LENGTH).ifBlank { "برگهٔ جدید" })
                )
            }
        }
        preferences.edit()
            .putString(KEY_TABS, array.toString())
            .putInt(KEY_CURRENT_INDEX, selected)
            .apply()
    }

    fun load(): BrowserSessionSnapshot {
        val raw = preferences.getString(KEY_TABS, null) ?: return BrowserSessionSnapshot(emptyList(), 0)
        if (raw.length > MAX_SERIALIZED_BYTES) {
            clear()
            return BrowserSessionSnapshot(emptyList(), 0)
        }

        return try {
            val array = JSONArray(raw)
            val requestedIndex = preferences.getInt(KEY_CURRENT_INDEX, 0)
            val restored = ArrayList<BrowserSessionTab>(minOf(array.length(), MAX_TABS))
            var restoredCurrent = -1
            for (index in 0 until minOf(array.length(), MAX_TABS)) {
                val item = array.optJSONObject(index) ?: continue
                val url = item.optString("url").take(MAX_URL_LENGTH)
                if (url.isNotBlank() && !isRestorableUrl(url)) continue
                restored.add(
                    BrowserSessionTab(
                        url = url,
                        title = item.optString("title").take(MAX_TITLE_LENGTH).ifBlank { "برگهٔ جدید" }
                    )
                )
                if (index == requestedIndex) restoredCurrent = restored.lastIndex
            }
            BrowserSessionSnapshot(
                tabs = restored,
                currentIndex = restoredCurrent.takeIf { it >= 0 } ?: 0
            )
        } catch (_: Exception) {
            clear()
            BrowserSessionSnapshot(emptyList(), 0)
        }
    }

    fun clear() {
        preferences.edit().remove(KEY_TABS).remove(KEY_CURRENT_INDEX).apply()
    }

    private fun isRestorableUrl(value: String): Boolean {
        if (value.equals("about:blank", ignoreCase = true)) return true
        if (value.any { it.isISOControl() }) return false
        return runCatching {
            val uri = URI(value)
            val scheme = uri.scheme?.lowercase()
            (scheme == "http" || scheme == "https") &&
                !uri.host.isNullOrBlank() &&
                uri.rawUserInfo == null
        }.getOrDefault(false)
    }

    private companion object {
        const val PREFERENCES_NAME = "arazo_browser_session"
        const val KEY_TABS = "tabs"
        const val KEY_CURRENT_INDEX = "current_index"
        const val MAX_TABS = 8
        const val MAX_URL_LENGTH = 4096
        const val MAX_TITLE_LENGTH = 120
        const val MAX_SERIALIZED_BYTES = 64 * 1024
    }
}
