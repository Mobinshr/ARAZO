package com.mobinsharifi.arazo

import java.io.IOException
import java.net.URI
import java.net.URL

internal object ApiEndpointValidator {
    fun parseHttpsEndpoint(value: String): URL {
        val uri = try { URI(value.trim()) } catch (_: Exception) {
            throw IOException("آدرس API معتبر نیست.")
        }
        if (!"https".equals(uri.scheme, ignoreCase = true) ||
            uri.host.isNullOrBlank() ||
            uri.rawUserInfo != null
        ) throw IOException("آدرس API باید یک نشانی HTTPS معتبر و بدون اطلاعات ورود داخل URL باشد.")
        return try { uri.toURL() } catch (_: Exception) {
            throw IOException("آدرس API معتبر نیست.")
        }
    }
}
