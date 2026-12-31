package com.oguz.lafasistani

import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.min

enum class Ton(val kod: Char, val ad: String) {
    BENIM('b', "Benim"),
    HAZIR('h', "Hazır Cevap"),
    FLORT('f', "Flört"),
    ESPRI('e', "Espri"),
    KALITELI('k', "Kaliteli"),
    KURTARICI('s', "Kurtarıcı"),
}

data class Cevap(val metin: String, val ton: Ton)

class Konu(val ad: String, val tetikler: List<String>, val cevaplar: List<Cevap>, val genel: Boolean) {
    val kelimeler: List<List<String>> = if (genel) emptyList() else tetikler.map { Motor.kelimeler(it) }.filter { it.isNotEmpty() }
}

/** Gelen mesajı cevap bankasındaki konularla eşleştirir. Android'e bağımlı değildir. */
class Motor(banka: String, benimkiler: List<Pair<String, String>> = emptyList()) {

    val konular: List<Konu>
    private val turler: Map<String, Konu>
    private val agirlik: Map<String, Double>
    private val enAgir: Double

    init {
        val hepsi = benimkiler.map { (t, c) -> Konu(t, t.split('|').map { it.trim() }, listOf(Cevap(c, Ton.BENIM)), false) } + oku(banka)
        konular = hepsi.filter { !it.genel }
        turler = hepsi.filter { it.genel }.associateBy { it.ad }
        // Çok konuda geçen kelimeler (beni, sen...) daha az belirleyicidir.
        val sayi = HashMap<String, Int>()
        for (k in konular) for (w in k.kelimeler.flatten().toSet()) sayi.merge(w, 1, Int::plus)
        val n = konular.size.toDouble()
        agirlik = sayi.mapValues { ln(1 + n / it.value) }
        enAgir = ln(1 + n)
    }

    fun oner(mesaj: String): List<Cevap> {
        val kucuk = mesaj.lowercase(TR)
        ciddi(kucuk)?.let { return turler[it]?.cevaplar.orEmpty() }

        val puanli = eslesmeler(mesaj)
        val sonuc = LinkedHashMap<String, Cevap>()
        val esik = (puanli.firstOrNull()?.second ?: 0.0) * 0.85
        puanli.takeWhile { it.second >= esik }.take(3).forEach { (k, _) -> k.cevaplar.forEach { sonuc.putIfAbsent(it.metin, it) } }
        // İyi eşleşme varsa genel cevaplar araya karışıp isabeti düşürmesin.
        if (sonuc.values.none { it.ton != Ton.BENIM }) turler[tur(kucuk)]?.cevaplar?.forEach { sonuc.putIfAbsent(it.metin, it) }
        return sirala(sonuc.values.toList())
    }

    fun eslesmeler(mesaj: String): List<Pair<Konu, Double>> {
        val parcalar = mesaj.split(Regex("[.!?…\n,;]+")).map { kelimeler(it) }.filter { it.isNotEmpty() }
        val adaylar = (parcalar + listOf(kelimeler(mesaj))).distinct().filter { it.isNotEmpty() }
        return konular.mapNotNull { k ->
            val p = k.kelimeler.maxOfOrNull { t -> adaylar.maxOfOrNull { m -> puan(t, m) } ?: 0.0 } ?: 0.0
            if (p >= ESIK) k to p else null
        }.sortedByDescending { it.second }
    }

    private fun agir(w: String) = agirlik[w] ?: enAgir

    private fun puan(tetik: List<String>, mesaj: List<String>): Double {
        val kullanilan = BooleanArray(mesaj.size)
        var bulunan = 0.0
        var toplam = 0.0
        for (t in tetik) {
            val a = agir(t)
            toplam += a
            var enIyi = 0.0
            var yer = -1
            for (i in mesaj.indices) if (!kullanilan[i]) {
                val b = benzer(t, mesaj[i])
                if (b > enIyi) { enIyi = b; yer = i }
            }
            if (yer >= 0) { kullanilan[yer] = true; bulunan += a * enIyi }
        }
        var mesajToplam = 0.0
        var mesajBulunan = 0.0
        mesaj.forEachIndexed { i, w ->
            val a = if (w in DOLGU) 0.4 else agir(w)
            mesajToplam += a
            if (kullanilan[i]) mesajBulunan += a
        }
        // "güzelsin" ile "güzel değilsin" aynı şey değil.
        val ters = if (mesaj.any { it.startsWith("degil") } != tetik.any { it.startsWith("degil") }) 0.5 else 1.0
        return ters * (bulunan / toplam) * (0.55 + 0.45 * mesajBulunan / mesajToplam)
    }

