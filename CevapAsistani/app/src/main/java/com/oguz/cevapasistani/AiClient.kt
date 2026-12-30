package com.oguz.cevapasistani

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Ücretsiz bulut yapay zekâları: önce Gemini, olmazsa Groq. Bütün çağrılar ağ kullanır; arka planda çağır. */
class AiClient(
    geminiKey: String,
    groqKey: String,
    geminiUrl: String = "https://generativelanguage.googleapis.com/v1beta/openai",
    groqUrl: String = "https://api.groq.com/openai/v1",
) {
    private class Provider(val name: String, val key: String, val url: String, val models: List<String>)

    private class HttpError(val code: Int, val body: String) : IOException("HTTP $code")

    /** Anahtarı girilmemiş hizmete hiçbir şey gönderilmez. */
    private val providers = listOf(
        Provider(GEMINI, geminiKey, geminiUrl, listOf("gemini-3.6-flash", "gemini-flash-latest")),
        Provider(GROQ, groqKey, groqUrl, listOf("openai/gpt-oss-120b", "qwen/qwen3.8-27b", "openai/gpt-oss-20b")),
    ).filter { it.key.isNotEmpty() }

    val isConfigured get() = providers.isNotEmpty()

    fun suggest(chat: Chat, notes: String, avoid: List<String>): Suggestion = suggest(providers, chat, notes, avoid)

    /** Her anahtarı uydurma bir sohbetle dener; gerçek sohbet göndermez. */
    fun check(): String = providers.joinToString("\n") { provider ->
        try {
            "${provider.name} çalışıyor (${suggest(listOf(provider), SAMPLE, "", emptyList()).model})."
        } catch (e: ReplyException) {
            e.message.orEmpty()
        }
    }

    private fun suggest(providers: List<Provider>, chat: Chat, notes: String, avoid: List<String>): Suggestion {
        val failures = mutableListOf<String>()
        for (provider in providers) {
            var failure = ""
            for (model in provider.models) {
                try {
                    val suggestion = ReplyPrompt.parse(ask(provider, model, ReplyPrompt.request(chat, notes, avoid)))
                    val reason = failures.firstOrNull() ?: failure
                    // Yedek modeller daha zayıf olabilir; kullanıcı kalite düşüşünün nedenini görsün.
                    val note = if (reason.isEmpty()) "" else "Yedek model: ${model.substringAfter('/')}. $reason"
                    return suggestion.copy(model = model.substringAfter('/'), note = note)
                } catch (e: HttpError) {
                    if (failure.isEmpty()) failure = describe(provider, e)
                    if (e.isBadKey) break
                    // Diğerleri modele özgü olabilir: sınırlar model başınadır, model kaldırılmış olabilir.
                } catch (e: IOException) {
                    if (failure.isEmpty()) failure = "${provider.name}: bağlanılamadı, interneti kontrol et."
                    break
                } catch (e: ReplyException) {
                    if (failure.isEmpty()) failure = "${provider.name}: ${e.message}"
                }
            }
            failures += failure
        }
        throw ReplyException(failures.joinToString(" "))
    }

    private fun ask(provider: Provider, model: String, body: JSONObject): String {
        body.put("model", model)
        if (provider.name == GEMINI) {
            // Gemini tanımadığı alanı reddedebilir; düşünme ve sıcaklık için kendi varsayılanları kullanılır.
            body.remove("temperature")
            body.remove("max_completion_tokens")
            body.put("response_format", JSONObject().put("type", "json_object"))
        } else {
            body.put("include_reasoning", false)
            if ("gpt-oss" in model) body.put("reasoning_effort", "medium") // düzeyler modele göre değişir
        }
        return post(provider, body)
    }

    private fun post(provider: Provider, body: JSONObject): String {
        val connection = URL(provider.url + "/chat/completions").openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 45_000
            connection.instanceFollowRedirects = false // anahtar başka adrese gitmesin
            connection.setRequestProperty("Authorization", "Bearer ${provider.key}")
            connection.setRequestProperty("User-Agent", "CevapAsistani")
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                throw HttpError(code, connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty())
            }
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    /** Gemini geçersiz anahtarda 401 yerine 400 döndürür. */
    private val HttpError.isBadKey get() = code == 401 || (code in 400..403 && body.contains("api key", ignoreCase = true))

    private fun describe(provider: Provider, e: HttpError): String = when {
        e.isBadKey -> "${provider.name} anahtarı geçersiz, uygulamadan kontrol et."
        e.code == 429 -> "${provider.name} ücretsiz sınırı şimdilik doldu."
        e.code in 500..599 -> "${provider.name} şu an çalışmıyor (${e.code})."
        else -> "${provider.name} isteği reddetti (${e.code}). ${detail(e.body)}".trim()
    }

    private fun detail(body: String) = try {
        // Gemini hatayı bazen tek elemanlı dizi içinde döndürür.
        val error = if (body.trimStart().startsWith("[")) JSONArray(body).getJSONObject(0) else JSONObject(body)
        error.getJSONObject("error").getString("message").take(120)
    } catch (e: JSONException) {
        ""
    }

    private companion object {
        const val GEMINI = "Gemini"
        const val GROQ = "Groq"
        val SAMPLE = Chat("", listOf(ChatMessage(true, "naber", ""), ChatMessage(false, "İyi senden", "")))
    }
}
