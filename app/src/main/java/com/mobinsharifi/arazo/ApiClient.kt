package com.mobinsharifi.arazo

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import javax.net.ssl.HttpsURLConnection

class ApiClient(private val settings: ApiSettings) {
    private companion object { const val MAX_RESPONSE_BYTES = 4 * 1024 * 1024 }

    fun send(messages: List<ChatMessage>): String {
        if (settings.apiKey.isBlank()) throw IOException("کلید API در تنظیمات وارد نشده است.")
        val url = ApiEndpointValidator.parseHttpsEndpoint(settings.endpoint)
        val payload = ChatRequestBuilder.build(settings.model, messages).toByteArray(Charsets.UTF_8)
        val connection = (url.openConnection() as HttpsURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 90_000
            doOutput = true
            doInput = true
            setFixedLengthStreamingMode(payload.size)
            setRequestProperty("Authorization", "Bearer " + settings.apiKey)
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("X-Title", "ARAZO AI")
        }
        try {
            connection.outputStream.use { it.write(payload) }
            val statusCode = connection.responseCode
            val stream = if (statusCode in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use { HttpResponseReader.readLimitedUtf8(it, MAX_RESPONSE_BYTES) }.orEmpty()
            if (statusCode !in 200..299) throw IOException(readApiError(body, statusCode))
            return readAssistantMessage(body)
        } finally { connection.disconnect() }
    }

    private fun readApiError(body: String, statusCode: Int): String {
        val message = try { JSONObject(body).optJSONObject("error")?.optString("message").orEmpty() }
        catch (_: Exception) { "" }
        return if (message.isNotBlank()) "خطای سرویس ($statusCode): $message"
        else "سرویس با کد $statusCode پاسخ داد. تنظیمات اتصال و اعتبار API Key را بررسی کن."
    }

    private fun readAssistantMessage(body: String): String {
        val root = try { JSONObject(body) } catch (_: Exception) {
            throw IOException("پاسخ سرویس قابل خواندن نیست.")
        }
        val choices = root.optJSONArray("choices") ?: throw IOException("سرویس پاسخی برنگرداند.")
        if (choices.length() == 0) throw IOException("پاسخ سرویس خالی است.")
        val message = choices.optJSONObject(0)?.optJSONObject("message")
            ?: throw IOException("ساختار پاسخ سرویس شناخته‌شده نیست.")
        return when (val content = message.opt("content")) {
            is String -> content.trim()
            is JSONArray -> {
                val parts = ArrayList<String>()
                for (index in 0 until content.length()) {
                    val text = content.optJSONObject(index)?.optString("text").orEmpty()
                    if (text.isNotBlank()) parts.add(text)
                }
                parts.joinToString("\n").trim()
            }
            else -> ""
        }.ifBlank { throw IOException("متن پاسخ خالی است.") }
    }
}
