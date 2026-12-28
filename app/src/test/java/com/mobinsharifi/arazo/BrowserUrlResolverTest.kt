package com.mobinsharifi.arazo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BrowserUrlResolverTest {
    @Test
    fun domainDefaultsToHttps() {
        assertEquals(
            "https://example.com",
            BrowserUrlResolver.resolve("example.com")
        )
    }

    @Test
    fun domainWithPortAndPathIsPreserved() {
        assertEquals(
            "https://example.com:8443/docs?q=web",
            BrowserUrlResolver.resolve("example.com:8443/docs?q=web")
        )
    }

    @Test
    fun explicitHttpsAddressIsPreserved() {
        assertEquals(
            "https://example.com/a?b=1",
            BrowserUrlResolver.resolve("https://example.com/a?b=1")
        )
    }

    @Test
    fun ordinaryTextUsesSelectedSearchEngine() {
        assertEquals(
            "https://duckduckgo.com/?q=hello+browser",
            BrowserUrlResolver.resolve("hello browser", BrowserSearchEngine.DUCKDUCKGO)
        )
    }

    @Test
    fun emptyInputIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            BrowserUrlResolver.resolve("   ")
        }
    }

    @Test
    fun internalHomeRouteIsRecognized() {
        assertEquals("arazo://home", BrowserUrlResolver.resolve("arazo://home"))
    }

    @Test
    fun aboutBlankIsAllowedOnlyAsTheExplicitEmptyPage() {
        assertEquals("about:blank", BrowserUrlResolver.resolve("about:blank"))
    }

    @Test
    fun wikipediaIsAvailableAsASearchEngine() {
        assertEquals(
            "https://fa.wikipedia.org/w/index.php?search=hello+browser",
            BrowserUrlResolver.resolve("hello browser", BrowserSearchEngine.WIKIPEDIA)
        )
    }

    @Test
    fun unsupportedSchemesAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            BrowserUrlResolver.resolve("javascript:alert(1)")
        }
        assertThrows(IllegalArgumentException::class.java) {
            BrowserUrlResolver.resolve("file:///etc/passwd")
        }
        assertThrows(IllegalArgumentException::class.java) {
            BrowserUrlResolver.resolve("ftp://example.com/file")
        }
    }

    @Test
    fun credentialsEmbeddedInWebAddressAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            BrowserUrlResolver.resolve("https://user:password@example.com")
        }
    }
}
