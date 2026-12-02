package tv.own.owntv.mobile.ui.screens.chatbot

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** The AI providers Cockpit can talk to. */
enum class AiProvider(val displayName: String) {
    OPENAI("OpenAI"),
    DEEPSEEK("DeepSeek"),
    ANTHROPIC("Anthropic"),
    ;
    val defaultModel: String get() = when (this) {
        OPENAI -> "gpt-4o-mini"
        DEEPSEEK -> "deepseek-chat"
        ANTHROPIC -> "claude-3-5-haiku-latest"
    }
}

/**
 * Minimal chat-completions client. OpenAI and DeepSeek share the same JSON shape; Anthropic has its
 * own. The API key comes from the user (never bundled).
 */
object AiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    data class Config(
        val provider: AiProvider,
        val apiKey: String,
        val model: String,
        val webSearch: Boolean = false,
    )

    suspend fun complete(
        config: Config,
        history: List<Pair<String, String>>,
        prompt: String,
        system: String? = null,
    ): String = withContext(Dispatchers.IO) {
        when (config.provider) {
            AiProvider.ANTHROPIC -> anthropic(config, history, prompt, system)
            AiProvider.DEEPSEEK -> if (config.webSearch) deepSeekMessages(config, history, prompt, system) else openAiCompatible(config, history, prompt, system)
            AiProvider.OPENAI -> openAiCompatible(config, history, prompt, system)
        }
    }

    private fun openAiCompatible(config: Config, history: List<Pair<String, String>>, prompt: String, system: String?): String {
        val messages = JSONArray()
        if (system != null) messages.put(JSONObject().put("role", "system").put("content", system))
        for ((user, assistant) in history) {
            messages.put(JSONObject().put("role", "user").put("content", user))
            if (assistant.isNotBlank()) messages.put(JSONObject().put("role", "assistant").put("content", assistant))
        }
        messages.put(JSONObject().put("role", "user").put("content", prompt))

        val body = JSONObject()
            .put("model", config.model)
            .put("messages", messages)
        if (config.webSearch) {
            // OpenAI's Chat Completions web search (needs a search-capable model, e.g. gpt-5-search-api).
            body.put("web_search_options", JSONObject())
        }

        val base = if (config.provider == AiProvider.DEEPSEEK) "https://api.deepseek.com" else "https://api.openai.com"
        val req = Request.Builder()
            .url("$base/v1/chat/completions")
            .header("Authorization", "Bearer ${config.apiKey}")
            .post(body.toString().toRequestBody(jsonMedia))
            .build()

        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("${resp.code}: $text")
            val root = JSONObject(text)
            return root.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content").trim()
        }
    }

    private fun anthropic(config: Config, history: List<Pair<String, String>>, prompt: String, system: String?): String =
        messagesApi("https://api.anthropic.com", config, history, prompt, system, toolName = null)

    private fun deepSeekMessages(config: Config, history: List<Pair<String, String>>, prompt: String, system: String?): String =
        messagesApi("https://api.deepseek.com/anthropic", config, history, prompt, system, toolName = "web_search")

    private fun messagesApi(baseUrl: String, config: Config, history: List<Pair<String, String>>, prompt: String, system: String?, toolName: String?): String {
        val messages = JSONArray()
        for ((user, assistant) in history) {
            messages.put(JSONObject().put("role", "user").put("content", user))
            if (assistant.isNotBlank()) messages.put(JSONObject().put("role", "assistant").put("content", assistant))
        }
        messages.put(JSONObject().put("role", "user").put("content", prompt))

        val body = JSONObject()
            .put("model", config.model)
            .put("max_tokens", 1024)
            .put("system", system ?: JSONObject.NULL)
            .put("messages", messages)
        if (config.webSearch) {
            val tool = JSONObject().put("type", "web_search_20250305")
            if (toolName != null) tool.put("name", toolName)
            body.put("tools", JSONArray().put(tool))
        }

        val req = Request.Builder()
            .url("$baseUrl/v1/messages")
            .header("x-api-key", config.apiKey)
            .header("anthropic-version", "2023-06-01")
            .post(body.toString().toRequestBody(jsonMedia))
            .build()

        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("${resp.code}: $text")
            val root = JSONObject(text)
            val content = root.getJSONArray("content")
            val sb = StringBuilder()
            for (i in 0 until content.length()) {
                val part = content.getJSONObject(i)
                if (part.optString("type") == "text") sb.append(part.optString("text"))
            }
            return sb.toString().trim()
        }
    }
}
