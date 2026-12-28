package com.mobinsharifi.arazo

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BrowserSessionStoreInstrumentedTest : BrowserInstrumentedTestBase() {
    private val store: BrowserSessionStore by lazy {
        BrowserSessionStore(ApplicationProvider.getApplicationContext<Context>())
    }

    @Before
    fun clearBefore() { store.clear() }

    @After
    fun clearAfter() { store.clear() }

    @Test
    fun persistsTabsAndSelectedTabAcrossStoreInstances() {
        store.save(
            listOf(
                BrowserSessionTab("https://example.com", "Example"),
                BrowserSessionTab("", "New tab")
            ),
            1
        )
        val restored = BrowserSessionStore(
            ApplicationProvider.getApplicationContext<Context>()
        ).load()
        assertEquals(2, restored.tabs.size)
        assertEquals(1, restored.currentIndex)
        assertEquals("https://example.com", restored.tabs[0].url)
        assertEquals("", restored.tabs[1].url)
    }

    @Test
    fun limitsRestoredTabsToEightAndRejectsCredentialUrls() {
        store.save(
            (1..12).map { BrowserSessionTab("https://user:pass@example.com/$it", "Tab $it") } +
                (1..10).map { BrowserSessionTab("https://example.com/$it", "Safe $it") },
            19
        )
        val restored = store.load()
        assertEquals(8, restored.tabs.size)
        assertTrue(restored.tabs.all { it.url.startsWith("https://example.com/") })
        assertEquals(5, restored.currentIndex)
    }
}
