package com.mobinsharifi.arazo

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserDownloadPolicyTest {
    @Test
    fun acceptsOrdinaryHttpAndHttpsDownloadUrls() {
        assertTrue(BrowserDownloadPolicy.isSafeHttpUrl("https://example.com/file.apk"))
        assertTrue(BrowserDownloadPolicy.isSafeHttpUrl("http://example.com/file.zip"))
    }

    @Test
    fun rejectsCredentialsAndUnsupportedOrMalformedUrls() {
        assertFalse(BrowserDownloadPolicy.isSafeHttpUrl("https://user:pass@example.com/file"))
        assertFalse(BrowserDownloadPolicy.isSafeHttpUrl("file:///data/local/tmp/file"))
        assertFalse(BrowserDownloadPolicy.isSafeHttpUrl("javascript:alert(1)"))
        assertFalse(BrowserDownloadPolicy.isSafeHttpUrl("https:///missing-host"))
        assertFalse(BrowserDownloadPolicy.isSafeHttpUrl("https://example.com/\nmalformed"))
    }
}
