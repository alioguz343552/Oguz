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
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.file.Files
import kotlin.concurrent.thread

class ReplyTest {
    private val chat = Chat(
        "Ayşe",
        listOf(ChatMessage(true, "Akşam uğrayayım mı\neve", "20:00"), ChatMessage(false, "Tamam", "21:00")),
    )

    private fun response(content: String) = JSONObject()
        .put("choices", JSONArray().put(JSONObject().put("message", JSONObject().put("content", content))))
        .toString()

    @Test fun `gonderen dogru bulunur`() {
        // Gerçek ekran ölçüleri (genişlik 982)
        assertFalse(isFromMe(false, 70, 511, 0, 982))
        assertFalse(isFromMe(false, 70, 759, 0, 982))
        assertTrue(isFromMe(false, 271, 925, 0, 982))
        assertTrue(isFromMe(true, 70, 511, 0, 982))
    }

    @Test fun `yalniz karsi tarafin son mesaji cevap bekler`() {
        assertNull(chat.copy(messages = chat.messages.take(1)).pendingKey)
        assertNotEquals(chat.pendingKey, chat.copy(messages = chat.messages + chat.messages.last()).pendingKey)
    }

    private fun quick(vararg texts: String, custom: String = "") =
        QuickReplies(custom).suggest(Chat("x", texts.map { ChatMessage(false, it, "1") }))

    @Test fun `hazir cevap mesaja uyar`() {
        assertEquals("iyiyim sen nasılsın?", quick("Kankaa nasılsınn? napıyosun?").replies.first())
        assertEquals("tamamdır konuşunca haber ver", quick("Avukata sorayım").replies.first())
        assertEquals("bakıp fiyatı yazayım", quick("Son ne olur?").replies.first())
        assertEquals("olur gelirim", quick("Oğlum akşam yemeğe GELİYOR MUSUN").replies.first())
        assertEquals("bakıp haber vereyim", quick("Kanka bana 2 bin lira atabilir misin").replies.first())
        assertEquals("haklısın kusura bakma", quick("3 gündür aynı şeyi söylüyorsun artık bıktım").replies.first())
        assertEquals("tamamdır görüşürüz", quick("Tamam").replies.first())
        assertEquals("bakıp fiyatı yazayım", quick("Fiyatını öğrenebilir miyim").replies.first())
        assertEquals("anladım sağlık olsun", quick("tamam değil bu").replies.first())
        assertEquals("dostlar sağ olsun", quick("Başın sağ olsun").replies.first())
        assertEquals("aleyküm selam", quick("Selamün aleyküm").replies.first())
    }

    @Test fun `cevap imlasiz yazilir, anlam bozulmaz`() {
        assertEquals("hadi ya üzüldüm ne dediler?", casual("Hadi ya, üzüldüm... Ne dediler?"))
        assertEquals("iyi misin? aliye 14:30 dedim 1.500 TL", casual("İyi misin?! Ali'ye 14:30 dedim, 1.500 TL."))
        assertEquals("tamam geliyorum :)", casual("“Tamam,geliyorum” :)"))
        assertEquals("bak https://a.com/x?y=1", casual("Bak: https://a.com/x?y=1"))
        assertEquals("If you want", casual("If you want."))
    }

    @Test fun `son mesaj bizdense karsi taraf yerine cevap istenmez`() {
        fun last(chat: Chat) = ReplyPrompt.request(chat, "").getJSONArray("messages").let { it.getJSONObject(it.length() - 1).getString("content") }
        assertTrue("Karşı tarafın yerine konuşma" in last(chat.copy(messages = chat.messages.take(1))))
        assertFalse("Karşı tarafın yerine konuşma" in last(chat))
    }

    @Test fun `yazim ozeti yeterli mesaj olunca eklenir`() {
        fun last(chat: Chat) = ReplyPrompt.request(chat, "").getJSONArray("messages").let { it.getJSONObject(it.length() - 1).getString("content") }
        assertFalse("genelde" in last(chat))
        val mine = List(5) { ChatMessage(true, if (it == 0) "tamam canım 😊" else "olur canım", "1") }
        assertTrue("genelde 2 kelime civarı yazıyor, emoji ara sıra" in last(Chat("x", mine)))
    }

    @Test fun `taninmayan mesaj kendiliginden yazilmaz`() {
        assertFalse(quick("Güzel bir araba").matched) // "gel" ile karışmaz
        assertFalse(quick(NON_TEXT_MESSAGE).matched)
        assertTrue(quick("Selam", "Güzel bir araba").matched)
    }

