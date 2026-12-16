package com.networkai.assistant

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class AiProvider(val title: String, val defaultModel: String, val endpoint: String, val kind: Kind, val freeFirst: Boolean) {
    GEMINI("Google Gemini", "gemini-3.8-flash", "https://generativelanguage.googleapis.com/v1beta/models", Kind.GEMINI, true),
    GROQ("Groq", "openai/gpt-oss-20b", "https://api.groq.com/openai/v1/chat/completions", Kind.OPENAI, true),
    OPENROUTER("OpenRouter", "meta-llama/llama-3.3-70b-instruct:free", "https://openrouter.ai/api/v1/chat/completions", Kind.OPENAI, true),
    MISTRAL("Mistral", "mistral-small-latest", "https://api.mistral.ai/openai/v1/chat/completions", Kind.OPENAI, true),
    CLOUDFLARE("Cloudflare Workers AI", "@cf/meta/llama-3.1-8b-instruct", "", Kind.CLOUDFLARE, true);
    enum class Kind { GEMINI, OPENAI, CLOUDFLARE }
}

data class AiSettings(val provider: AiProvider, val model: String, val apiKey: String, val accountId: String = "")

/** Stores provider credentials encrypted with an Android Keystore AES-GCM key. */
class SecureAiSettings(context: Context) {
    private val prefs = context.getSharedPreferences("ai_provider_settings", Context.MODE_PRIVATE)
    private val alias = "network_ai_provider_key_v1"

    fun save(settings: AiSettings) {
        val encrypted = encrypt(settings.apiKey)
        prefs.edit().putString("provider", settings.provider.name)
            .putString("model", settings.model).putString("account", settings.accountId)
            .putString("key", encrypted).apply()
    }

    fun load(): AiSettings {
        val provider = runCatching { AiProvider.valueOf(prefs.getString("provider", AiProvider.GEMINI.name)!!) }.getOrDefault(AiProvider.GEMINI)
        val savedModel = prefs.getString("model", provider.defaultModel) ?: provider.defaultModel
        // Migrate existing installations away from the retired Groq model automatically.
        val model = if (provider == AiProvider.GROQ && savedModel == "llama-3.3-70b-versatile") {
            provider.defaultModel.also { prefs.edit().putString("model", it).apply() }
        } else savedModel
        return AiSettings(provider, model, decrypt(prefs.getString("key", null)),
            prefs.getString("account", "") ?: "")
    }

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return gen.generateKey()
    }

    private fun encrypt(value: String): String {
        if (value.isBlank()) return ""
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val data = cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(data, Base64.NO_WRAP)
    }

    private fun decrypt(value: String?): String {
        if (value.isNullOrBlank()) return ""
        return runCatching {
            val data = Base64.decode(value, Base64.NO_WRAP)
            val iv = data.copyOfRange(0, 12)
            val body = data.copyOfRange(12, data.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(body), Charsets.UTF_8)
        }.getOrDefault("")
    }
}

object AiClient {
    fun ask(settings: AiSettings, prompt: String): String {
        require(settings.apiKey.isNotBlank()) { "Сначала добавьте API-ключ выбранного провайдера." }
        require(prompt.length <= 12000) { "Запрос слишком длинный." }
        val url: String
        val body: JSONObject
        val headers = mutableMapOf("Content-Type" to "application/json")
        when (settings.provider.kind) {
            AiProvider.Kind.GEMINI -> {
                url = "${settings.provider.endpoint}/${settings.model}:generateContent"
                headers["x-goog-api-key"] = settings.apiKey
                body = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
            }
            AiProvider.Kind.OPENAI -> {
                url = settings.provider.endpoint
                headers["Authorization"] = "Bearer ${settings.apiKey}"
                body = JSONObject().put("model", settings.model).put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
                    .put("temperature", 0.2).put("max_tokens", 1200)
            }
            AiProvider.Kind.CLOUDFLARE -> {
                require(settings.accountId.isNotBlank()) { "Для Cloudflare нужен Account ID." }
                url = "https://api.cloudflare.com/client/v4/accounts/${settings.accountId}/ai/v1/chat/completions"
                headers["Authorization"] = "Bearer ${settings.apiKey}"
                body = JSONObject().put("model", settings.model).put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
            }
        }
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = 15000; readTimeout = 45000; doOutput = true
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val raw = stream.bufferedReader().use { it.readText() }
            if (code !in 200..299) throw IllegalStateException("API вернул HTTP $code: ${raw.take(500)}")
            val json = JSONObject(raw)
            return when (settings.provider.kind) {
                AiProvider.Kind.GEMINI -> json.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
                else -> json.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
            }
        } finally { connection.disconnect() }
    }
}
