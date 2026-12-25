package com.mobinsharifi.arazo

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ChatRequestBuilderTest {

    @Test
    fun createsOpenAiCompatibleTextChatPayload() {
        val json = JSONObject(
            ChatRequestBuilder.build(
                model = "openrouter/free",
                messages = listOf(
                    ChatMessage("user", "سلام"),
                    ChatMessage("assistant", "سلام! چطور کمک کنم؟")
                )
            )
        )

        assertEquals("openrouter/free", json.getString("model"))
        assertFalse(json.getBoolean("stream"))
        assertEquals(2, json.getJSONArray("messages").length())
        assertEquals("user", json.getJSONArray("messages").getJSONObject(0).getString("role"))
        assertEquals("سلام", json.getJSONArray("messages").getJSONObject(0).getString("content"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsBlankModel() {
        ChatRequestBuilder.build("", listOf(ChatMessage("user", "hello")))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEmptyConversation() {
        ChatRequestBuilder.build("openrouter/free", emptyList())
    }
}
