package com.mobinsharifi.arazo

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection

class ApiClient(private val settings: ApiSettings) {
    private companion object {
        const val MAX_RESPONSE_BYTES = 4 * 1024 * 1024
    }


    fun send(messages: List<ChatMessage>): String {
        if (settings.apiKey.isBlank()) {
            throw IOException("کلید API در تنظیمات وارد نشده است.")
        }

        val url = try {
            URL(settings.endpoint.trim())
        } catch (_: Exception) {
            throw IOException("آدرس API معتبر نیست.")
        }

        if (!url.protocol.equals("https", ignoreCase = true) || url.host.isBlank()) {
            throw IOException("آدرس API باید با HTTPS شروع شود.")
        }

        val connection = (url.openConnection() as HttpsURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 90_000
            doOutput = true
            doInput = true
            setRequestProperty("Authorization", "Bearer " + settings.apiKey)
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("X-Title", "ARAZO AI")
        }

        try {
            val payload = ChatRequestBuilder.build(settings.model, messages)
            connection.outputStream.use { output ->
                output.write(payload.toByteArray(Charsets.UTF_8))
            }

            val statusCode = connection.responseCode
            val responseStream = if (statusCode in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }

            val responseBody = responseStream?.use {
                HttpResponseReader.readLimitedUtf8(it, MAX_RESPONSE_BYTES)
            }.orEmpty()

            if (statusCode !in 200..299) {
                throw IOException(readApiError(responseBody, statusCode))
            }

            return readAssistantMessage(responseBody)
        } finally {
            connection.disconnect()
        }
    }

    private fun readApiError(body: String, statusCode: Int): String {
        val message = try {
            val root = JSONObject(body)
            val error = root.optJSONObject("error")
            error?.optString("message").orEmpty()
        } catch (_: Exception) {
            ""
        }

        return if (message.isNotBlank()) {
            "خطای سرویس (" + statusCode + "): " + message
        } else {
            "سرویس با کد " + statusCode + " پاسخ داد. تنظیمات اتصال و اعتبار API Key را بررسی کن."
        }
    }

    private fun readAssistantMessage(body: String): String {
        val root = try {
            JSONObject(body)
        } catch (_: Exception) {
            throw IOException("پاسخ سرویس قابل خواندن نیست.")
        }

        val choices = root.optJSONArray("choices")
            ?: throw IOException("سرویس پاسخی برنگرداند.")

        if (choices.length() == 0) {
            throw IOException("پاسخ سرویس خالی است.")
        }

        val message = choices.optJSONObject(0)?.optJSONObject("message")
            ?: throw IOException("ساختار پاسخ سرویس شناخته‌شده نیست.")

        return when (val content = message.opt("content")) {
            is String -> content.trim()
            is JSONArray -> {
                val parts = ArrayList<String>()
                for (index in 0 until content.length()) {
                    val part = content.optJSONObject(index)
                    val text = part?.optString("text").orEmpty()
                    if (text.isNotBlank()) parts.add(text)
                }
                parts.joinToString("\n").trim()
            }
            else -> ""
        }.ifBlank {
            throw IOException("متن پاسخ خالی است.")
        }
    }
}