    private fun auto(vararg texts: String, custom: String = "") =
        QuickReplies(custom).autoReply(Chat("x", texts.map { ChatMessage(false, it, "1") }))

    @Test fun `otomatik yazma yalniz tamami anlasilan mesajda calisir`() {
        assertEquals("aleyküm selam", auto("Selamın aleyküm kardeşim"))
        assertEquals("iyiyim sen nasılsın?", auto("Selam kanka", "Nasılsın?"))
        assertEquals("rica ederim", auto("Çok teşekkür ederimm 😊"))
        assertEquals("dostlar sağ olsun", auto("Başın sağ olsun"))
        assertEquals("sizin de bayramınız mübarek olsun", auto("İyi bayramlar"))
        assertEquals("çok teşekkür ederim", auto("Doğum günün kutlu olsun canım"))
        for (text in listOf(
            "Vaktin var mı?", "Ne kadar güzel olmuş", "Güzel değil mi?", "Sınır kapısındayım", "Hala bizde", "Ödemeyi yaptım",
            "Bu akşam gelir misin", "Bana 2 bin lira atabilir misin", "Tamam", "Sağ ol gelemem", "Selam babam hastanede", "😊", "?",
        )) assertNull(text, auto(text))
        assertNull(auto("Babam hastanede", "Selam"))
        assertNull(auto("Selam", NON_TEXT_MESSAGE))
        assertNull(auto())
        assertEquals("Merkez Mah. No 5", auto("Kanka adres neydi", custom = "adres = Merkez Mah. No 5"))
    }

    @Test fun `yanlis kelime eslesmesi onerilmez`() {
        for (text in listOf("Vaktin var mı?", "Ne kadar güzel olmuş", "Güzel değil mi?", "Sınır kapısındayım", "Hala bizde", "Ödemeyi yaptım", "Sana para gönderdim"))
            assertFalse(text, quick(text).matched)
    }

    @Test fun `kullanicinin cevabi once gelir, bozuk satir atlanir`() {
        val custom = "bozuk satır\n= boş\nAdres, fiyat = Listeyi atıyorum | Uğrayın\n"
        assertEquals("Listeyi atıyorum", quick("Fiyat nedir", custom = custom).replies.first())
    }

    @Test fun `istek sohbeti ve notlari tasir`() {
        val messages = ReplyPrompt.request(chat, "Kısa yaz").getJSONArray("messages")
        assertTrue(messages.getJSONObject(0).getString("content").endsWith("Kısa yaz"))
        val last = messages.getJSONObject(messages.length() - 1)
        assertEquals("user", last.getString("role"))
        assertTrue(last.getString("content").contains("Ben (20:00): Akşam uğrayayım mı eve\nKarşı taraf (21:00): Tamam\n"))
    }

    /** [answers] sırayla döner; gelen isteklerin modellerini döndürür. */
    private fun withServer(vararg answers: Pair<Int, String>, gemini: Boolean = false, block: (AiClient) -> Unit): List<String> {
        val models = mutableListOf<String>()
        ServerSocket(0, 5, InetAddress.getByName("127.0.0.1")).use { server ->
            val worker = thread {
                for ((code, body) in answers) server.accept().use { socket ->
                    val input = socket.getInputStream()
                    val head = StringBuilder()
                    while (!head.endsWith("\r\n\r\n")) head.append(input.read().toChar())
                    val length = Regex("(?i)content-length: (\\d+)").find(head)!!.groupValues[1].toInt()
                    val request = JSONObject(String(input.readNBytes(length)))
                    models += if ("Bearer anahtar" in head) request.getString("model") else "anahtarsız"
                    val bytes = body.toByteArray()
                    socket.getOutputStream().write(
                        "HTTP/1.1 $code X\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray() + bytes,
                    )
                }
            }
            val url = "http://127.0.0.1:${server.localPort}"
            block(AiClient(if (gemini) "anahtar" else "", "anahtar", url, url))
            worker.join(5_000)
        }
        assertFalse("anahtarsız" in models)
        return models
    }

    @Test fun `sinir dolunca diger model denenir`() {
        val ok = response("```json\n{\"replies\":[\"Olur\"]}\n```")
        val models = withServer(429 to "{}", 200 to ok) { 
            val suggestion = it.suggest(chat, "", emptyList())
            assertEquals(listOf("olur"), suggestion.replies)
            assertTrue("sınırı şimdilik doldu" in suggestion.note)
        }
        assertEquals(2, models.distinct().size)
    }

