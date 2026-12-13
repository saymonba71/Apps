package com.smfta.appsbuild.data.ai

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Direct-to-provider AI transport. API keys are sent only to the selected provider. */
class AiProviderClient(
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build(),
    private val allowLoopbackForTest: Boolean = false
) {
    data class Config(val provider: String, val endpoint: String, val model: String, val apiKey: String)

    fun isModelUnavailableError(error: Throwable): Boolean {
        val msg = error.message.orEmpty().lowercase()
        return msg.contains("404") ||
            msg.contains("decommissioned") ||
            msg.contains("not found") ||
            msg.contains("does not exist") ||
            msg.contains("not supported") ||
            msg.contains("deprecated")
    }

    /**
     * Fetches live available chat/code model IDs directly from the provider API
     * using the user's API key so deprecated or removed models are never forced.
     */
    fun fetchModels(provider: String, endpoint: String, apiKey: String): List<String> {
        val key = apiKey.trim()
        require(key.isNotBlank()) { "API key is required to load live models." }
        val p = provider.lowercase().trim()
        val cleanEndpoint = endpoint.trim().trimEnd('/')
        val isGemini = p.contains("gemini") || cleanEndpoint.contains("generativelanguage.googleapis.com", ignoreCase = true)

        val request = Request.Builder().get()
        val url: String = if (isGemini) {
            val base = cleanEndpoint.ifBlank { "https://generativelanguage.googleapis.com/v1beta" }
                .substringBefore("/models")
            val parsed = "$base/models".toHttpUrlOrNull() ?: error("Invalid Gemini endpoint: $base")
            parsed.newBuilder().addQueryParameter("key", key).build().toString()
        } else {
            val base = cleanEndpoint.ifBlank {
                when {
                    p.contains("groq") -> "https://api.groq.com/openai/v1"
                    p.contains("openrouter") -> "https://openrouter.ai/api/v1"
                    else -> "https://api.openai.com/v1"
                }
            }.removeSuffix("/chat/completions")
            request.header("Authorization", "Bearer $key")
            "$base/models"
        }

        val response = http.newCall(request.url(url).build()).execute()
        response.use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                throw IllegalStateException(formatHttpError(res.code, res.message, raw))
            }
            val json = JSONObject(raw)
            if (isGemini) {
                val arr = json.optJSONArray("models") ?: return emptyList()
                val models = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val methods = obj.optJSONArray("supportedGenerationMethods")
                    val supportsGenerate = methods == null || (0 until methods.length()).any {
                        methods.optString(it).equals("generateContent", ignoreCase = true)
                    }
                    if (!supportsGenerate) continue
                    val name = obj.optString("name").removePrefix("models/").trim()
                    if (name.startsWith("gemini", ignoreCase = true) &&
                        !name.contains("embedding", ignoreCase = true) &&
                        !name.contains("imagen", ignoreCase = true) &&
                        !name.contains("tts", ignoreCase = true) &&
                        !name.contains("audio", ignoreCase = true)
                    ) {
                        models += name
                    }
                }
                return models.distinct().sortedWith(
                    compareByDescending<String> { it.contains("flash", ignoreCase = true) }
                        .thenByDescending { it }
                )
            } else {
                val arr = json.optJSONArray("data") ?: return emptyList()
                val models = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    if (id.isBlank()) continue
                    val lower = id.lowercase()
                    val isNonChat = lower.contains("whisper") ||
                        lower.contains("tts") ||
                        lower.contains("embed") ||
                        lower.contains("guard") ||
                        lower.contains("moderation") ||
                        lower.contains("dall-e")
                    if (!isNonChat) models += id
                }
                return models.distinct().sorted()
            }
        }
    }

    private fun formatHttpError(code: Int, message: String, raw: String): String {
        val parsed = runCatching {
            val obj = JSONObject(raw)
            obj.optJSONObject("error")?.optString("message")
                ?.takeIf { it.isNotBlank() }
                ?: obj.optString("error").takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
        }.getOrNull() ?: raw.take(300)
        val hint = when (code) {
            401, 403 -> "Invalid or unauthorized API key. Check your key and permissions."
            404 -> "Model not found or removed by provider. Tap 'Fetch Live Models' to pick an active model."
            429 -> "Rate limit or quota exceeded. Wait a moment or switch models."
            else -> ""
        }
        return listOf("HTTP $code $message", parsed, hint).filter { it.isNotBlank() }.joinToString(" • ")
    }

    fun complete(
        config: Config,
        prompt: String,
        system: String = "You are a senior Android build engineer. Be precise and never invent source code.",
        expectJson: Boolean = false
    ): String {
        require(config.apiKey.isNotBlank()) { "AI API key is missing. Add your own provider key in AI Provider Settings." }
        require(config.model.isNotBlank()) { "AI model name is required." }
        val provider = config.provider.lowercase()
        if (provider == "custom") require(config.endpoint.isNotBlank()) { "Custom provider requires an HTTPS OpenAI-compatible base endpoint." }
        if (config.endpoint.isNotBlank()) {
            val isHttps = config.endpoint.startsWith("https://", true)
            val isLoopback = allowLoopbackForTest && (config.endpoint.startsWith("http://127.0.0.1") || config.endpoint.startsWith("http://localhost"))
            require(isHttps || isLoopback) { "Custom AI endpoint must use HTTPS." }
        }
        val url: String
        val body: JSONObject
        val request = Request.Builder()
        val cleanEndpoint = config.endpoint.trim().trimEnd('/')
        val isGemini = provider.contains("gemini") || cleanEndpoint.contains("generativelanguage.googleapis.com", ignoreCase = true)
        when {
            isGemini -> {
                val base = cleanEndpoint.ifBlank { "https://generativelanguage.googleapis.com/v1beta" }
                val endpoint = if (base.contains(":generateContent", true)) {
                    base.toHttpUrlOrNull()
                } else {
                    "$base/models/${config.model.trim()}:generateContent".toHttpUrlOrNull()
                } ?: error("Invalid Gemini endpoint URL: $base")
                url = endpoint.newBuilder().addQueryParameter("key", config.apiKey.trim()).build().toString()
                val genConfig = JSONObject().put("temperature", 0.2).put("maxOutputTokens", 8192)
                if (expectJson) genConfig.put("responseMimeType", "application/json")
                body = JSONObject().put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
                    .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
                    .put("generationConfig", genConfig)
                request.header("x-goog-api-client", "smfta-apps-build")
            }
            else -> {
                val base = cleanEndpoint.ifBlank {
                    when {
                        provider.contains("groq") -> "https://api.groq.com/openai/v1"
                        provider.contains("openrouter") -> "https://openrouter.ai/api/v1"
                        else -> "https://api.openai.com/v1"
                    }
                }
                url = when {
                    base.endsWith("/chat/completions", ignoreCase = true) -> base
                    base.endsWith("/v1", ignoreCase = true) || base.endsWith("/openai/v1", ignoreCase = true) -> "$base/chat/completions"
                    provider == "custom" -> "$base/chat/completions"
                    else -> "$base/chat/completions"
                }
                body = JSONObject()
                    .put("model", config.model.trim())
                    .put("temperature", 0.2)
                    .put("messages", JSONArray()
                        .put(JSONObject().put("role", "system").put("content", system))
                        .put(JSONObject().put("role", "user").put("content", prompt)))
                request.header("Authorization", "Bearer ${config.apiKey.trim()}")
                if (provider.contains("openrouter")) {
                    request.header("HTTP-Referer", "https://smfta-apps-build.local")
                    request.header("X-Title", "SMFTA Apps Build")
                }
            }
        }
        val response = http.newCall(request.url(url).post(body.toString().toRequestBody("application/json".toMediaType())).build()).execute()
        response.use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                throw IllegalStateException(formatHttpError(res.code, res.message, raw))
            }
            val json = JSONObject(raw)
            return if (isGemini) {
                val parts = json.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
                    ?: error("Provider returned no text content.")
                val text = (0 until parts.length())
                    .mapNotNull { i -> parts.optJSONObject(i) }
                    .filter { !it.optBoolean("thought", false) }
                    .mapNotNull { it.optString("text").takeIf { t -> t.isNotBlank() } }
                    .joinToString("\n")
                text.takeIf { it.isNotBlank() } ?: error("Provider returned no text content.")
            } else {
                json.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content")
                    ?.takeIf { it.isNotBlank() }
                    ?: error("Provider returned no completion content.")
            }
        }
    }

    fun analyze(config: Config, logs: String, sourcePath: String, source: String): JSONObject {
        val safeLogs = redactSecrets(logs).take(30000)
        val safeSource = redactSecrets(source).take(30000)
        val prompt = """Analyze this real Android/Gradle build failure. Do not claim tests were run.

BUILD LOGS:
$safeLogs

SOURCE PATH: $sourcePath
SOURCE CONTENT:
$safeSource

Return ONLY valid JSON with keys diagnosis, root_cause, suggested_fixes. Each suggested_fixes item must contain file_path, original_snippet, fixed_snippet, explanation. Only propose exact changes supported by supplied source; if source is insufficient, return an empty suggested_fixes array and state what is missing."""
        val raw = complete(
            config,
            prompt,
            "You are a cautious senior Android engineer. Never fabricate file contents or line numbers. Output strict JSON only.",
            expectJson = true
        )
        return extractJsonObject(raw)
    }

    internal fun extractJsonObject(raw: String): JSONObject {
        val trimmed = raw.trim()
            .replace(Regex("^```[a-zA-Z]*\\s*"), "")
            .replace(Regex("\\s*```$"), "")
            .trim()
        runCatching { return JSONObject(trimmed) }
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        if (start in 0..<end) {
            return JSONObject(trimmed.substring(start, end + 1))
        }
        error("AI provider did not return valid JSON analysis.")
    }

    private fun redactSecrets(input: String): String {
        var text = input
        // api_key=..., password: "...", access_token = xyz  ->  key=[REDACTED]
        text = SECRET_ASSIGNMENT.replace(text) { match -> "${match.groupValues[1]}=[REDACTED]" }
        text = GITHUB_TOKEN.replace(text, "[REDACTED_GITHUB_TOKEN]")
        text = AWS_KEY.replace(text, "[REDACTED_AWS_ACCESS_KEY]")
        text = BEARER_TOKEN.replace(text, "Bearer [REDACTED]")
        return text
    }

    private companion object {
        val SECRET_ASSIGNMENT = Regex(
            "(?i)(api[_-]?key|client[_-]?secret|password|access[_-]?token|refresh[_-]?token|private[_-]?key|secret)\\s*[:=]\\s*[\"']?[^\\s,;\"']+"
        )
        val GITHUB_TOKEN = Regex("(?i)\\b(gh[pousr]_[A-Za-z0-9_]{20,}|github_pat_[A-Za-z0-9_]{20,})\\b")
        val AWS_KEY = Regex("AKIA[0-9A-Z]{16}")
        val BEARER_TOKEN = Regex("(?i)Bearer\\s+[A-Za-z0-9._\\-]{20,}")
    }
}
