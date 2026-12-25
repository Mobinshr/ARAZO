package com.mobinsharifi.arazo

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ChatRequestBuilderTest {
    @Test
    fun createsOpenAiCompatibleTextChatPayload() {
        val json = JSONObject(ChatRequestBuilder.build("openrouter/free", listOf(
            ChatMessage("user", "سلام"),
            ChatMessage("assistant", "سلام! چطور کمک کنم؟")
        )))
        assertEquals("openrouter/free", json.getString("model"))
        assertFalse(json.getBoolean("stream"))
        assertEquals(2, json.getJSONArray("messages").length())
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsBlankModel() { ChatRequestBuilder.build("", listOf(ChatMessage("user", "hello"))) }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEmptyConversation() { ChatRequestBuilder.build("model", emptyList()) }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnsupportedMessageRoles() { ChatRequestBuilder.build("model", listOf(ChatMessage("tool", "hello"))) }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsTooManyMessages() {
        ChatRequestBuilder.build("model", (0..ChatRequestBuilder.MAX_MESSAGES).map { ChatMessage("user", "x") })
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsAnOversizedMessage() {
        ChatRequestBuilder.build("model", listOf(ChatMessage("user", "x".repeat(ChatRequestBuilder.MAX_MESSAGE_BYTES + 1))))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsAnOversizedCompleteRequest() {
        val text = "x".repeat(ChatRequestBuilder.MAX_MESSAGE_BYTES - 64)
        ChatRequestBuilder.build("model", listOf("a", "b", "c", "d", "e").map { ChatMessage("user", text) })
    }
}
