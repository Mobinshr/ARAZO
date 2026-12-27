package com.mobinsharifi.arazo

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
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
    fun legacyBottomBarPreferenceNeverHidesTheBrowserStatusStrip() {
        legacyUiPrefs.edit().putBoolean("hide_bottom_bar", true).commit()
        browserDataPrefs.edit().putString("search_engine", BrowserSearchEngine.BING.name).commit()

        val store = BrowserUiSettingsStore(context)
        val migrated = JSONObject(store.loadJson())

        assertEquals(true, migrated.getBoolean("showStatusBar"))
        assertEquals("bing", migrated.getString("searchEngine"))

        legacyUiPrefs.edit().putBoolean("hide_bottom_bar", false).commit()
        browserDataPrefs.edit().putString("search_engine", BrowserSearchEngine.GOOGLE.name).commit()

        val loadedAgain = JSONObject(store.loadJson())
        assertEquals(true, loadedAgain.getBoolean("showStatusBar"))
        assertEquals("bing", loadedAgain.getString("searchEngine"))
    }

    @Test
    fun repairsTheIncorrectV300StatusBarMigrationOnlyOnce() {
        settingsPrefs.edit()
            .putString("settings_json", """{"showStatusBar":false,"searchEngine":"bing"}""")
            .commit()
        val store = BrowserUiSettingsStore(context)

        val repaired = JSONObject(store.loadJson())
        assertEquals(true, repaired.getBoolean("showStatusBar"))
        assertEquals("bing", repaired.getString("searchEngine"))

        val intentionallyHidden = JSONObject(store.saveJson("""{"showStatusBar":false}"""))
        assertEquals(false, intentionallyHidden.getBoolean("showStatusBar"))

        val loadedAgain = JSONObject(store.loadJson())
        assertEquals(false, loadedAgain.getBoolean("showStatusBar"))
    }
}
