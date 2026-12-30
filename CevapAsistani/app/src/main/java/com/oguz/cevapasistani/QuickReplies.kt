package com.oguz.cevapasistani

import java.util.Locale

/** Yapay zekâ kullanmadan, mesajdaki kelimelere göre anında cevap önerir. */
class QuickReplies(customRules: String) {
    private class Rule(val keywords: List<String>, val replies: List<String>)

    /** [matched] false ise mesaj tanınmamıştır; cevaplar genel geçerdir ve kendiliğinden yazılmamalıdır. */
    data class Result(val replies: List<String>, val matched: Boolean)

    private val custom = parse(customRules)

    fun suggest(chat: Chat): Result {
        val waiting = chat.messages.takeLastWhile { !it.fromMe }
        if (waiting.isEmpty()) return Result(FOLLOW_UPS, matched = false)
        // Art arda gelen mesajlarda en yenisi önce gelir; tanınmazsa bir öncekine bakılır.
        for (message in waiting.asReversed()) {
            if (message.text == NON_TEXT_MESSAGE) return Result(NON_TEXT_REPLIES, matched = false)
            val words = " ${normalize(message.text)} "
            val replies = (custom + BUILT_IN).filter { rule -> rule.keywords.any { it in words } }
                .flatMap { it.replies }.distinct().take(MAX_REPLIES)
            if (replies.isNotEmpty()) return Result(replies, matched = true)
        }
        return Result(GENERIC, matched = false)
    }

