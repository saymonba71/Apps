package com.smfta.appsbuild.data.ai

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Direct-to-provider AI transport. API keys are sent only to the selected provider. */
class AiProviderClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    data class Config(val provider: String, val endpoint: String, val model: String, val apiKey: String)

    fun complete(config: Config, prompt: String, system: String = "You are a senior Android build engineer. Be precise and never invent source code."): String {
        require(config.apiKey.isNotBlank()) { "AI API key is missing. Add your own provider key in AI Provider Settings." }
        require(config.model.isNotBlank()) { "AI model name is required." }
        val provider = config.provider.lowercase()
        if (provider == "custom") require(config.endpoint.isNotBlank()) { "Custom provider requires an HTTPS OpenAI-compatible base endpoint." }
        if (config.endpoint.isNotBlank()) require(config.endpoint.startsWith("https://", true)) { "Custom AI endpoint must use HTTPS." }
        val url: String
        val body: JSONObject
        val request = Request.Builder()
        when {
            provider.contains("gemini") -> {
                val base = config.endpoint.ifBlank { "https://generativelanguage.googleapis.com/v1beta" }.trimEnd('/')
                val endpoint = okhttp3.HttpUrl.get("$base/models/${config.model}:generateContent").newBuilder().addQueryParameter("key", config.apiKey).build()
                url = endpoint.toString()
                body = JSONObject().put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
                    .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
                    .put("generationConfig", JSONObject().put("temperature", 0.2).put("maxOutputTokens", 8192))
                request.header("x-goog-api-client", "smfta-apps-build")
            }
            else -> {
                val base = config.endpoint.ifBlank {
                    when {
                        provider.contains("groq") -> "https://api.groq.com/openai/v1"
                        provider.contains("openrouter") -> "https://openrouter.ai/api/v1"
                        else -> "https://api.openai.com/v1"
                    }
                }.trimEnd('/')
                url = if (base.endsWith("/chat/completions", ignoreCase = true)) base else "$base/chat/completions"
                body = JSONObject()
                    .put("model", config.model)
                    .put("temperature", 0.2)
                    .put("messages", JSONArray()
                        .put(JSONObject().put("role", "system").put("content", system))
                        .put(JSONObject().put("role", "user").put("content", prompt)))
                request.header("Authorization", "Bearer ${config.apiKey}")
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
                val message = runCatching { JSONObject(raw).optJSONObject("error")?.optString("message") }.getOrNull()
                throw IllegalStateException("${res.code} ${res.message}: ${message?.takeIf { it.isNotBlank() } ?: raw.take(700)}")
            }
            val json = JSONObject(raw)
            return if (provider.contains("gemini")) {
                json.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")?.optJSONObject(0)?.optString("text")
                    ?: error("Provider returned no text content.")
            } else {
                json.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content")
                    ?: error("Provider returned no completion content.")
            }
        }
    }

    fun analyze(config: Config, logs: String, sourcePath: String, source: String): JSONObject {
        val safeLogs = redactSecrets(logs).take(30000)
        val safeSource = redactSecrets(source).take(30000)
        val prompt = """Analyze this real Android/Gradle build failure. Do not claim tests were run.\n\nBUILD LOGS:\n$safeLogs\n\nSOURCE PATH: $sourcePath\nSOURCE CONTENT:\n$safeSource\n\nReturn ONLY valid JSON with keys diagnosis, root_cause, suggested_fixes. Each suggested_fixes item must contain file_path, original_snippet, fixed_snippet, explanation. Only propose exact changes supported by supplied source; if source is insufficient, return an empty suggested_fixes array and state what is missing."""
        val raw = complete(config, prompt, "You are a cautious senior Android engineer. Never fabricate file contents or line numbers. Output strict JSON only.")
        val clean = raw.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        return JSONObject(clean)
    }

    private fun redactSecrets(input: String): String {
        var text = input
        val assignment = Regex("(?i)(api[_-]?key|client[_-]?secret|password|access[_-]?token|refresh[_-]?token|private[_-]?key|secret)\\s*[:=]\\s*[\"']?[^\\s,;\"']+")
        text = assignment.replace(text) { match -> "${match.groupValues[1]}=[REDACTED]" }
        text = Regex("(?i)\\b(gh[pousr]_[A-Za-z0-9_]{20,}|github_pat_[A-Za-z0-9_]{20,})\\b").replace(text, "[REDACTED_GITHUB_TOKEN]")
        text = Regex("AKIA[0-9A-Z]{16}").replace(text, "[REDACTED_AWS_ACCESS_KEY]")
        return text
    }
}
