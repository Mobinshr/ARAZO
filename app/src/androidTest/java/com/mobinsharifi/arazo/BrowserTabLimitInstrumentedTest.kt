package com.mobinsharifi.arazo

import android.content.Context
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BrowserTabLimitInstrumentedTest : BrowserInstrumentedTestBase() {
    private val context by lazy { ApplicationProvider.getApplicationContext<Context>() }
    private val store by lazy { BrowserSessionStore(context) }
    private val uiStore by lazy { BrowserUiSettingsStore(context) }

    @Before
    fun clearSavedSession() {
        store.clear()
        uiStore.saveJson("{}")
    }

    @After
    fun clearSavedSessionAfterTest() {
        store.clear()
        uiStore.saveJson("{}")
    }

    @Test
    fun browserNeverCreatesMoreThanEightConcurrentTabs() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.awaitChromeSnapshot()
            repeat(MainActivity.MAX_TABS - 1) {
                scenario.clickChrome("btnNewTab")
                scenario.awaitTabCount(it + 2)
            }
            assertEquals(MainActivity.MAX_TABS, scenario.awaitTabCount(MainActivity.MAX_TABS).tabsCount())
            scenario.clickChrome("btnNewTab")
            assertEquals(
                MainActivity.MAX_TABS,
                scenario.awaitChromeSnapshot().tabsCount()
            )
        }
    }
}
