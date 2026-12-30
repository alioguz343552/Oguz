package com.oguz.cevapasistani

import java.util.Locale

/** Yapay zekâ kullanmadan, mesajdaki kelimelere göre anında cevap önerir. */
class QuickReplies(customRules: String) {
    private class Rule(val keywords: List<String>, val replies: List<String>, val safe: Boolean)

    /** [matched] false ise mesaj tanınmamıştır; cevaplar genel geçerdir. */
    data class Result(val replies: List<String>, val matched: Boolean)

    private val custom = parse(customRules)

    fun suggest(chat: Chat): Result {
        val waiting = chat.messages.takeLastWhile { !it.fromMe }
        if (waiting.isEmpty()) return Result(FOLLOW_UPS, matched = false)
        // Art arda gelen mesajlarda en yenisi önce gelir; tanınmazsa bir öncekine bakılır.
        for (message in waiting.asReversed()) {
            if (message.text == NON_TEXT_MESSAGE) return Result(NON_TEXT_REPLIES, matched = false)
            val words = words(message)
            val replies = (custom + BUILT_IN).filter { it.matches(words) }
                .flatMap { it.replies }.distinct().take(MAX_REPLIES)
            if (replies.isNotEmpty()) return Result(replies, matched = true)
        }
        return Result(GENERIC, matched = false)
    }

    /**
     * Kendiliğinden yazılabilecek cevap; emin olunamıyorsa null.
     * Yerleşik cevaplar yalnızca bekleyen her mesaj baştan sona selam, teşekkür gibi sözlerden oluşuyorsa
     * yazılır. Kullanıcının kendi kuralında, son mesajda kelimenin geçmesi yeterlidir.
     */
    fun autoReply(chat: Chat): String? {
        val waiting = chat.messages.takeLastWhile { !it.fromMe }
        if (waiting.isEmpty() || waiting.any { it.text == NON_TEXT_MESSAGE }) return null
        val last = words(waiting.last())
        custom.firstOrNull { it.matches(last) }?.let { return it.replies.first() }
        if (!waiting.all { isFullyUnderstood(words(it)) }) return null
        return SAFE.firstOrNull { it.matches(last) }?.replies?.first()
    }

    private fun Rule.matches(words: String) = keywords.any { it in words }

    /** Bilinen sözler çıkarılınca geriye yalnızca "kanka", "çok" gibi anlamı değiştirmeyen kelimeler kalmalı. */
    private fun isFullyUnderstood(words: String): Boolean {
        var rest = words
        for (keyword in SAFE.flatMap { it.keywords }) {
            val suffix = if (keyword.endsWith(' ')) "" else "\\p{L}*"
            rest = rest.replace(Regex(Regex.escape(keyword) + suffix), " ")
        }
        return rest != words && rest.split(' ').all { it.isEmpty() || it in FILLERS }
    }

    /** "Güzel değil mi?" olumsuz bir cümle değildir. */
    private fun words(message: ChatMessage) = " ${normalize(message.text)} ".replace(" degil mi ", " ")