    companion object {
        // BUILT_IN çözümlenirken kullanıldığı için ondan önce tanımlı olmalı.
        private val FOLD = mapOf('ı' to 'i', 'ş' to 's', 'ğ' to 'g', 'ü' to 'u', 'ö' to 'o', 'ç' to 'c', 'â' to 'a', 'î' to 'i', 'û' to 'u')

        private const val MAX_REPLIES = 4

        private val FOLLOW_UPS = listOf("Müsait olunca haber verir misin?", "Ne durumdayız?", "Tamamdır, bekliyorum").map(::casual)
        private val NON_TEXT_REPLIES = listOf("Aldım, bakıyorum", "Şu an bakamıyorum, yazar mısın?", "Birazdan bakıp dönerim").map(::casual)
        private val GENERIC = listOf("Tamamdır", "Bakıp haber vereyim", "Şu an müsait değilim, birazdan yazarım").map(::casual)

        // Sıra önemli: söz veren cevaplar yerine bağlayıcı olmayanlar ve daha özel kurallar önce gelir.
        private val BUILT_IN = parse(
            """
            başın sağ olsun, başınız sağ olsun = Dostlar sağ olsun | Teşekkür ederim, sağ olun
            borç, atabilir misin, para lazım, para gönder, para at, iban, ödeme = Bakıp haber vereyim | Şu an müsait değilim maalesef | Ne kadar lazım, ne zamana?
            bıktım, yeter artık, sinir, rezalet, kaç gündür, gündür aynı, hâlâ, hala bekliyorum, nerde kaldı, nerede kaldı = Haklısın, kusura bakma | Hemen ilgileniyorum | Bakıp net bilgi vereyim
            son ne olur, ne kadar, kaç para, fiyat, kaça, ücret, indirim = Bakıp fiyatı yazayım | Sizin düşündüğünüz rakam nedir? | Son fiyatı birazdan yazarım
            olumsuz, olmaz, olmadı, olmuyor, değil, gelemem, gelemiyorum, yapamam, iptal = Anladım, sağlık olsun | Peki, nasıl yapalım? | Tamam, başka zaman bakarız
            duruyor mu, var mı, satıldı mı = Evet duruyor | Bakıp yazayım | Maalesef kalmadı
            avukat = Tamamdır, konuşunca haber ver | Sonucu bana da yazar mısın? | Tamam, haber bekliyorum
            geliyor musun, gelir misin, gelsene, gelsenize, gelecek misin, geliyon mu, geliyor musunuz, buluşalım, görüşelim = Olur, gelirim | Bakıp haber vereyim | Bugün zor, başka gün olur mu?
            gelsin, gelebilirsin, gel = Tamamdır, geliyorum | Kaçta geleyim? | Olur, haberleşiriz
            nerdesin, neredesin, nerdesiniz, neredesiniz = Yoldayım | Birazdan oradayım | Dışarıdayım, ne oldu?
            kaçta, saat kaç, ne zaman, hangi gün = Bakıp saatini yazayım | Sana ne zaman uyar? | Netleşince haber veririm
            ara beni, arar mısın, arayabilir misin, müsait misin, müsait misiniz = Birazdan ararım | Şu an müsait değilim, sonra konuşalım | Müsaidim, arayabilirsin
            nasılsın, nasılsınız, naber, ne haber, nasıl gidiyor, iyi misin = İyiyim, sen nasılsın? | İyidir, senden naber? | Çok şükür iyiyim, sen?
            ne yapıyorsun, napıyorsun, napıyosun, napiyon, ne yapıyosun = İyidir, sen ne yapıyorsun? | Çalışıyorum, sen? | Evdeyim, sen napıyorsun?
            haber ver, haberleşiriz, haber veririm, yazarım, dönerim, konuşayım, bakayım = Tamamdır, haber bekliyorum | Olur, haberleşiriz | Tamam, sorun değil
            özür, kusura bakma, pardon = Önemli değil | Sorun yok, olur öyle | Estağfurullah
            teşekkür, sağ ol, sağol, eyvallah, saolasın, saol = Rica ederim | Ne demek, her zaman | Eyvallah
            doğum günü, iyi ki doğdun, mutlu yıllar = Çok teşekkür ederim | Sağ ol, çok naziksin | Teşekkürler, hep birlikte
            bayramın, bayramınız = Sizin de bayramınız mübarek olsun | Teşekkür ederim, iyi bayramlar
            geçmiş olsun = Teşekkür ederim | Sağ ol, eksik olma
            günaydın = Günaydın | Günaydın, nasılsın?
            iyi geceler = İyi geceler | Sana da iyi geceler
            iyi akşamlar = İyi akşamlar | İyi akşamlar, buyurun
            kolay gelsin = Sağ ol, sana da | Teşekkürler, buyurun
            selamün aleyküm, selamun aleykum, selamünaleyküm, sa = Aleyküm selam | Aleyküm selam, buyurun
            aleyküm = Nasılsın? | Hoş geldin
            selam, selamlar, merhaba, merhabalar, slm, mrb = Merhaba, nasılsın? | Merhaba, buyurun | Selam
            görüşürüz, hoşça kal, güle güle, bay bay = Görüşürüz | Görüşürüz, kendine iyi bak
            tamam, tamamdır, tmm, olur, peki, anlaştık, oldu = Tamamdır, görüşürüz | Anlaştık | Haberleşiriz
            """,
        ).map { Rule(it.keywords, it.replies.map(::casual)) }

        /** Her satır: "kelime, kelime = cevap | cevap". Eksik satırlar atlanır. */
        private fun parse(text: String): List<Rule> = text.lines().mapNotNull { line ->
            val keywords = line.substringBefore('=', "").split(',').map(::normalize).filter { it.isNotEmpty() }
            val replies = line.substringAfter('=', "").split('|').map { it.trim() }.filter { it.isNotEmpty() }
            // Kelime başından aranır. Uzunlar ek alabilir ("avukat" -> "avukatla"); kısalar tam
            // eşleşmeli ki "gel", "gelecek hafta" ile karışmasın.
            if (keywords.isEmpty() || replies.isEmpty()) null else Rule(keywords.map { if (it.length >= 5) " $it" else " $it " }, replies)
        }

        /** "Nasılsınn?" ve "nasilsin" aynı sayılır: küçük harf, Türkçe harfsiz, uzatmasız, noktalamasız. */
        fun normalize(text: String): String = text.lowercase(Locale.forLanguageTag("tr"))
            .map { FOLD[it] ?: it }.joinToString("")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .replace(Regex("(\\p{L})\\1+"), "$1")
            .trim()
    }
}
