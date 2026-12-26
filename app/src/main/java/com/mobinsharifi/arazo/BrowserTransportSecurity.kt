package com.mobinsharifi.arazo

import java.net.URI

internal enum class BrowserTransportSecurity {
    SECURE,
    INSECURE,
    UNKNOWN;

    companion object {
        fun classify(value: String?): BrowserTransportSecurity {
            if (value.isNullOrBlank() || value.length > 8192) return UNKNOWN
            return runCatching {
                val uri = URI(value)
                if (uri.host.isNullOrBlank() || uri.rawUserInfo != null) return UNKNOWN
                when (uri.scheme?.lowercase()) {
                    "https" -> SECURE
                    "http" -> INSECURE
                    else -> UNKNOWN
                }
            }.getOrDefault(UNKNOWN)
        }
    }
}
