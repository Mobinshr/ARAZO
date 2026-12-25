package com.mobinsharifi.arazo

import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityInstrumentedTest {
    @Test
    fun launchesPersianRtlChatScreen() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val content = activity.findViewById<ViewGroup>(android.R.id.content)
                assertTrue(content.childCount > 0)
                val screen = content.getChildAt(0)
                assertEquals(View.LAYOUT_DIRECTION_RTL, screen.layoutDirection)
                assertNotNull(findText(screen, "سلام، من ARAZO هستم."))
                assertNotNull(findInput(screen, "پیامت رو اینجا بنویس..."))
            }
        }
    }

    private fun findText(view: View, expected: String): TextView? {
        if (view is TextView && view.text?.toString() == expected) return view
        if (view is ViewGroup) for (index in 0 until view.childCount) {
            findText(view.getChildAt(index), expected)?.let { return it }
        }
        return null
    }

    private fun findInput(view: View, expected: String): EditText? {
        if (view is EditText && view.hint?.toString() == expected) return view
        if (view is ViewGroup) for (index in 0 until view.childCount) {
            findInput(view.getChildAt(index), expected)?.let { return it }
        }
        return null
    }
}
