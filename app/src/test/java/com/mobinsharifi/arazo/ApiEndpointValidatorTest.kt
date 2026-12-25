package com.mobinsharifi.arazo

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

class ApiEndpointValidatorTest {
    @Test
    fun acceptsHttpsEndpointAndTrimsWhitespace() {
        val url = ApiEndpointValidator.parseHttpsEndpoint("  https://api.example.com/v1/chat/completions  ")
        assertEquals("https", url.protocol)
        assertEquals("api.example.com", url.host)
    }

    @Test(expected = IOException::class)
    fun rejectsHttpEndpoint() { ApiEndpointValidator.parseHttpsEndpoint("http://api.example.com/chat") }

    @Test(expected = IOException::class)
    fun rejectsAnEndpointWithoutAHost() { ApiEndpointValidator.parseHttpsEndpoint("https:///chat") }

    @Test(expected = IOException::class)
    fun rejectsCredentialsEmbeddedInEndpoint() { ApiEndpointValidator.parseHttpsEndpoint("https://user:password@example.com/chat") }

    @Test(expected = IOException::class)
    fun rejectsMalformedEndpoint() { ApiEndpointValidator.parseHttpsEndpoint("not a URL") }
}
