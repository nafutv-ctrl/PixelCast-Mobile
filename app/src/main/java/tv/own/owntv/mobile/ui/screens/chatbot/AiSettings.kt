package tv.own.owntv.mobile.ui.screens.chatbot

import android.content.Context
import android.content.SharedPreferences

/**
 * Persists the Cockpit (AI) configuration — provider, API key and model — in a small private
 * SharedPreferences store. Written from Settings, read by the chat screen. The key is the user's own.
 */
object AiSettings {
    private const val PREFS = "cockpit_chat"

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun provider(context: Context): AiProvider =
        runCatching { AiProvider.valueOf(prefs(context).getString("provider", AiProvider.OPENAI.name).orEmpty()) }
            .getOrDefault(AiProvider.OPENAI)

    fun apiKey(context: Context): String = prefs(context).getString("api_key", "").orEmpty()

    fun model(context: Context): String = prefs(context).getString("model", "").orEmpty()

    fun webSearch(context: Context): Boolean = prefs(context).getBoolean("web_search", false)

    fun save(context: Context, provider: AiProvider, apiKey: String, model: String, webSearch: Boolean = false) {
        prefs(context).edit()
            .putString("provider", provider.name)
            .putString("api_key", apiKey)
            .putString("model", model)
            .putBoolean("web_search", webSearch)
            .apply()
    }
}
