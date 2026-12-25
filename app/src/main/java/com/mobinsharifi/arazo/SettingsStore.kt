package com.mobinsharifi.arazo

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SettingsStore(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun load(): ApiSettings {
        val apiKey = readEncryptedPreference(KEY_API_KEY)
        val githubReadToken = readEncryptedPreference(KEY_GITHUB_READ_TOKEN)

        return ApiSettings(
            endpoint = preferences.getString(KEY_ENDPOINT, ApiSettings.DEFAULT_ENDPOINT)
                ?: ApiSettings.DEFAULT_ENDPOINT,
            model = preferences.getString(KEY_MODEL, ApiSettings.DEFAULT_MODEL)
                ?: ApiSettings.DEFAULT_MODEL,
            apiKey = apiKey,
            githubReadToken = githubReadToken
        )
    }

    fun save(
        endpoint: String,
        model: String,
        apiKey: String,
        githubReadToken: String = load().githubReadToken
    ) {
        val editor = preferences.edit()
            .putString(KEY_ENDPOINT, endpoint.trim())
            .putString(KEY_MODEL, model.trim())

        if (apiKey.isBlank()) {
            editor.remove(KEY_API_KEY)
        } else {
            editor.putString(KEY_API_KEY, encrypt(apiKey.trim()))
        }

        if (githubReadToken.isBlank()) {
            editor.remove(KEY_GITHUB_READ_TOKEN)
        } else {
            editor.putString(KEY_GITHUB_READ_TOKEN, encrypt(githubReadToken.trim()))
        }
        editor.apply()
    }

    fun clearApiKey() {
        preferences.edit().remove(KEY_API_KEY).apply()
    }

    fun clearGithubReadToken() {
        preferences.edit().remove(KEY_GITHUB_READ_TOKEN).apply()
    }

    private fun readEncryptedPreference(key: String): String {
        val encryptedValue = preferences.getString(key, null)
        if (encryptedValue.isNullOrBlank()) return ""
        return try {
            decrypt(encryptedValue)
        } catch (_: Exception) {
            preferences.edit().remove(key).apply()
            ""
        }
    }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val iv = cipher.iv
        val combined = ByteArray(iv.size + encrypted.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        if (combined.size <= GCM_IV_LENGTH) {
            throw IllegalStateException("Encrypted secret data is invalid.")
        }

        val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
        val encrypted = combined.copyOfRange(GCM_IV_LENGTH, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            getOrCreateSecretKey(),
            GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
        )
        return String(cipher.doFinal(encrypted), Charsets.UTF_8)
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        val existingKey = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existingKey != null) return existingKey

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEY_STORE
        )
        val specification = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .build()

        generator.init(specification)
        return generator.generateKey()
    }

    companion object {
        private const val PREFERENCES_NAME = "arazo_private_settings"
        private const val KEY_ENDPOINT = "api_endpoint"
        private const val KEY_MODEL = "api_model"
        private const val KEY_API_KEY = "api_key_encrypted"
        private const val KEY_GITHUB_READ_TOKEN = "github_read_token_encrypted"
        private const val KEY_ALIAS = "arazo_api_key_v1"
        private const val ANDROID_KEY_STORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_LENGTH_BITS = 128
    }
}
