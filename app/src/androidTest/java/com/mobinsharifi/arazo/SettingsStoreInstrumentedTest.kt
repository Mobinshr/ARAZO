package com.mobinsharifi.arazo

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsStoreInstrumentedTest {
    @Test
    fun secretsPersistEncryptedAndCanBeCleared() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = context.getSharedPreferences("arazo_private_settings", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val store = SettingsStore(context)
        val apiSecret = "arazo-api-secret-test"
        val githubSecret = "github_pat_test_secret"
        store.save("https://api.example.com/v1/chat/completions", "model", apiSecret, githubSecret)
        val rawApi = prefs.getString("api_key_encrypted", null)
        val rawGithub = prefs.getString("github_read_token_encrypted", null)
        assertNotNull(rawApi)
        assertNotNull(rawGithub)
        assertFalse(rawApi!!.contains(apiSecret))
        assertFalse(rawGithub!!.contains(githubSecret))
        val restored = SettingsStore(context).load()
        assertEquals(apiSecret, restored.apiKey)
        assertEquals(githubSecret, restored.githubReadToken)
        store.clearApiKey()
        store.clearGithubReadToken()
        assertNull(prefs.getString("api_key_encrypted", null))
        assertNull(prefs.getString("github_read_token_encrypted", null))
    }

    @Test
    fun savingConnectionSettingsPreservesTheExistingGithubToken() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = SettingsStore(context)
        store.save("https://api.example.com/v1/chat/completions", "model-a", "api-a", "github-preserve")
        store.save("https://api.example.com/v1/chat/completions", "model-b", "api-b")
        val restored = SettingsStore(context).load()
        assertEquals("model-b", restored.model)
        assertEquals("api-b", restored.apiKey)
        assertEquals("github-preserve", restored.githubReadToken)
        store.clearApiKey()
        store.clearGithubReadToken()
    }
}
