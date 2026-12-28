package com.oguz.cevapasistani

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplyTest {
    private val chat = Chat(
        "Ayşe",
        listOf(ChatMessage(true, "Yarın geleyim mi", "20:12"), ChatMessage(false, "Tamam", "22:26")),
    )

    private fun response(stop: String, text: String) = MockResponse()
        .setHeader("content-type", "application/json")
        .setBody(
            JSONObject(
                """{"id":"msg_1","type":"message","role":"assistant","model":"claude-opus-5-6",
                "stop_reason":"$stop","stop_sequence":null,"usage":{"input_tokens":1,"output_tokens":1}}""",
            ).put("content", listOf(mapOf("type" to "text", "text" to text))).toString(),
        )

    private fun <T> withServer(response: MockResponse, block: (ReplyGenerator, MockWebServer) -> T): T =
        MockWebServer().use { server ->
            server.enqueue(response)
            block(ReplyGenerator("test-key", server.url("/").toString()), server)
        }

    @Test fun `gonderen dogru bulunur`() {
        // Ekran görüntüsündeki ölçüler (genişlik 982)
        assertFalse(isFromMe(false, 70, 511, 0, 982))
        assertFalse(isFromMe(false, 70, 759, 0, 982))
        assertTrue(isFromMe(false, 271, 925, 0, 982))
        assertTrue(isFromMe(true, 70, 511, 0, 982))
    }

    @Test fun `yalniz karsi tarafin son mesaji cevap bekler`() {
        assertNull(chat.copy(messages = chat.messages.take(1)).pendingKey)
        assertNotEquals(chat.pendingKey, chat.copy(messages = chat.messages + chat.messages.last()).pendingKey)
    }

    @Test fun `istek dogru gider ve cevaplar okunur`() =
        withServer(response("end_turn", """{"replies":["Tamamdır"," ","Görüşürüz"]}""")) { generator, server ->
            assertEquals(listOf("Tamamdır", "Görüşürüz"), generator.suggest(chat, "Kısa yaz"))
            val request = server.takeRequest()
            assertEquals("Bearer test-key", request.getHeader("Authorization"))
            assertTrue(request.getHeader("anthropic-beta")!!.contains("server-side-fallback-2026-07-01"))
            val body = JSONObject(request.body.readUtf8())
            assertEquals("claude-opus-5-6", body.getString("model"))
            assertEquals("default", body.getString("fallbacks"))
            assertEquals("low", body.getJSONObject("output_config").getString("effort"))
            assertTrue(body.getString("system").endsWith("Kısa yaz"))
            assertTrue(body.toString().contains("karşı taraf"))
        }

    @Test fun `ret ve gecersiz anahtar anlasilir hata verir`() {
        withServer(response("refusal", "")) { generator, _ ->
            assertThrows(ReplyException::class.java) { generator.suggest(chat, "") }
        }
        val denied = MockResponse().setResponseCode(401).setHeader("content-type", "application/json")
            .setBody("""{"type":"error","error":{"type":"authentication_error","message":"invalid x-api-key"}}""")
        withServer(denied) { generator, _ ->
            val error = assertThrows(ReplyException::class.java) { generator.suggest(chat, "") }
            assertTrue(error.message!!.contains("geçersiz"))
        }
    }

    @Test fun `bozuk cikti hata verir`() {
        assertThrows(ReplyException::class.java) { ReplyGenerator.parseReplies("""{"replies":[""") }
        assertThrows(ReplyException::class.java) { ReplyGenerator.parseReplies("""{"replies":[]}""") }
    }
}
