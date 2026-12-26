package com.mobinsharifi.arazo

import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityInstrumentedTest {
    @Test
    fun launchesBrowserWithMinimalEmptyHomeAndNavigationControls() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
                assertEquals(View.LAYOUT_DIRECTION_RTL, root.layoutDirection)
                assertNotNull(activity.findViewById<EditText>(R.id.browser_address))
                val content = activity.findViewById<ViewGroup>(R.id.browser_content)
                assertNotNull(content)
                val tabs = activity.findViewById<TextView>(R.id.browser_tabs)
                assertEquals("1", tabs.text.toString())

                // The home canvas intentionally contains no promotional or shortcut content.
                assertNull(findText(root, "دنیای وب، در دسترس تو"))
                assertNull(findText(root, "دسترسی سریع"))
                assertNull(findText(root, "مرورگر وب فارسی"))
                assertNull(findText(root, "همراه تو در وب"))
                assertNotNull(findText(root, "ARAZO"))
                assertTrue(root.isShown)
            }
        }
    }

    @Test
    fun addressBarStartsEmptyOnNewBrowserHome() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val address = activity.findViewById<EditText>(R.id.browser_address)
                assertEquals("", address.text.toString())
                assertEquals("جست‌وجو یا نشانی وب را وارد کن", address.hint.toString())
            }
        }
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
