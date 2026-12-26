package com.mobinsharifi.arazo

import java.net.URI

internal object BrowserDownloadPolicy {
    /**
     * Only ordinary HTTP(S) URLs without embedded credentials are handed to
     * DownloadManager. WebView cookies are intentionally never copied there.
     */
    fun isSafeHttpUrl(value: String): Boolean {
        if (value.isBlank() || value.length > MAX_URL_LENGTH || value.any { it.isISOControl() }) return false
        return runCatching {
            val uri = URI(value)
            val scheme = uri.scheme?.lowercase()
            (scheme == "http" || scheme == "https") &&
                !uri.host.isNullOrBlank() &&
                uri.rawUserInfo == null
        }.getOrDefault(false)
    }

    private const val MAX_URL_LENGTH = 8192
}
