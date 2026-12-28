package com.oguz.cevapasistani

import org.json.JSONArray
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
        listOf(ChatMessage(true, "Yarın geleyim mi\ndükkana", "20:12"), ChatMessage(false, "Tamam", "22:26")),
    )

    private fun response(content: String) = JSONObject()
        .put("choices", JSONArray().put(JSONObject().put("message", JSONObject().put("content", content))))
        .toString()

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

    @Test fun `istek sohbeti ve notlari tasir`() {
        val messages = ReplyPrompt.request(chat, "Kısa yaz").getJSONArray("messages")
        assertTrue(messages.getJSONObject(0).getString("content").endsWith("Kısa yaz"))
        val last = messages.getJSONObject(messages.length() - 1)
        assertEquals("user", last.getString("role"))
        assertTrue(last.getString("content").contains("Ben: Yarın geleyim mi dükkana\nKarşı taraf: Tamam\n"))
    }

    @Test fun `cevaplar okunur, bozuk cikti anlasilir hata verir`() {
        assertEquals(listOf("Olur", "Peki"), ReplyPrompt.parse(response("""{"replies":["Olur"," ","Peki","Olur"]}""")))
        for (bad in listOf("""{"replies":["Ol""", """{"replies":[]}""", "")) {
            assertThrows(ReplyException::class.java) { ReplyPrompt.parse(response(bad)) }
        }
        assertThrows(ReplyException::class.java) { ReplyPrompt.parse("{}") }
    }
}
