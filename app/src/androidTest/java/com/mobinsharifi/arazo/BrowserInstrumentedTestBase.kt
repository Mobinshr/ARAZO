package com.mobinsharifi.arazo

import android.util.Log
import org.junit.Rule
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.rules.TestWatcher
import org.junit.rules.Timeout
import org.junit.runner.Description

/**
 * Runs each instrumentation test in a bounded window and records an explicit
 * lifecycle marker so the API 29 artifact identifies the exact test in flight.
 */
abstract class BrowserInstrumentedTestBase {
    private val lifecycleLogger = object : TestWatcher() {
        override fun starting(description: Description) {
            val name = "${description.className}#${description.methodName}"
            Log.i(TEST_LOG_TAG, "TEST_START $name")
            println("TEST_START $name")
        }

        override fun succeeded(description: Description) {
            val name = "${description.className}#${description.methodName}"
            Log.i(TEST_LOG_TAG, "TEST_PASS $name")
            println("TEST_PASS $name")
        }

        override fun failed(error: Throwable, description: Description) {
            val name = "${description.className}#${description.methodName}"
            Log.e(TEST_LOG_TAG, "TEST_FAIL $name: ${error.message}", error)
            println("TEST_FAIL $name: ${error.message}")
        }

        override fun finished(description: Description) {
            val name = "${description.className}#${description.methodName}"
            Log.i(TEST_LOG_TAG, "TEST_FINISH $name")
            println("TEST_FINISH $name")
        }
    }

    @Rule
    @JvmField
    val perTestLifecycle: TestRule = RuleChain
        .outerRule(lifecycleLogger)
        .around(Timeout.seconds(90))

    private companion object {
        const val TEST_LOG_TAG = "ARAZO_TEST"
    }
}
