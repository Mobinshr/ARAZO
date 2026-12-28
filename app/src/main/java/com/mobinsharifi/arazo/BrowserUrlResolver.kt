package com.mobinsharifi.arazo

import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

enum class BrowserSearchEngine(val displayName: String, private val searchBase: String) {
    GOOGLE("Google", "https://www.google.com/search?q="),
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q="),
    BING("Bing", "https://www.bing.com/search?q="),
    WIKIPEDIA("Wikipedia", "https://fa.wikipedia.org/w/index.php?search=");

    fun searchUrl(query: String): String =
        searchBase + URLEncoder.encode(query, StandardCharsets.UTF_8.name())
}

internal object BrowserUrlResolver {
    fun resolve(input: String, engine: BrowserSearchEngine = BrowserSearchEngine.GOOGLE): String {
        val value = input.trim()
        require(value.isNotEmpty()) { "آدرس یا عبارت جست‌وجو خالی است." }

        if (value.equals("about:blank", ignoreCase = true)) return "about:blank"
        if (value.equals("arazo://home", ignoreCase = true)) return "arazo://home"

        if (value.any { it.isISOControl() }) {
            throw IllegalArgumentException("آدرس واردشده معتبر نیست.")
        }

        val hasWhitespace = value.any { it.isWhitespace() }
        val colon = value.indexOf(':')
        val beforeColon = if (colon > 0) value.substring(0, colon) else ""
        val explicitScheme = SCHEME_PATTERN.containsMatchIn(value) &&
            (!beforeColon.contains('.') && !beforeColon.equals("localhost", true) || value.startsWith("http://", true) || value.startsWith("https://", true))

        if (explicitScheme) {
            val uri = try { URI(value) } catch (_: Exception) {
                throw IllegalArgumentException("ساختار آدرس معتبر نیست.")
            }
            val scheme = uri.scheme?.lowercase()
            if (scheme != "http" && scheme != "https") {
                throw IllegalArgumentException("فقط آدرس‌های HTTP و HTTPS پشتیبانی می‌شوند.")
            }
            if (uri.host.isNullOrBlank() || uri.rawUserInfo != null) {
                throw IllegalArgumentException("آدرس وب معتبر نیست.")
            }
            return uri.toASCIIString()
        }

        if (!hasWhitespace && looksLikeHost(value)) {
            val normalized = "https://$value"
            val uri = try { URI(normalized) } catch (_: Exception) {
                throw IllegalArgumentException("دامنهٔ واردشده معتبر نیست.")
            }
            if (uri.host.isNullOrBlank() || uri.rawUserInfo != null) {
                throw IllegalArgumentException("دامنهٔ واردشده معتبر نیست.")
            }
            return uri.toASCIIString()
        }

        return engine.searchUrl(value)
    }

    private fun looksLikeHost(value: String): Boolean {
        val authority = value.substringBefore('/').substringBefore('?').substringBefore('#')
        val host = when {
            authority.startsWith("[") && authority.contains("]") -> authority.substringBefore("]")
            authority.count { it == ':' } == 1 -> authority.substringBeforeLast(':')
            else -> authority
        }
        return host.contains('.') || host.equals("localhost", ignoreCase = true) || host.startsWith("[")
    }

    private val SCHEME_PATTERN = Regex("^[A-Za-z][A-Za-z0-9+.-]*:")
}
