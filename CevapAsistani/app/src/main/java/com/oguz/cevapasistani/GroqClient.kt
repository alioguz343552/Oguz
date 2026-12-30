package com.oguz.cevapasistani

import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Groq'un ücretsiz bulut yapay zekâsı. Bütün çağrılar ağ kullanır; arka planda çağır. */
class GroqClient(private val key: String, private val baseUrl: String = "https://api.groq.com/openai/v1") {
    private class HttpError(val code: Int, val body: String) : IOException("HTTP $code")

    fun suggest(chat: Chat, notes: String, avoid: List<String>): Suggestion = friendly {
        var last: Exception? = null
        var firstFailure = ""
        for (model in MODELS) {
            try {
                val suggestion = ReplyPrompt.parse(ask(ReplyPrompt.request(chat, notes, avoid), model))
                // Yedek modeller daha zayıftır; kullanıcı kalite düşüşünün nedenini görsün.
                return@friendly if (firstFailure.isEmpty()) suggestion
                else suggestion.copy(note = "Yedek model: ${model.substringAfter('/')} ($firstFailure)")
            } catch (e: HttpError) {
                // 429: sınırlar model başınadır. 400/404: model kaldırılmış veya çıktısı bozuk olabilir.
                if (e.code !in RETRY_WITH_NEXT) throw e
                if (firstFailure.isEmpty()) firstFailure = if (e.code == 429) "ana modelin sınırı doldu" else "ana model hatası ${e.code}"
                last = e
            } catch (e: ReplyException) {
                if (firstFailure.isEmpty()) firstFailure = "ana model yarım cevap verdi"
                last = e
            }
        }
        throw last!!
    }

    /** Anahtar geçerli değilse [ReplyException] atar. Sohbet göndermez. */
    fun check() {
        friendly { call("/models", null) }
    }

    private fun ask(body: JSONObject, model: String) = call(
        "/chat/completions",
        body.put("model", model).put("include_reasoning", false)
            .apply { if ("gpt-oss" in model) put("reasoning_effort", "medium") }, // düzeyler modele göre değişir
    )

    private fun call(path: String, body: JSONObject?): String {
        val connection = URL(baseUrl + path).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 45_000
            connection.instanceFollowRedirects = false // anahtar başka adrese gitmesin
            connection.setRequestProperty("Authorization", "Bearer $key")
            connection.setRequestProperty("User-Agent", "CevapAsistani")
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                throw HttpError(code, connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty())
            }
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun <T> friendly(block: () -> T): T = try {
        block()
    } catch (e: HttpError) {
        throw ReplyException(
            when (e.code) {
                401 -> "Groq anahtarı geçersiz. Uygulamadan kontrol et."
                429 -> "Groq'un ücretsiz sınırı şimdilik doldu."
                in 500..599 -> "Groq şu an çalışmıyor (${e.code})."
                else -> "Groq isteği reddetti (${e.code}). ${detail(e.body)}".trim()
            },
            e,
        )
    } catch (e: IOException) {
        throw ReplyException("Groq'a bağlanılamadı. İnterneti kontrol et.", e)
    }

    private fun detail(body: String) = try {
        JSONObject(body).getJSONObject("error").getString("message").take(120)
    } catch (e: JSONException) {
        ""
    }

    private companion object {
        val MODELS = listOf("openai/gpt-oss-120b", "qwen/qwen3.8-27b", "openai/gpt-oss-20b")
        val RETRY_WITH_NEXT = setOf(400, 403, 404, 413, 429, 500, 502, 503)
    }
}
