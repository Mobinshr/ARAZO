package com.mobinsharifi.arazo

data class ApiSettings(
    val endpoint: String,
    val model: String,
    val apiKey: String,
    val githubReadToken: String = ""
) {
    companion object {
        const val DEFAULT_ENDPOINT = "https://openrouter.ai/api/v1/chat/completions"
        const val DEFAULT_MODEL = "openrouter/free"
    }
}