    private fun sirala(liste: List<Cevap>): List<Cevap> {
        // "Hepsi" sekmesinde her tondan sırayla bir tane göster.
        val gruplar = Ton.entries.map { t -> ArrayDeque(liste.filter { it.ton == t }) }.filter { it.isNotEmpty() }
        val cikis = ArrayList<Cevap>()
        while (gruplar.any { it.isNotEmpty() }) gruplar.forEach { g -> g.removeFirstOrNull()?.let(cikis::add) }
        return cikis
    }

    companion object {
        const val ESIK = 0.63
        val TR: Locale = Locale.forLanguageTag("tr")

        private val DOLGU = setOf("ya", "yaa", "be", "ki", "de", "da", "ama", "cok", "hadi", "abi", "kanka", "canim", "askim",
            "lan", "iste", "yani", "sey", "valla", "vallahi", "artik", "bak", "simdi", "acaba", "peki", "e", "o", "bu", "ben", "sen", "mi", "mu")

        private val KISALTMA = mapOf(
            "nbr" to "ne haber", "naber" to "ne haber", "slm" to "selam", "mrb" to "merhaba", "meraba" to "merhaba",
            "tmm" to "tamam", "tm" to "tamam", "bi" to "bir", "napiyorsun" to "ne yapiyorsun", "napiyon" to "ne yapiyorsun",
            "napion" to "ne yapiyorsun", "naptin" to "ne yaptin", "napcaz" to "ne yapacagiz", "naapiyorsun" to "ne yapiyorsun",
            "nerdesin" to "neredesin", "nerde" to "nerede", "niye" to "neden", "niçin" to "neden", "nicin" to "neden",
            "ozur" to "ozur", "sagol" to "sag ol", "saol" to "sag ol", "tsk" to "tesekkurler", "tskler" to "tesekkurler",
            "eyw" to "eyvallah", "gnydn" to "gunaydin", "iyigeceler" to "iyi geceler", "knk" to "kanka", "cnm" to "canim",
            "seviyom" to "seviyorum", "umrumda" to "umurumda", "bisey" to "bir sey", "birsey" to "bir sey", "hersey" to "her sey",
            "herseye" to "her seye", "herseyi" to "her seyi", "hicbirsey" to "hicbir sey", "nasil" to "nasil", "nasi" to "nasil",
            "aptalmisin" to "aptal misin", "salakmisin" to "salak misin", "gorusuruz" to "gorusuruz", "hoscakal" to "hosca kal",
            "baybay" to "bay bay", "bb" to "bay bay", "haklisin" to "haklisin", "ii" to "iyi", "iyimisin" to "iyi misin",
            "nasilsin" to "nasilsin", "nasin" to "nasilsin", "msj" to "mesaj", "tel" to "telefon", "cvp" to "cevap",
        )

        fun sade(s: String): String = buildString {
            for (c in s.lowercase(TR)) append(when (c) {
                'ı', 'î' -> 'i'; 'ş' -> 's'; 'ğ' -> 'g'; 'ç' -> 'c'; 'ö' -> 'o'; 'ü', 'û' -> 'u'; 'â' -> 'a'
                '\'', '’', '\u0307' -> null
                else -> if (c.isLetterOrDigit()) c else ' '
            } ?: continue)
        }

        fun kelimeler(s: String): List<String> = sade(s).split(' ').filter { it.isNotEmpty() }.flatMap { ham ->
            var w = ham.replace(Regex("(.)\\1{2,}"), "$1")
            w = w.replace(Regex("([iu])yo(sun|m|n|lar|z)$")) { m ->
                m.groupValues[1] + "yor" + when (m.groupValues[2]) { "m" -> "um"; "n" -> "sun"; "z" -> "uz"; else -> m.groupValues[2] }
            }.replace(Regex("([iu])yo$"), "$1yor")
            // sorucam, gidicem, yapcaz -> soracağım, gideceğim, yapacağız
            w = w.replace(Regex("(?<=[a-z]{2})[iu]?c([ae])(m|n|z)$")) { m ->
                val u = m.groupValues[1]; val i = if (u == "a") "ag" else "eg"
                u + "c" + when (m.groupValues[2]) { "m" -> i + "im"; "z" -> i + "iz"; else -> u + "ksin" }
            }
            (KISALTMA[w] ?: w).split(' ')
        }

        private val OLUMSUZ = Regex("(m[iu]yor|maz|mez|mam$|mem$|mayac|meyec|mad[iu]|med[iu]|mayin?$|meyin?$|amiyor|emiyor)")
        private val BIRINCI = Regex("(yor|cag|ceg|d|t|r|m[iu]s)[iu]m$")
        private val IKINCI = Regex("((yor|cak|cek|r|m[iu]s|z)s[iu]n|[dt][iu]n)$")

        private fun kisi(w: String) = if (BIRINCI.containsMatchIn(w)) 1 else if (IKINCI.containsMatchIn(w)) 2 else 0

        fun benzer(a: String, b: String): Double {
            if (a == b) return 1.0
            if (a.length < 4 || b.length < 4) return 0.0
            if (OLUMSUZ.containsMatchIn(a) != OLUMSUZ.containsMatchIn(b)) return 0.0
            var ortak = 0
            while (ortak < min(a.length, b.length) && a[ortak] == b[ortak]) ortak++
            val uzun = maxOf(a.length, b.length)
            var p = when {
                min(a.length, b.length) >= 5 && abs(a.length - b.length) <= 1 && mesafe(a, b) <= 1 -> 0.85
                ortak >= 4 && ortak >= uzun * 0.5 -> 0.8
                ortak >= 5 -> 0.7
                else -> 0.0
            }
            val ka = kisi(a); val kb = kisi(b)
            if (ka != 0 && kb != 0 && ka != kb) p *= 0.4
            return p
        }

        private fun mesafe(a: String, b: String): Int {
            var onceki = IntArray(b.length + 1) { it }
            for (i in 1..a.length) {
                val s = IntArray(b.length + 1); s[0] = i
                for (j in 1..b.length) s[j] = minOf(s[j - 1] + 1, onceki[j] + 1, onceki[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
                onceki = s
            }
            return onceki[b.length]
        }

        private val ACIL = Regex("intihar|kendimi öldür|canıma kıy|ölmek istiyorum|olmek istiyorum|yaşamak istemiyorum|yasamak istemiyorum|kendime zarar|dayanacak gücüm kalmadı")
        private val VEFAT = Regex("vefat|cenaze|rahmetli|başımız sağ|(annem|babam|dedem|ninem|anneannem|babaannem|kardeşim|abim|ablam|amcam|dayım|teyzem|halam|eşim|arkadaşım)[a-zçğıöşü]*( [a-zçğıöşü]+){0,2} (öldü|ölmüş|kaybettik|kaybettim)|(?<![a-zçğıöşü])öldü(?![a-zçğıöşü])|toprağa verdik")
        private val HASTA = Regex("hastayım|hastayim|hastalandı|hastanede|hastaneye|ameliyat|kaza yaptı|kaza geçir|kanser|ateşim (var|çıktı)|doktora gid|acildeyim|yoğun bakım|serum|kolum kırıl|bacağım kırıl")
        private val SAKA_OLUM = Regex("gülmekten|gulmekten|sıcaktan|açlıktan|(tel|telefon|şarj|pil)[a-zçğıöşü]* öldü")

        fun ciddi(k: String): String? = when {
            ACIL.containsMatchIn(k) -> "acil"
            SAKA_OLUM.containsMatchIn(k) -> null
            VEFAT.containsMatchIn(k) -> "vefat"
            HASTA.containsMatchIn(k) -> "hastalik"
            else -> null
        }

        private fun r(s: String) = Regex("(^| )($s)")
        private val HAKARET = r("aptal|salak|gerizekali|mal( |$)|malsin|dangalak|ahmak|serefsiz|pislik|ezik|zavalli|rezil|igrenc|hayvan|okuz|esek|andaval|embesil|cahil|yuzsuz|ikiyuzlu|sahtekar|kotusun|karaktersiz|kalitesiz|zekasiz|kezban|kiro")
        private val ILTIFAT = r("guzelsin|harikasin|mukemmelsin|muhtesemsin|tatlisin|zekisin|yakisikli|iyi ki varsin|bayildim|cok iyisin|supersin|efsanesin|kralsin|adamsin|hossun|yakismis|cok guzel|mukemmel|harika")
        private val UZGUN = r("uzgun|uzuldum|agliyorum|agladim|kotuyum|kotu hissed|moralim|mutsuz|canim (cok )?sikkin|canim (cok )?acidi|kalbim|kirildim|yalniz hissed|bunaldim|dayanamiyorum|perisan|depres|kovuldum|isten cikar")
        private val KIZGIN = r("sinir|kizgin|kizdim|biktim|yeter|cildir|delirecegim|nefret|bezdim|kustum|kiriyorsun|uzuyorsun")
        private val ONAY = Regex("^(tamam|tamamdir|olur|evet|ok|okey|peki|aynen|kabul|anlastik|super|iyi|hee|he|hihi|tabi|tabii|elbette|guzel)( (tamam|olur|o zaman|canim|kanka|abi))*$")
        private val HAYIR = r("hayir|olmaz|istemiyorum|istemem|yok$|yo+$|gerek yok|gelemem|gelmiyorum|gelmem|yapamam|vazgectim|asla")
        private val EMIR = r("(gel|git|yap|al|ver|yaz|ara|gonder|at|soyle|getir|bak|oku|dinle|bekle|hallet|anlat|goster|cevapla)(sana|sene|in)?$|lutfen")

        fun tur(kucuk: String): String {
            if (Regex("[a-zçğıöşü0-9]").find(kucuk) == null) {
                return if (Regex("😂|🤣|😆|😄|😅|😹").containsMatchIn(kucuk)) "gulme" else if (Regex("😢|😭|😞|😔|💔|🥺").containsMatchIn(kucuk)) "uzgun"
                else if (Regex("😡|🤬|😠|😤").containsMatchIn(kucuk)) "kizgin" else if (Regex("❤|😍|😘|🥰|😻|💕|🔥").containsMatchIn(kucuk)) "iltifat" else "genel"
            }
            val m = kelimeler(kucuk).joinToString(" ")
            val soru = '?' in kucuk || Regex("(^| )m[iu]($| |y|s)").containsMatchIn(m)
            fun var_(s: String) = r("$s").containsMatchIn(m)
            return when {
                Regex("^(ha|ah|hah|sj|ks|ksk|asd|random|jsj|he){2,}|(haha|hahah|ahah|sjsj|asda|ksks|jsjs)").containsMatchIn(m) -> "gulme"
                UZGUN.containsMatchIn(m) -> "uzgun"
                HAKARET.containsMatchIn(m) -> "hakaret"
                !soru && ILTIFAT.containsMatchIn(m) -> "iltifat"
                KIZGIN.containsMatchIn(m) -> "kizgin"
                var_("neden|ne diye|sebebi ne") -> "neden"
                var_("ne zaman|saat kac|kacta|hangi gun") -> "nezaman"
                var_("nerede|nereye|nereden|neresi|hangi semt") -> "nerede"
                var_("kac( |$)|kaca|ne kadar") -> "nekadar"
                var_("kim( |$)|kimin|kimle|kime|kimi") -> "kim"
                var_("nasil") -> "nasil"
                Regex("(^| )m[iu]($| |y[iu]|s[iu]n)").containsMatchIn(m) -> "evethayir"
                var_("ne( |$)|neyi|neye|neler|neyin|hangi") && (soru || m.split(' ').size <= 5) -> "ne"
                soru -> "evethayir"
                ONAY.containsMatchIn(m) -> "onay"
                HAYIR.containsMatchIn(m) -> "hayir"
                EMIR.containsMatchIn(m) -> "emir"
                else -> "genel"
            }
        }

        fun oku(metin: String): List<Konu> {
            val cikis = ArrayList<Konu>()
            var baslik: String? = null
            var genel = false
            var cevaplar = ArrayList<Cevap>()
            fun kapat() { baslik?.let { b -> cikis += Konu(b, b.split('|').map { it.trim() }, cevaplar, genel) }; cevaplar = ArrayList() }
            for (ham in metin.lineSequence()) {
                val s = ham.trim()
                if (s.isEmpty() || s[0] == '#') continue
                if (s[0] == '@' || s[0] == '=') { kapat(); baslik = s.drop(1).trim(); genel = s[0] == '='; continue }
                val ton = Ton.entries.firstOrNull { it.kod == s[0] } ?: error("Bilinmeyen satır: $s")
                s.drop(1).split('|').forEach { cevaplar += Cevap(it.trim(), ton) }
            }
            kapat()
            return cikis
        }
    }
}
