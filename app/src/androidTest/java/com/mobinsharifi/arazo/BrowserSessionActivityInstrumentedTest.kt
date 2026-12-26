package com.mobinsharifi.arazo

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test

class BrowserSessionActivityInstrumentedTest {
    private val store: BrowserSessionStore by lazy {
        BrowserSessionStore(ApplicationProvider.getApplicationContext<Context>())
    }

    @Before
    fun clearSessionBeforeTest() { store.clear() }

    @After
    fun clearSessionAfterTest() { store.clear() }

    @Test
    fun restoresTheSelectedOpenTabAfterActivityLaunch() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = BrowserSessionStore(context)
        store.clear()
        store.save(
            listOf(
                BrowserSessionTab("https://example.com/first", "First"),
                BrowserSessionTab("https://example.org/selected", "Selected")
            ),
            1
        )
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    assertEquals("2", activity.findViewById<TextView>(R.id.browser_tabs).text.toString())
                    assertEquals(
                        "https://example.org/selected",
                        activity.findViewById<EditText>(R.id.browser_address).text.toString()
                    )
                    assertEquals(
                        "HTTPS",
                        activity.findViewById<TextView>(R.id.browser_security_status).text.toString()
                    )
                    assertNotNull(activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0))
                }
            }
        } finally {
            store.clear()
        }
    }

    @Test
    fun homePageDoesNotDisplayAFalseSecureConnectionIndicator() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        BrowserSessionStore(context).clear()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertEquals(
                    View.GONE,
                    activity.findViewById<View>(R.id.browser_security_status).visibility
                )
            }
        }
    }
}
