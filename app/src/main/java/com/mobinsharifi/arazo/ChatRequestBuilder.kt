package com.mobinsharifi.arazo

import org.json.JSONArray
import org.json.JSONObject

object ChatRequestBuilder {
    const val MAX_MESSAGES = 20
    const val MAX_MESSAGE_BYTES = 256 * 1024
    const val MAX_REQUEST_BYTES = 1024 * 1024
    private val allowedRoles = setOf("system", "user", "assistant")

    fun build(model: String, messages: List<ChatMessage>): String {
        require(model.isNotBlank()) { "Model must not be blank." }
        require(messages.isNotEmpty()) { "At least one message is required." }
        require(messages.size <= MAX_MESSAGES) {
            "A chat request cannot contain more than $MAX_MESSAGES messages."
        }
        val messageArray = JSONArray()
        messages.forEach { message ->
            require(message.role in allowedRoles) { "Unsupported chat message role." }
            require(message.content.isNotBlank()) { "Chat message content must not be blank." }
            require(message.content.toByteArray(Charsets.UTF_8).size <= MAX_MESSAGE_BYTES) {
                "A chat message exceeds the 256 KiB limit."
            }
            messageArray.put(JSONObject().put("role", message.role).put("content", message.content))
        }
        val payload = JSONObject().put("model", model).put("stream", false).put("messages", messageArray).toString()
        require(payload.toByteArray(Charsets.UTF_8).size <= MAX_REQUEST_BYTES) {
            "The complete chat request exceeds the 1 MiB limit."
        }
        return payload
    }
}
