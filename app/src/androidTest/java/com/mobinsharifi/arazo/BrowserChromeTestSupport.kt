package com.mobinsharifi.arazo

import android.util.Log
import android.webkit.WebView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Runs a callback on the resumed activity's main thread without ActivityScenario.onActivity().
 *
 * ActivityScenario.onActivity() performs a global waitForIdleSync after the callback. The
 * browser chrome WebView can keep the main looper non-idle while animations/transitions settle,
 * so that global idle wait can block otherwise-completed test interactions until the test timeout.
 * runOnMainSync waits only for this callback to finish.
 */
internal fun ActivityScenario<MainActivity>.runOnMainActivity(action: (MainActivity) -> Unit) {
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
        val activity = ActivityLifecycleMonitorRegistry.getInstance()
            .getActivitiesInStage(Stage.RESUMED)
            .firstOrNull { it is MainActivity } as? MainActivity
        checkNotNull(activity) { "No resumed MainActivity is available to the instrumentation test" }
        action(activity)
    }
}

internal fun ActivityScenario<MainActivity>.evaluateChrome(script: String, timeoutMs: Long = 8_000): Any? {
    Log.i(TEST_LOG_TAG, "evaluateChrome: dispatching to main thread")
    val result = AtomicReference<String?>()
    val latch = CountDownLatch(1)
    runOnMainActivity { activity ->
        Log.i(TEST_LOG_TAG, "evaluateChrome: entered Activity callback")
        val chrome = activity.findViewById<WebView>(R.id.browser_chrome)
        assertNotNull("HTML browser chrome WebView is missing", chrome)
        chrome.evaluateJavascript(script) { value ->
            result.set(value)
            Log.i(TEST_LOG_TAG, "evaluateChrome: JavaScript callback returned")
            latch.countDown()
        }
    }
    Log.i(TEST_LOG_TAG, "evaluateChrome: main-thread callback returned; waiting for JS result")
    val completed = latch.await(timeoutMs, TimeUnit.MILLISECONDS)
    if (!completed) Log.e(TEST_LOG_TAG, "evaluateChrome: timed out waiting for JS callback")
    assertTrue("Timed out evaluating browser chrome JavaScript", completed)
    val raw = result.get() ?: return null
    return runCatching { JSONTokener(raw).nextValue() }.getOrNull()
}

internal fun ActivityScenario<MainActivity>.awaitChromeSnapshot(
    timeoutMs: Long = 15_000,
    predicate: (JSONObject) -> Boolean = {
        val viewport = it.optJSONObject("viewport")
        it.optBoolean("ready") &&
            viewport != null &&
            viewport.optDouble("width", 0.0) > 0.0 &&
            viewport.optDouble("height", 0.0) > 0.0
    }
): JSONObject {
    Log.i(TEST_LOG_TAG, "awaitChromeSnapshot: waiting up to ${timeoutMs}ms")
    val deadline = System.currentTimeMillis() + timeoutMs
    var attempts = 0
    var last: JSONObject? = null
    while (System.currentTimeMillis() < deadline) {
        attempts++
        val raw = evaluateChrome(
            "JSON.stringify({href:location.href,readyState:document.readyState,title:document.title,hasSnapshot:typeof window.__arazoTestSnapshot==='function',htmlLength:document.documentElement?document.documentElement.outerHTML.length:0,snapshot:typeof window.__arazoTestSnapshot==='function'?window.__arazoTestSnapshot():null})"
        )
        val decoded = when (raw) {
            is String -> runCatching { JSONObject(raw) }.getOrNull()
            is JSONObject -> raw
            else -> null
        }
        if (decoded != null) {
            val snapshot = decoded.optJSONObject("snapshot")
            last = decoded
            if (snapshot != null && predicate(snapshot)) {
                Log.i(TEST_LOG_TAG, "awaitChromeSnapshot: ready after $attempts attempts")
                return snapshot
            }
        }
        if (attempts % 20 == 0) Log.d(TEST_LOG_TAG, "awaitChromeSnapshot: still waiting; last=$last")
        Thread.sleep(100)
    }
    Log.e(TEST_LOG_TAG, "awaitChromeSnapshot: timed out; last=$last")
    throw AssertionError("Browser chrome did not reach expected state. Last snapshot: $last")
}

internal fun ActivityScenario<MainActivity>.clickChrome(id: String) {
    val quoted = JSONObject.quote(id)
    evaluateChrome("window.__arazoTestClick($quoted); 'clicked'")
}

internal fun ActivityScenario<MainActivity>.awaitTabCount(count: Int): JSONObject =
    awaitChromeSnapshot { it.optJSONArray("tabs")?.length() == count }

internal fun JSONObject.tabsCount(): Int = optJSONArray("tabs")?.length() ?: 0

private const val TEST_LOG_TAG = "ARAZO_TEST"
