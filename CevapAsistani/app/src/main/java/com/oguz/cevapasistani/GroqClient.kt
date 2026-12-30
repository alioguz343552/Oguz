package com.oguz.cevapasistani

import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Groq'un ücretsiz bulut yapay zekâsı. Bütün çağrılar ağ kullanır; arka planda çağır. */
class GroqClient(private val key: String, private val baseUrl: String = "https://api.groq.com/openai/v1") {
    private class HttpError(val code: Int, val body: String) : IOException("HTTP $code")

    fun suggest(chat: Chat, notes: String, avoid: List<String>): List<String> = friendly {
        var last: Exception? = null
        for (model in MODELS) {
            try {
                return@friendly ReplyPrompt.parse(ask(ReplyPrompt.request(chat, notes, avoid), model))
            } catch (e: HttpError) {
                // 429: sınırlar model başınadır. 400/404: model kaldırılmış veya çıktısı bozuk olabilir.
                if (e.code !in RETRY_WITH_NEXT) throw e
                last = e
            } catch (e: ReplyException) {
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
        body.put("model", model).put("reasoning_effort", if (model == MODELS.first()) "high" else "medium").put("include_reasoning", false),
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
        val MODELS = listOf("openai/gpt-oss-120b", "openai/gpt-oss-20b")
        val RETRY_WITH_NEXT = setOf(400, 404, 413, 429)
    }
}
