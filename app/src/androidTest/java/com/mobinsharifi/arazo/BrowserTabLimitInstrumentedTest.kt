package com.mobinsharifi.arazo

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BrowserTabLimitInstrumentedTest {
    private val store: BrowserSessionStore by lazy {
        BrowserSessionStore(ApplicationProvider.getApplicationContext<Context>())
    }

    @Before
    fun clearSavedSession() { store.clear() }

    @After
    fun clearSavedSessionAfterTest() { store.clear() }

    @Test
    fun browserNeverCreatesMoreThanEightConcurrentTabs() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
                repeat(MainActivity.MAX_TABS - 1) {
                    findViewWithDescription(root, "بیشتر")!!.performClick()
                    val title = findText(root, "تب جدید")!!
                    (title.parent.parent as View).performClick()
                }
                assertEquals(
                    MainActivity.MAX_TABS.toString(),
                    activity.findViewById<TextView>(R.id.browser_tabs).text.toString()
                )
                findViewWithDescription(root, "بیشتر")!!.performClick()
                val title = findText(root, "تب جدید")!!
                (title.parent.parent as View).performClick()
                assertEquals(
                    MainActivity.MAX_TABS.toString(),
                    activity.findViewById<TextView>(R.id.browser_tabs).text.toString()
                )
            }
        }
    }

    private fun findViewWithDescription(view: View, expected: String): View? {
        if (view.contentDescription?.toString() == expected) return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                findViewWithDescription(view.getChildAt(index), expected)?.let { return it }
            }
        }
        return null
    }

    private fun findText(view: View, expected: String): TextView? {
        if (view is TextView && view.text?.toString() == expected) return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                findText(view.getChildAt(index), expected)?.let { return it }
            }
        }
        return null
    }
}
