package com.oguz.cevapasistani

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/** Baloncuğa dokunulan sohbetlerin mesajları. Yalnızca uygulamanın kendi klasöründe, kişi başına bir dosya. */
class ChatHistory(private val dir: File) {

    /** Ekrandaki mesajları kayda ekler ve önceki mesajlarla birlikte döndürür. */
    fun remember(chat: Chat): Chat {
        val merged = merge(load(chat.contact), chat.messages).takeLast(MAX_STORED)
        dir.mkdirs()
        val target = file(chat.contact)
        val temporary = File(dir, target.name + ".tmp")
        temporary.writeText(encode(merged)) // yarıda kesilirse eski kayıt bozulmasın
        temporary.renameTo(target)
        return chat.copy(messages = merged)
    }

    fun clear() {
        dir.deleteRecursively()
    }

    private fun load(contact: String): List<ChatMessage> = try {
        val array = JSONArray(file(contact).takeIf { it.exists() }?.readText() ?: "[]")
        (0 until array.length()).map(array::getJSONObject)
            .map { ChatMessage(it.getBoolean("me"), it.getString("text"), it.getString("time")) }
    } catch (e: JSONException) {
        emptyList()
    }

    private fun encode(messages: List<ChatMessage>) = JSONArray(
        messages.map { JSONObject().put("me", it.fromMe).put("text", it.text).put("time", it.time) },
    ).toString()

    // Kişi adı dosya adında geçersiz karakter içerebilir.
    private fun file(contact: String) = File(
        dir,
        MessageDigest.getInstance("SHA-256").digest(contact.toByteArray()).joinToString("") { "%02x".format(it) } + ".json",
    )

    companion object {
        private const val MAX_STORED = 200

        /** [screen], [stored] ile çakışan kısmı iki kez yazmadan sonuna eklenir. */
        fun merge(stored: List<ChatMessage>, screen: List<ChatMessage>): List<ChatMessage> {
            for (size in minOf(stored.size, screen.size) downTo 1) {
                if (stored.takeLast(size) == screen.take(size)) return stored + screen.drop(size)
            }
            // Silinen veya düzenlenen mesaj birebir eşleşmeyi bozar; ortak bir mesajdan hizalanır.
            screen.forEachIndexed { index, message ->
                val position = stored.lastIndexOf(message)
                if (position >= 0) return stored.take(maxOf(0, position - index)) + screen
            }
            return stored + screen
        }
    }
}