    companion object {
        // BUILT_IN çözümlenirken kullanıldığı için ondan önce tanımlı olmalı.
        private val FOLD = mapOf('ı' to 'i', 'ş' to 's', 'ğ' to 'g', 'ü' to 'u', 'ö' to 'o', 'ç' to 'c', 'â' to 'a', 'î' to 'i', 'û' to 'u')

        private const val MAX_REPLIES = 4

        private val FOLLOW_UPS = listOf("Müsait olunca haber verir misin?", "Ne durumdayız?", "Tamamdır, bekliyorum").map(::casual)
        private val NON_TEXT_REPLIES = listOf("Aldım, bakıyorum", "Şu an bakamıyorum, yazar mısın?", "Birazdan bakıp dönerim").map(::casual)
        private val GENERIC = listOf("Tamamdır", "Bakıp haber vereyim", "Şu an müsait değilim, birazdan yazarım").map(::casual)

        // "*": kendiliğinden yazılabilir; bilgi vermez, söz vermez.
        // Sıra önemli: söz veren cevaplar yerine bağlayıcı olmayanlar ve daha özel kurallar önce gelir.
        private val BUILT_IN = parse(
            """
            * başın sağ olsun, başınız sağ olsun = Dostlar sağ olsun | Teşekkür ederim, sağ olun
            borç, atabilir misin, para lazım, para gönderir misin, para gönderebilir, para göndersene, para atar mısın, para atsana, iban, ödeme ne zaman, ödemeyi ne zaman = Bakıp haber vereyim | Şu an müsait değilim maalesef | Ne kadar lazım, ne zamana?
            bıktım, yeter artık, sinir oldum, sinirlendim, rezalet, kaç gündür, gündür aynı, hala bekliyorum, hala gelmedi, nerde kaldı, nerede kaldı = Haklısın, kusura bakma | Hemen ilgileniyorum | Bakıp net bilgi vereyim
            son ne olur, ne kadara, ne kadar tutar, ne kadar eder, bu ne kadar, kaç para, fiyat, kaça, ücret, indirim = Bakıp fiyatı yazayım | Sizin düşündüğünüz rakam nedir? | Son fiyatı birazdan yazarım
            olumsuz, olmaz, olmadı, olmuyor, değil, gelemem, gelemiyorum, yapamam, iptal = Anladım, sağlık olsun | Peki, nasıl yapalım? | Tamam, başka zaman bakarız
            duruyor mu, satıldı mı, stokta var mı = Evet duruyor | Bakıp yazayım | Maalesef kalmadı
            avukat = Tamamdır, konuşunca haber ver | Sonucu bana da yazar mısın? | Tamam, haber bekliyorum
            geliyor musun, gelir misin, gelsene, gelsenize, gelecek misin, geliyon mu, geliyor musunuz, buluşalım, görüşelim = Olur, gelirim | Bakıp haber vereyim | Bugün zor, başka gün olur mu?
            gelsin, gelebilirsin, gel = Tamamdır, geliyorum | Kaçta geleyim? | Olur, haberleşiriz
            nerdesin, neredesin, nerdesiniz, neredesiniz = Yoldayım | Birazdan oradayım | Dışarıdayım, ne oldu?
            kaçta, saat kaç, ne zaman, hangi gün = Bakıp saatini yazayım | Sana ne zaman uyar? | Netleşince haber veririm
            ara beni, arar mısın, arayabilir misin, müsait misin, müsait misiniz = Birazdan ararım | Şu an müsait değilim, sonra konuşalım | Müsaidim, arayabilirsin
            * nasılsın, nasılsınız, naber, ne haber, nasıl gidiyor, iyi misin = İyiyim, sen nasılsın? | İyidir, senden naber? | Çok şükür iyiyim, sen?
            * ne yapıyorsun, napıyorsun, napıyosun, napiyon, ne yapıyosun = İyidir, sen ne yapıyorsun? | Çalışıyorum, sen? | Evdeyim, sen napıyorsun?
            haber ver, haberleşiriz, haber veririm, yazarım, dönerim, konuşayım, bakayım = Tamamdır, haber bekliyorum | Olur, haberleşiriz | Tamam, sorun değil
            özür, kusura bakma, pardon = Önemli değil | Sorun yok, olur öyle | Estağfurullah
            * teşekkür, sağ ol, sağol, eyvallah, saolasın, saol = Rica ederim | Ne demek, her zaman | Eyvallah
            * doğum günü, iyi ki doğdun, mutlu yıllar = Çok teşekkür ederim | Sağ ol, çok naziksin | Teşekkürler, hep birlikte
            * bayramın, bayramınız, iyi bayramlar, hayırlı bayramlar = Sizin de bayramınız mübarek olsun | Teşekkür ederim, iyi bayramlar
            * geçmiş olsun = Teşekkür ederim | Sağ ol, eksik olma
            * günaydın = Günaydın | Günaydın, nasılsın?
            * iyi geceler = İyi geceler | Sana da iyi geceler
            * iyi akşamlar = İyi akşamlar | İyi akşamlar, buyurun
            * kolay gelsin = Sağ ol, sana da | Teşekkürler, buyurun
            * selamün aleyküm, selamın aleyküm, selamünaleyküm, sa = Aleyküm selam | Aleyküm selam, buyurun
            * aleyküm = Nasılsın? | Hoş geldin
            * selam, selamlar, merhaba, merhabalar, slm, mrb = Merhaba, nasılsın? | Merhaba, buyurun | Selam
            * görüşürüz, hoşça kal, güle güle, bay bay = Görüşürüz | Görüşürüz, kendine iyi bak
            tamam, tamamdır, tmm, olur, peki, anlaştık, oldu = Tamamdır, görüşürüz | Anlaştık | Haberleşiriz
            """,
        ).map { Rule(it.keywords, it.replies.map(::casual), it.safe) }

        private val SAFE = BUILT_IN.filter { it.safe }

        private val FILLERS = (
            "kanka kankam kardeşim kardeş abi abim abicim abla ablam usta hocam canım aşkım hayatım bebeğim tatlım güzelim dostum " +
                "reis bro baba anne oğlum kızım efendim bey hanım ya valla çok da de sana size senin sizin ederim ederiz " +
                "herkese hepinize tekrar şimdiden kutlu mübarek olsun"
            ).split(' ').map(::normalize).toSet()

        /** Her satır: "kelime, kelime = cevap | cevap". Eksik satırlar atlanır. */
        private fun parse(text: String): List<Rule> = text.lines().mapNotNull { line ->
            val keywords = line.substringBefore('=', "").split(',').map(::normalize).filter { it.isNotEmpty() }
            val replies = line.substringAfter('=', "").split('|').map { it.trim() }.filter { it.isNotEmpty() }
            // Kelime başından aranır. Uzunlar ek alabilir ("avukat" -> "avukatla"); kısalar tam
            // eşleşmeli ki "gel", "gelecek hafta" ile karışmasın.
            if (keywords.isEmpty() || replies.isEmpty()) null else Rule(
                keywords.map { if (it.length >= 5) " $it" else " $it " },
                replies,
                safe = line.trimStart().startsWith("*"),
            )
        }

        /** "Nasılsınn?" ve "nasilsin" aynı sayılır: küçük harf, Türkçe harfsiz, uzatmasız, noktalamasız. */
        fun normalize(text: String): String = text.lowercase(Locale.forLanguageTag("tr"))
            .map { FOLD[it] ?: it }.joinToString("")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .replace(Regex("(\\p{L})\\1+"), "$1")
            .trim()
    }
}
