package com.oguz.cevapasistani

const val NON_TEXT_MESSAGE = "[metin olmayan mesaj: ses, fotoğraf, belge vb.]"

data class ChatMessage(val fromMe: Boolean, val text: String, val time: String)

data class Chat(val contact: String, val messages: List<ChatMessage>) {
    /** Cevap bekleyen son mesajı tanımlar; son mesaj bizdense null. */
    val pendingKey: String?
        get() = messages.lastOrNull()?.takeIf { !it.fromMe }?.let { last ->
            // Art arda aynı metin gelirse de ayırt edebilmek için bir önceki mesaj da dahil.
            val previous = messages.getOrNull(messages.size - 2)
            listOf(contact, previous?.text, last.text, last.time).joinToString("\u0000")
        }
}

/**
 * Onay tikleri yalnızca giden mesajlarda vardır. Tik yoksa (ör. silinmiş mesaj)
 * baloncuğun ekranın hangi kenarına yaslandığına bakılır.
 */
fun isFromMe(hasTicks: Boolean, left: Int, right: Int, windowLeft: Int, windowRight: Int): Boolean =
    hasTicks || (left - windowLeft) > (windowRight - right)
