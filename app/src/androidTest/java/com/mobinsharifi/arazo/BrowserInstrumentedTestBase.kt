package com.mobinsharifi.arazo

import org.junit.Rule
import org.junit.rules.Timeout

/**
 * A stuck Activity/WebView test must fail with a useful report instead of
 * holding the whole API 29 emulator job until its global timeout.
 */
abstract class BrowserInstrumentedTestBase {
    @Rule
    @JvmField
    val perTestTimeout: Timeout = Timeout.seconds(90)
}
