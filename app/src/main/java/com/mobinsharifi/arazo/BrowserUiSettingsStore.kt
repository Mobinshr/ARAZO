package com.mobinsharifi.arazo

import android.content.Context
import org.json.JSONObject

/**
 * Persists the HTML chrome preferences in the app's private SharedPreferences.
 * Only known settings and bounded values are retained.
 */
internal class BrowserUiSettingsStore(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun loadJson(): String {
        val stored = preferences.getString(KEY_SETTINGS, null)
        val raw = stored ?: runCatching {
            JSONObject(DEFAULT_SETTINGS)
                .put("searchEngine", BrowserStorage(appContext).searchEngine().name.lowercase())
                .toString()
        }.getOrDefault(DEFAULT_SETTINGS)
        val sanitized = sanitize(raw)
        val schemaVersion = preferences.getInt(KEY_SCHEMA_VERSION, 0)
        // v3.0.0 incorrectly mapped the removed native bottom bar to the HTML status strip.
        // Reset that derived value once; the new settings screen owns it from this schema onward.
        val migrated = if (schemaVersion < SETTINGS_SCHEMA_VERSION) {
            runCatching { JSONObject(sanitized).put("showStatusBar", true).toString() }
                .getOrDefault(DEFAULT_SETTINGS)
        } else sanitized
        val safe = sanitize(migrated)
        preferences.edit()
            .putString(KEY_SETTINGS, safe)
            .putInt(KEY_SCHEMA_VERSION, SETTINGS_SCHEMA_VERSION)
            .apply()
        return safe
    }

    fun saveJson(raw: String): String {
        val safe = sanitize(raw)
        preferences.edit()
            .putString(KEY_SETTINGS, safe)
            .putInt(KEY_SCHEMA_VERSION, SETTINGS_SCHEMA_VERSION)
            .apply()
        return safe
    }

    private fun sanitize(raw: String): String {
        if (raw.length > MAX_SETTINGS_LENGTH) return DEFAULT_SETTINGS
        return runCatching {
            val input = JSONObject(raw)
            val output = JSONObject()
            output.put("startupBehavior", input.optString("startupBehavior").takeIf { it in setOf("home", "restore", "blank") } ?: "home")
            output.put("newTabBehavior", input.optString("newTabBehavior").takeIf { it in setOf("home", "blank", "custom") } ?: "home")
            output.put("newTabCustomUrl", input.optString("newTabCustomUrl").take(MAX_URL_LENGTH))
            output.put("homePage", input.optString("homePage", "arazo://home").take(MAX_URL_LENGTH).ifBlank { "arazo://home" })
            output.put("theme", input.optString("theme").takeIf { it in setOf("dark", "light") } ?: "dark")
            output.put("accent", input.optString("accent").takeIf { it in ACCENTS } ?: "indigo")
            output.put("density", input.optString("density").takeIf { it in setOf("compact", "normal", "comfortable") } ?: "normal")
            output.put("pageZoom", input.optInt("pageZoom", 100).coerceIn(80, 150).let { it - (it % 5) })
            output.put("animations", input.optBoolean("animations", true))
            output.put("showStatusBar", input.optBoolean("showStatusBar", true))
            output.put("showTabCounter", input.optBoolean("showTabCounter", true))
            output.put("searchEngine", input.optString("searchEngine").takeIf { it in SEARCH_ENGINES } ?: "google")
            output.put("tabCloseWarning", input.optBoolean("tabCloseWarning", false))
            output.put("tabPanelHeight", input.optInt("tabPanelHeight", 430).coerceIn(260, 520).let { 260 + ((it - 260) / 20) * 20 })
            output.put("keyboardShortcuts", input.optBoolean("keyboardShortcuts", true))
            output.put("developerMode", input.optBoolean("developerMode", false))
            output.toString()
        }.getOrDefault(DEFAULT_SETTINGS)
    }

    private companion object {
        const val PREFERENCES_NAME = "arazo_html_chrome_settings"
        const val KEY_SETTINGS = "settings_json"
        const val KEY_SCHEMA_VERSION = "settings_schema_version"
        const val SETTINGS_SCHEMA_VERSION = 2
        const val MAX_SETTINGS_LENGTH = 8 * 1024
        const val MAX_URL_LENGTH = 2048
        val ACCENTS = setOf("indigo", "blue", "green", "orange", "pink", "purple")
        val SEARCH_ENGINES = setOf("google", "bing", "duckduckgo", "wikipedia")
        const val DEFAULT_SETTINGS = """{"startupBehavior":"home","newTabBehavior":"home","newTabCustomUrl":"","homePage":"arazo://home","theme":"dark","accent":"indigo","density":"normal","pageZoom":100,"animations":true,"showStatusBar":true,"showTabCounter":true,"searchEngine":"google","tabCloseWarning":false,"tabPanelHeight":430,"keyboardShortcuts":true,"developerMode":false}"""
    }
}
