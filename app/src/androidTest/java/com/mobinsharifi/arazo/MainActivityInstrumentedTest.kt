package com.mobinsharifi.arazo

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import android.widget.Switch
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityInstrumentedTest {
    @Before
    fun clearSavedBrowserSessionBeforeTest() {
        BrowserSessionStore(ApplicationProvider.getApplicationContext<Context>()).clear()
    }

    @After
    fun clearSavedBrowserSessionAfterTest() {
        BrowserSessionStore(ApplicationProvider.getApplicationContext<Context>()).clear()
    }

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
    fun fourDotButtonOpensDedicatedMorePageAndBackReturnsToBrowser() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
                val moreButton = findViewWithDescription(root, "بیشتر")
                assertNotNull(moreButton)
                moreButton!!.performClick()

                assertNotNull(findText(root, "مدیریت مرورگر و تنظیمات برنامه"))
                assertNotNull(findText(root, "ابزارهای مرور"))
                assertNotNull(findText(root, "تنظیمات"))
                assertNotNull(findText(root, "موتور جست‌وجو"))
                assertNotNull(findText(root, "دربارهٔ ARAZO"))
                assertNotNull(findViewWithDescription(root, "بازگشت به مرورگر"))

                findViewWithDescription(root, "بازگشت به مرورگر")!!.performClick()
                assertEquals(View.VISIBLE, activity.findViewById<EditText>(R.id.browser_address).visibility)
                assertNotNull(findViewWithDescription(root, "بیشتر"))
            }
        }
    }

    @Test
    fun browserChromeExposesConsistentAccessibleControls() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
                listOf(
                    "بازگشت",
                    "جلو",
                    "خانه",
                    "نشانک",
                    "برگه‌ها",
                    "بررسی به‌روزرسانی",
                    "بیشتر"
                ).forEach { description ->
                    assertNotNull("Missing accessible control: $description",
                        findViewWithDescription(root, description))
                }
                assertEquals("", activity.findViewById<EditText>(R.id.browser_address).text.toString())
                assertEquals("1", activity.findViewById<TextView>(R.id.browser_tabs).text.toString())
            }
        }
    }

    @Test
    fun bottomBarVisibilitySettingCanBeChangedAndPersistsAcrossRelaunch() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
                findViewWithDescription(root, "بیشتر")!!.performClick()

                val toggle = findViewWithDescription(root, "پنهان‌کردن نوار پایین") as? Switch
                assertNotNull(toggle)
                toggle!!.isChecked = false
                assertFalse(toggle.isChecked)
                toggle.performClick()
                assertTrue(toggle.isChecked)

                findViewWithDescription(root, "بازگشت به مرورگر")!!.performClick()
                assertEquals(
                    View.GONE,
                    activity.findViewById<View>(R.id.browser_bottom_bar).visibility
                )
            }

            scenario.recreate()

            scenario.onActivity { activity ->
                val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
                assertEquals(
                    View.GONE,
                    activity.findViewById<View>(R.id.browser_bottom_bar).visibility
                )
                findViewWithDescription(root, "بیشتر")!!.performClick()
                val toggle = findViewWithDescription(root, "پنهان‌کردن نوار پایین") as? Switch
                assertNotNull(toggle)
                assertTrue(toggle!!.isChecked)
                toggle.performClick()
                assertFalse(toggle.isChecked)

                findViewWithDescription(root, "بازگشت به مرورگر")!!.performClick()
                assertEquals(
                    View.VISIBLE,
                    activity.findViewById<View>(R.id.browser_bottom_bar).visibility
                )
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
