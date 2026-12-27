package com.mobinsharifi.arazo

import android.content.Context
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BrowserSessionActivityInstrumentedTest : BrowserInstrumentedTestBase() {
    private val context by lazy { ApplicationProvider.getApplicationContext<Context>() }
    private val store by lazy { BrowserSessionStore(context) }
    private val uiStore by lazy { BrowserUiSettingsStore(context) }

    @Before
    fun prepareRestoreSession() {
        store.clear()
        uiStore.saveJson("""{"startupBehavior":"restore"}""")
    }

    @After
    fun cleanup() {
        store.clear()
        uiStore.saveJson("{}")
    }

    @Test
    fun restoresTheSelectedOpenTabThroughTheHtmlChrome() {
        store.save(
            listOf(
                BrowserSessionTab("https://example.com/first", "First"),
                BrowserSessionTab("https://example.org/selected", "Selected")
            ),
            1
        )
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val snapshot = scenario.awaitChromeSnapshot {
                it.tabsCount() == 2 &&
                    it.optJSONArray("tabs")?.optJSONObject(1)?.optString("url") == "https://example.org/selected"
            }
            assertEquals(2, snapshot.tabsCount())
            assertEquals(
                "https://example.org/selected",
                snapshot.getJSONArray("tabs").getJSONObject(1).getString("url")
            )
            val active = snapshot.getJSONArray("tabs").getJSONObject(1)
            assertEquals(snapshot.getLong("activeId"), active.getLong("id"))
            assertFalse(active.getBoolean("isHome"))
        }
    }

    @Test
    fun defaultHomeDoesNotShowAnHttpsSecurityBadge() {
        uiStore.saveJson("{}")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val snapshot = scenario.awaitChromeSnapshot()
            val tab = snapshot.getJSONArray("tabs").getJSONObject(0)
            assertTrue(tab.getBoolean("isHome"))
            assertEquals("", tab.getString("url"))
            assertEquals("ARAZO", scenario.evaluateChrome("document.querySelector('#addressBadge').textContent"))
        }
    }
}
