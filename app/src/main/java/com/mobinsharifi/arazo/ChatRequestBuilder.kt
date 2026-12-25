package com.mobinsharifi.arazo

import org.json.JSONArray
import org.json.JSONObject

object ChatRequestBuilder {
    fun build(model: String, messages: List<ChatMessage>): String {
        require(model.isNotBlank()) { "Model must not be blank." }
        require(messages.isNotEmpty()) { "At least one message is required." }

        val messageArray = JSONArray()
        messages.forEach { message ->
            messageArray.put(
                JSONObject()
                    .put("role", message.role)
                    .put("content", message.content)
            )
        }

        return JSONObject()
            .put("model", model)
            .put("stream", false)
            .put("messages", messageArray)
            .toString()
    }
}
