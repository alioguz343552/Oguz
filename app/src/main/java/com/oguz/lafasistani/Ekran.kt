package com.oguz.lafasistani

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/** Açık WhatsApp sohbetinden okunanlar. */
class Sohbet(val gelenler: List<String>, val sonuncuGelen: Boolean, val giris: AccessibilityNodeInfo)

object Ekran {
    val PAKETLER = setOf("com.whatsapp", "com.whatsapp.w4b")
    private val SAAT = Regex("^\\s*\\d{1,2}[:.]\\d{2}(\\s?[AaPp][Mm])?\\s*$")
    private val DURUM = Regex("^(Okundu|Teslim edildi|Gönderildi|Beklemede|Bekleniyor|Read|Delivered|Sent|Pending)$", RegexOption.IGNORE_CASE)

    /** Bir sohbet açık değilse null döner. */
    fun oku(kok: AccessibilityNodeInfo): Sohbet? {
        val pk = kok.packageName?.toString() ?: return null
        val giris = kok.findAccessibilityNodeInfosByViewId("$pk:id/entry").firstOrNull()
        val ekran = Rect().also(kok::getBoundsInScreen)
        val metinler = kok.findAccessibilityNodeInfosByViewId("$pk:id/message_text").filter { !it.text.isNullOrBlank() }
        val satirlar: List<Pair<AccessibilityNodeInfo, AccessibilityNodeInfo>> = if (metinler.isNotEmpty()) {
            metinler.map { it to satir(it) }
        } else {
            // WhatsApp kimlikleri değişirse: listedeki her satırın en uzun yazısı mesaj sayılır.
            val liste = enBuyukListe(kok) ?: return null
            (0 until liste.childCount).mapNotNull { liste.getChild(it) }.mapNotNull { s ->
                yazilar(s).maxByOrNull { it.text.length }?.let { it to s }
            }
        }
        val kutu = giris ?: bul(kok) { it.isEditable } ?: return null
        val yonlu = satirlar.mapNotNull { (m, s) -> gelenMi(m, s, pk, ekran)?.let { g -> temiz(m.text.toString()) to g } }
        return Sohbet(yonlu.filter { it.second }.map { it.first }, yonlu.lastOrNull()?.second == true, kutu)
    }

    private fun temiz(s: String) = s.replace(Regex("(…|\\.\\.\\.)\\s*(Devamını oku|Read more)\\s*$"), "").trim()

    private fun listeMi(n: AccessibilityNodeInfo) = n.className?.toString().orEmpty().let { it.endsWith("ListView") || it.endsWith("RecyclerView") }

    private fun satir(n: AccessibilityNodeInfo): AccessibilityNodeInfo {
        var s = n
        repeat(15) {
            val ust = s.parent ?: return s
            if (listeMi(ust)) return s
            s = ust
        }
        return s
    }

    /** true: karşıdan geldi, false: bizim mesajımız, null: tarih/sistem yazısı. */
    private fun gelenMi(m: AccessibilityNodeInfo, satir: AccessibilityNodeInfo, pk: String, ekran: Rect): Boolean? {
        // Gönderdiğimiz mesajlarda tik işareti olur.
        if (satir.findAccessibilityNodeInfosByViewId("$pk:id/status").isNotEmpty()) return false
        if (bul(satir) { DURUM.matches(it.contentDescription ?: "") } != null) return false
        // Yoksa balonun hangi kenara yaslandığına bakılır.
        val b = Rect().also(m::getBoundsInScreen)
        satir.findAccessibilityNodeInfosByViewId("$pk:id/date").firstOrNull()?.let { b.union(Rect().also(it::getBoundsInScreen)) }
        val sol = b.left - ekran.left
        val sag = ekran.right - b.right
        return if (kotlin.math.abs(sol - sag) < ekran.width() * 0.03) null else sol < sag
    }

    private fun yazilar(n: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val c = ArrayList<AccessibilityNodeInfo>()
        gez(n) { if (!it.text.isNullOrBlank() && !SAAT.matches(it.text)) c += it; false }
        return c
    }

    private fun enBuyukListe(kok: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var en: AccessibilityNodeInfo? = null
        var alan = 0
        gez(kok) {
            if (listeMi(it)) { val r = Rect().also(it::getBoundsInScreen); if (r.width() * r.height() > alan) { alan = r.width() * r.height(); en = it } }
            false
        }
        return en
    }

    private fun bul(n: AccessibilityNodeInfo, kosul: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        var s: AccessibilityNodeInfo? = null
        gez(n) { if (kosul(it)) { s = it; true } else false }
        return s
    }

    private fun gez(n: AccessibilityNodeInfo, f: (AccessibilityNodeInfo) -> Boolean): Boolean {
        if (f(n)) return true
        for (i in 0 until n.childCount) n.getChild(i)?.let { if (gez(it, f)) return true }
        return false
    }
}
