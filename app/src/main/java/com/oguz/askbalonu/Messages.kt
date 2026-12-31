package com.oguz.askbalonu

import android.content.Context
import org.json.JSONArray

/** [note] yalnızca balonda görünür (ör. film cevabı), kopyalanmaz. */
data class Message(val text: String, val note: String? = null)

data class Category(val title: String, val messages: List<Message>)

object Messages {
    private fun category(title: String, vararg texts: String) =
        Category(title, texts.map { Message(it) })

    val builtIn = listOf(
        category(
            "💕 Tatlı",
            "Bugün seni 3 kez düşündüm. Biri sabahtan akşama kadar sürdü.",
            "Doktor günde 2 litre su ve bol bol sen dedi.",
            "Acil durum! 🚨 Sarılma seviyem kritik düzeyde.",
            "Bir dilek hakkım olsa boşa giderdi, sen zaten varsın.",
            "Adını duyunca gülümsüyorum, yolda deli sanıyorlar.",
            "Günün en güzel bildirimi senden gelen 💌",
            "Seni özleme rekorumu bugün yine kırdım 🏆",
            "Yanımda olsan şu an her şey tamamdı.",
        ),
        category(
            "😂 Komik",
            "Telefonumun şarjı %5, sana sevgim %100. Önceliğim belli.",
            "Şikayetim var: Çok tatlısın, işime odaklanamıyorum. Yetkili kim?",
            "Seni patatesten bile çok seviyorum. Bunun ne kadar ciddi olduğunu biliyorsun 🍟",
            "Trip atacaksan haber ver, çay koyayım ☕",
            "Son görülmene değil, son gülüşüne bakıyorum. (Tamam, ikisine de bakıyorum.)",
            "Kalbimde kiracı değilsin, tapu sende 🏠",
            "Seni sevmek ücretsiz ama kahve ısmarlaman gerekiyor.",
            "Haklısın. (Bu mesajı kaydet, bir daha gelmeyebilir.)",
        ),
        Category(
            "🎬 Film bul",
            listOf(
                Message("Bu hangi film? 🚢🧊💔", "Titanic"),
                Message("Bu hangi film? 🦁👑", "Aslan Kral"),
                Message("Bu hangi film? 🐠🔍", "Kayıp Balık Nemo"),
                Message("Bu hangi film? 🕷️🧑", "Örümcek Adam"),
                Message("Bu hangi film? 👽🚲🌕", "E.T."),
                Message("Bu hangi film? 🎈🏠👴", "Yukarı Bak"),
                Message("Bu hangi film? 🐀👨‍🍳🇫🇷", "Ratatuy"),
                Message("Bu hangi film? ⚡👓🧙", "Harry Potter"),
                Message("Bu hangi film? 👸❄️⛄", "Karlar Ülkesi"),
            ),
        ),
        category(
            "🤔 Bu mu o mu",
            "Deniz mi, dağ mı? 🌊⛰️",
            "Çay mı, kahve mi? ☕",
            "Evde film mi, dışarıda yemek mi? 🍿🍝",
            "Sabah insanı mı, gece kuşu mu? 🌅🦉",
            "Tatlı mı, tuzlu mu? 🍰🥨",
            "Mesaj mı, sesli arama mı? 📱",
            "Geçmişe mi, geleceğe mi yolculuk? ⏳",
        ),
        category(
            "🎯 Sorular",
            "Beni ne kadar tanıyorsun? En sevdiğim yemek ne? Bilemezsen kahve senden 😏",
            "İlk buluşmamızda aklından geçen ilk şey neydi?",
            "Beni 3 emojiyle anlat!",
            "Birlikte bir yere ışınlansak nereye giderdik?",
            "Bizim şarkımız hangisi olsun? 🎵",
            "En çok hangi huyuma gülüyorsun?",
            "2 doğru 1 yalan oynayalım mı? Önce sen başla!",
            "Sırayla hikâye yazalım: Bir gün ikimiz bir uzay gemisi bulduk...",
        ),
    )

    const val OWN_TITLE = "✍️ Benim"

    fun all(context: Context) =
        builtIn + Category(OWN_TITLE, own(context).map { Message(it) })

    private fun prefs(context: Context) =
        context.getSharedPreferences("messages", Context.MODE_PRIVATE)

    fun own(context: Context): List<String> {
        val array = JSONArray(prefs(context).getString("own", "[]"))
        return List(array.length()) { array.getString(it) }
    }

    /** Boş ya da zaten kayıtlı mesajı eklemez. */
    fun add(context: Context, text: String): Boolean {
        val clean = text.trim()
        val current = own(context)
        if (clean.isEmpty() || clean in current) return false
        save(context, current + clean)
        return true
    }

    fun remove(context: Context, text: String) = save(context, own(context) - text)

    private fun save(context: Context, list: List<String>) =
        prefs(context).edit().putString("own", JSONArray(list).toString()).apply()
}
