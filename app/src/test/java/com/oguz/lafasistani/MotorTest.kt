package com.oguz.lafasistani

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class MotorTest {
    private val banka = File("src/main/assets/cevaplar.txt").readText()
    private val motor = Motor(banka)

    @Test fun bankaDuzgun() {
        val hepsi = Motor.oku(banka)
        hepsi.forEach { k -> assertTrue(k.ad, k.cevaplar.isNotEmpty()); k.cevaplar.forEach { assertTrue(k.ad, it.metin.length > 2) } }
        // Motorun döndürebildiği her türün cevabı olmalı
        val turler = hepsi.filter { it.genel }.map { it.ad }.toSet()
        assertTrue(turler.containsAll(listOf("hakaret","iltifat","gulme","onay","hayir","uzgun","kizgin","neden","nezaman","nerede","kim","nasil","nekadar","ne","evethayir","emir","genel","vefat","hastalik","acil")))
    }

    @Test fun herTetikKendiKonusunuBulur() {
        val hatali = motor.konular.flatMap { k -> k.tetikler.filter { t -> motor.eslesmeler(t).take(3).none { it.first === k } } }
        assertTrue("Bulunamayan: $hatali", hatali.isEmpty())
    }

    /** WhatsApp'ta yazıldığı gibi: kısaltmalı, Türkçe karaktersiz, eksik ekli mesajlar -> beklenen konu */
    @Test fun gercekciMesajlar() {
        val beklenen = listOf(
            "nbr kanka" to "ne haber", "slm" to "selam", "napıyosun" to "ne yapıyorsun", "Napiyon yaa" to "ne yapıyorsun",
            "beni cok yoruyosun artık" to "beni yoruyorsun", "neden cevap vermiyosun?" to "neden cevap vermiyorsun",
            "sana hesap sorucam" to "sana hesap soracağım", "Seni çok özledimmm" to "özledim", "gerçekten çok güzelsin" to "çok güzelsin",
            "Sen kendini ne sanıyosun ya" to "sen kimsin", "yalan söylüyosun bana" to "yalan söylüyorsun",
            "her şeye de bi cevabın var" to "nasıl bu kadar hazır cevap", "gorusuruz canım" to "yarın görüşürüz",
            "Kahve içer misin?" to "ne içersin", "seninle artık konuşmuyorum" to "bir daha seninle", "Bana karışma ya" to "istediğim gibi",
            "umrumda değilsin" to "umurumda", "sevgilin var mı?" to "sevgilin var mı", "senden çok iyi arkadaş olur bence" to "senden çok iyi arkadaş",
            "doğum günümü unutmuşsun!" to "doğum günümü unuttun", "yine geç kaldın" to "geç kaldın", "bu yaptığın çok ayıp" to "söylediklerin",
            "ya sen çok komiksin" to "çok komiksin", "seni seviyorum" to "seni seviyorum", "beni seviyor musun" to "beni seviyor musun",
            "Aptal mısın sen" to "aptalca", "iyi gecelerr" to "iyi geceler", "Tesekkur ederim cok sagol" to "teşekkür", "Özür dilerim" to "özür",
            "senden korkmuyorum" to "senden korkmuyorum", "pişman olursun bak" to "bana yalvaracaksın", "bugün hava çok güzel. Buluşalım mı?" to "buluşalım",
            "Çok değiştin sen" to "değişmişsin", "Müsait misin 5 dk" to "müsait misin", "görüldü atma bana" to "görüldü",
            "beni artık sevmiyosun" to "beni hiç sevmedin", "Seni sevmiyorum artık" to "seni sevmiyorum", "niye hep geç yazıyosun" to "neden geç",
            "çok kabasın ya" to "çok kabasın", "yarın gelicek misin" to "yarın gelecek", "kalbimi kırdın" to "beni üzdün",
            "seni arkadaşım olarak seviyorum" to "seni arkadaşım", "bana ne aldın" to "bana ne aldın", "bana ne" to "umurumda",
            "ne iş yapıyosun" to "ne iş", "seni seviyorum ama kızgınım" to "seni seviyorum", "beni seviyo musun" to "beni seviyor musun",
        )
        val hatali = beklenen.filter { (m, k) -> motor.eslesmeler(m).firstOrNull()?.first?.ad?.startsWith(k) != true }
            .map { (m, k) -> "$m [bekl. $k] -> ${motor.eslesmeler(m).take(2).map { it.first.ad.take(25) to "%.2f".format(it.second) }}" }
        assertTrue(hatali.joinToString("\n", "\n"), hatali.isEmpty())
    }

    @Test fun genelTurler() {
        val beklenen = mapOf("arabayı neden sattın" to "neden", "toplantı saat kaçta" to "nezaman", "anahtarlar nerede" to "nerede",
            "hahahaha" to "gulme", "😂😂" to "gulme", "tamam" to "onay", "ekmek al" to "emir", "moralim çok bozuk" to "uzgun",
            "kitabı bitirdin mi" to "evethayir", "o adam kim" to "kim", "bugün markete gittim" to "genel", "tam bir öküzsün" to "hakaret", "💔" to "uzgun")
        beklenen.forEach { (m, t) -> assertEquals(m, t, Motor.tur(m.lowercase(Motor.TR))) }
        beklenen.keys.forEach { assertTrue(it, motor.oner(it).size >= 3) }
    }

    /** Eşleşmesi olmayan sıradan mesajlara alakasız konu yapışmamalı */
    @Test fun alakasizEslesmeYok() {
        val hatali = listOf("arabayı neden sattın", "bugün markete gittim", "toplantı saat kaçta", "ekmek al", "anahtarlar nerede",
            "faturayı ödedim", "maç kaç kaç bitti", "annem seni sordu", "yarın sınav var", "dosyayı mailden attım", "babam eve geldi")
            .mapNotNull { m -> motor.eslesmeler(m).firstOrNull()?.let { "$m -> ${it.first.ad.take(30)} ${it.second}" } }
        assertTrue(hatali.joinToString("\n", "\n"), hatali.isEmpty())
    }

    @Test fun ciddiMesajdaEspriYok() {
        for (m in listOf("Babam vefat etti", "dedem dün öldü", "annem hastanede", "ölmek istiyorum", "Hastayım biraz", "Cenazedeyim", "babamı dün kaybettik")) {
            val c = motor.oner(m)
            assertTrue(m, c.isNotEmpty() && c.all { it.ton == Ton.KALITELI })
        }
        for (m in listOf("gülmekten öldüm", "ne oldu", "telefonum öldü")) assertNull(m, Motor.ciddi(m))
    }

    @Test fun tersAnlamKarismaz() {
        assertNotEquals(true, motor.eslesmeler("seni sevmiyorum").firstOrNull()?.first?.ad?.startsWith("seni seviyorum"))
        assertNotEquals(true, motor.eslesmeler("özlemedim seni").firstOrNull()?.first?.ad?.startsWith("özledim"))
        assertNotEquals(true, motor.eslesmeler("güzel değilsin").firstOrNull()?.first?.ad?.startsWith("çok güzelsin"))
    }

    @Test fun benimSozumOnce() {
        val m = Motor(banka, listOf("halı sahaya geliyor musun" to "Kaleye geçmem."))
        assertEquals("Kaleye geçmem.", m.oner("halı sahaya geliyon mu").first().metin)
    }
}
