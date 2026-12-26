package com.mobinsharifi.arazo

import android.webkit.WebView
import androidx.test.core.app.ActivityScenario
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

internal fun ActivityScenario<MainActivity>.evaluateChrome(script: String, timeoutMs: Long = 8_000): Any? {
    val result = AtomicReference<String?>()
    val latch = CountDownLatch(1)
    onActivity { activity ->
        val chrome = activity.findViewById<WebView>(R.id.browser_chrome)
        assertNotNull("HTML browser chrome WebView is missing", chrome)
        chrome.evaluateJavascript(script) { value ->
            result.set(value)
            latch.countDown()
        }
    }
    assertTrue("Timed out evaluating browser chrome JavaScript", latch.await(timeoutMs, TimeUnit.MILLISECONDS))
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
    val deadline = System.currentTimeMillis() + timeoutMs
    var last: JSONObject? = null
    while (System.currentTimeMillis() < deadline) {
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
            if (snapshot != null && predicate(snapshot)) return snapshot
        }
        Thread.sleep(100)
    }
    throw AssertionError("Browser chrome did not reach expected state. Last snapshot: $last")
}

internal fun ActivityScenario<MainActivity>.clickChrome(id: String) {
    val quoted = JSONObject.quote(id)
    evaluateChrome("window.__arazoTestClick($quoted); 'clicked'")
}

internal fun ActivityScenario<MainActivity>.awaitTabCount(count: Int): JSONObject =
    awaitChromeSnapshot { it.optJSONArray("tabs")?.length() == count }

internal fun JSONObject.tabsCount(): Int = optJSONArray("tabs")?.length() ?: 0
