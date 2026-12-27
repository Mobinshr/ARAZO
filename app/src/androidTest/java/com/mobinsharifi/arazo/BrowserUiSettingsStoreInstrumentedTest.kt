package com.mobinsharifi.arazo

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

class BrowserUiSettingsStoreInstrumentedTest : BrowserInstrumentedTestBase() {
    private val context by lazy { ApplicationProvider.getApplicationContext<Context>() }
    private val settingsPrefs by lazy {
        context.getSharedPreferences("arazo_html_chrome_settings", Context.MODE_PRIVATE)
    }
    private val legacyUiPrefs by lazy {
        context.getSharedPreferences("arazo_ui_preferences", Context.MODE_PRIVATE)
    }
    private val browserDataPrefs by lazy {
        context.getSharedPreferences("arazo_browser_data", Context.MODE_PRIVATE)
    }

    @Before
    fun clearPreferencesBeforeTest() {
        settingsPrefs.edit().clear().commit()
        legacyUiPrefs.edit().clear().commit()
        browserDataPrefs.edit().clear().commit()
    }

    @After
    fun clearPreferencesAfterTest() {
        settingsPrefs.edit().clear().commit()
        legacyUiPrefs.edit().clear().commit()
        browserDataPrefs.edit().clear().commit()
    }

    @Test
    fun migratesLegacyBottomBarAndSearchEngineSettingsOnce() {
        legacyUiPrefs.edit().putBoolean("hide_bottom_bar", true).commit()
        browserDataPrefs.edit().putString("search_engine", BrowserSearchEngine.BING.name).commit()

        val store = BrowserUiSettingsStore(context)
        val migrated = JSONObject(store.loadJson())

        assertFalse(migrated.getBoolean("showStatusBar"))
        assertEquals("bing", migrated.getString("searchEngine"))

        legacyUiPrefs.edit().putBoolean("hide_bottom_bar", false).commit()
        browserDataPrefs.edit().putString("search_engine", BrowserSearchEngine.GOOGLE.name).commit()

        val loadedAgain = JSONObject(store.loadJson())
        assertFalse(loadedAgain.getBoolean("showStatusBar"))
        assertEquals("bing", loadedAgain.getString("searchEngine"))
    }
}
