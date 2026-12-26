package com.mobinsharifi.arazo

import org.junit.Assert.assertEquals
import org.junit.Test

class BrowserTransportSecurityTest {
    @Test
    fun identifiesEncryptedAndUnencryptedWebTransport() {
        assertEquals(BrowserTransportSecurity.SECURE, BrowserTransportSecurity.classify("https://example.com"))
        assertEquals(BrowserTransportSecurity.INSECURE, BrowserTransportSecurity.classify("http://example.com"))
    }

    @Test
    fun hidesTransportStatusForNonWebOrMalformedUrls() {
        assertEquals(BrowserTransportSecurity.UNKNOWN, BrowserTransportSecurity.classify(""))
        assertEquals(BrowserTransportSecurity.UNKNOWN, BrowserTransportSecurity.classify("file:///tmp/file"))
        assertEquals(BrowserTransportSecurity.UNKNOWN, BrowserTransportSecurity.classify("https://user:pass@example.com"))
        assertEquals(BrowserTransportSecurity.UNKNOWN, BrowserTransportSecurity.classify("not a url"))
    }
}
