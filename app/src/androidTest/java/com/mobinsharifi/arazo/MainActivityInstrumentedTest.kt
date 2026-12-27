package com.mobinsharifi.arazo

import android.content.Context
import android.view.ViewGroup
import android.webkit.WebView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityInstrumentedTest : BrowserInstrumentedTestBase() {
    private val context by lazy { ApplicationProvider.getApplicationContext<Context>() }
    private val sessionStore by lazy { BrowserSessionStore(context) }
    private val uiStore by lazy { BrowserUiSettingsStore(context) }
    private val browserStorage by lazy { BrowserStorage(context) }

    @Before
    fun resetBrowserState() {
        sessionStore.clear()
        uiStore.saveJson("{}")
        browserStorage.setSearchEngine(BrowserSearchEngine.GOOGLE)
    }

    @After
    fun clearBrowserState() {
        sessionStore.clear()
        uiStore.saveJson("{}")
        browserStorage.setSearchEngine(BrowserSearchEngine.GOOGLE)
    }

    @Test
    fun launchesResponsiveHtmlChromeAboveNativeWebView() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val snapshot = scenario.awaitChromeSnapshot()
            assertTrue(snapshot.optBoolean("ready"))
            assertEquals(1, snapshot.tabsCount())
            assertEquals("dark", snapshot.getJSONObject("settings").getString("theme"))
            assertEquals(7, snapshot.getJSONArray("sections").length())
            assertTrue(snapshot.getJSONObject("viewport").getDouble("width") > 0.0)
            assertTrue(snapshot.getJSONObject("viewport").getDouble("height") > 0.0)

            scenario.runOnMainActivity { activity ->
                val root = activity.findViewById<ViewGroup>(R.id.browser_content)
                val chrome = activity.findViewById<BrowserChromeWebView>(R.id.browser_chrome)
                assertNotNull(root)
                assertNotNull(chrome)
                assertTrue(chrome.settings.javaScriptEnabled)
                assertFalse(chrome.settings.domStorageEnabled)
                assertTrue(chrome.settings.blockNetworkLoads)
                assertTrue("Native browser WebView should be layered beneath HTML chrome", root.childCount >= 2)
                assertTrue(root.indexOfChild(chrome) > 0)
                assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, root.layoutParams.width)
            }
        }
    }

    @Test
    fun settingsModalAndThemeSelectionPersistAcrossActivityRecreation() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.awaitChromeSnapshot()
            scenario.clickChrome("btnSettings")
            assertTrue(scenario.awaitChromeSnapshot { it.optBoolean("settingsOpen") }.optBoolean("settingsOpen"))

            scenario.evaluateChrome(
                "document.querySelector('#settingTheme button[data-value=light]').click(); 'changed'"
            )
            assertEquals(
                "light",
                scenario.awaitChromeSnapshot { it.getJSONObject("settings").optString("theme") == "light" }
                    .getJSONObject("settings").getString("theme")
            )

            scenario.recreate()
            val restored = scenario.awaitChromeSnapshot()
            assertEquals("light", restored.getJSONObject("settings").getString("theme"))
            assertFalse(restored.optBoolean("settingsOpen"))
        }
    }

    @Test
    fun tabCreationAndSelectionUseNativeBrowserSessions() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val initial = scenario.awaitChromeSnapshot()
            val originalId = initial.getLong("activeId")

            scenario.clickChrome("btnNewTab")
            val second = scenario.awaitTabCount(2)
            val secondId = second.getLong("activeId")
            assertTrue(secondId != originalId)

            scenario.clickChrome("btnTabCount")
            assertTrue(scenario.awaitChromeSnapshot { it.optBoolean("tabsOpen") }.optBoolean("tabsOpen"))
            scenario.evaluateChrome("var item=document.querySelector('.tab-item'); if(item){item.click();} 'selected'")
            val selected = scenario.awaitChromeSnapshot {
                it.optLong("activeId") == originalId && !it.optBoolean("tabsOpen")
            }
            assertEquals(originalId, selected.getLong("activeId"))
            assertEquals(2, selected.tabsCount())
        }
    }

    @Test
    fun searchEngineAndAppearanceControlsExposeTheExpectedChoices() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val initial = scenario.awaitChromeSnapshot()
            assertEquals("google", initial.getJSONObject("settings").getString("searchEngine"))
            scenario.clickChrome("btnSettings")
            scenario.awaitChromeSnapshot { it.optBoolean("settingsOpen") }
            val wikipediaOptionExists = scenario.evaluateChrome(
                "document.querySelector('#settingSearch option[value=wikipedia]') !== null"
            ) as? Boolean ?: false
            assertTrue(wikipediaOptionExists)
            scenario.evaluateChrome(
                "document.querySelector('#settingSearch').value='wikipedia';document.querySelector('#settingSearch').dispatchEvent(new Event('change'));'changed'"
            )
            val updated = scenario.awaitChromeSnapshot {
                it.getJSONObject("settings").optString("searchEngine") == "wikipedia"
            }
            assertEquals("wikipedia", updated.getJSONObject("settings").getString("searchEngine"))
            assertEquals(6, updated.optInt("accents"))
        }
    }
}