    @Test fun `gemini once denenir, olmazsa groq cevaplar`() {
        val ok = response("""{"anlam":"x","replies":["Olur","Peki"]}""")
        assertEquals(listOf("gemini-3.6-flash"), withServer(200 to ok, gemini = true) { assertEquals("", it.suggest(chat, "", emptyList()).note) })
        val badKey = """[{"error":{"code":400,"message":"Please pass a valid API key"}}]"""
        val models = withServer(400 to badKey, 200 to ok, gemini = true) {
            assertTrue("Gemini anahtarı geçersiz" in it.suggest(chat, "", emptyList()).note)
        }
        assertEquals(listOf("gemini-3.6-flash", "openai/gpt-oss-120b"), models)
        withServer(400 to badKey, 200 to ok, gemini = true) {
            assertEquals("Gemini anahtarı geçersiz, uygulamadan kontrol et.\nGroq çalışıyor (gpt-oss-120b, 0 sn).", it.check())
        }
    }

    @Test fun `mesgul model kisa sure tekrar denenmez`() {
        val ok = response("""{"anlam":"x","replies":["Olur","Peki"]}""")
        val models = withServer(503 to "{}", 200 to ok, 200 to ok, gemini = true) { client ->
            repeat(2) { assertEquals("", client.suggest(chat, "", emptyList()).note) }
        }
        assertEquals(listOf("gemini-3.6-flash", "gemini-flash-latest", "gemini-flash-latest"), models)
    }

    @Test fun `butun gemini modelleri mesgulse groq cevaplar`() {
        val ok = response("""{"anlam":"x","replies":["Olur","Peki"]}""")
        val busy = 503 to "{}"
        val models = withServer(busy, busy, busy, busy, 200 to ok, gemini = true) {
            assertTrue("Gemini şu an yoğun" in it.suggest(chat, "", emptyList()).note)
        }
        assertEquals("openai/gpt-oss-120b", models.last())
        assertEquals(5, models.distinct().size)
    }

    @Test fun `gemini dusunme duzeyini kabul etmezse onsuz denenir`() {
        val ok = response("""{"anlam":"x","replies":["Olur","Peki"]}""")
        val models = withServer(400 to "{}", 200 to ok, gemini = true) { it.suggest(chat, "", emptyList()) }
        assertEquals(listOf("gemini-3.6-flash", "gemini-3.6-flash"), models)
    }

    @Test fun `gecersiz anahtar bir kez denenir ve anlasilir yazilir`() {
        val models = withServer(401 to "{}") { client ->
            val error = assertThrows(ReplyException::class.java) { client.suggest(chat, "", emptyList()) }
            assertTrue(error.message!!.contains("geçersiz"))
        }
        assertEquals(1, models.size)
    }

    @Test fun `gecmis cakisan mesajlari tekrar yazmaz`() {
        fun m(vararg texts: String) = texts.map { ChatMessage(false, it, "1") }
        assertEquals(m("a", "b", "c", "d"), ChatHistory.merge(m("a", "b", "c"), m("b", "c", "d")))
        assertEquals(m("a", "b"), ChatHistory.merge(m("a", "b"), m("b")))
        assertEquals(m("a", "silindi", "c", "d"), ChatHistory.merge(m("a", "b", "c"), m("silindi", "c", "d")))
        assertEquals(m("a", "x"), ChatHistory.merge(m("a"), m("x")))
    }

    @Test fun `gecmis kisiye gore saklanir ve silinir`() {
        val history = ChatHistory(Files.createTempDirectory("gecmis").toFile())
        history.remember(chat)
        val next = Chat("Ayşe", listOf(ChatMessage(false, "Yeni", "23:00")))
        assertEquals(chat.messages + next.messages, history.remember(next).messages)
        assertEquals(1, history.remember(next.copy(contact = "Ali/Veli")).messages.size)
        history.clear()
        assertEquals(next.messages, history.remember(next).messages)
    }

    @Test fun `cevaplar okunur, bozuk cikti anlasilir hata verir`() {
        assertEquals(listOf("olur", "peki"), ReplyPrompt.parse(response("""{"anlam":"x","replies":["Olur"," ","Peki","Olur"]}""")).replies)
        for (bad in listOf("""{"replies":["Ol""", "```json\n{\"replies\":[\"Ol", """{"replies":[]}""", "")) {
            assertThrows(ReplyException::class.java) { ReplyPrompt.parse(response(bad)) }
        }
        assertThrows(ReplyException::class.java) { ReplyPrompt.parse("{}") }
    }
}
