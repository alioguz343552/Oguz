package com.oguz.lafasistani

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView

object Renk {
    val ZEMIN = Color.parseColor("#17202B")
    val KART = Color.parseColor("#233040")
    val CIZGI = Color.parseColor("#3A4A5D")
    val YAZI = Color.parseColor("#F3F5F7")
    val SOLUK = Color.parseColor("#A9B6C4")
    val VURGU = Color.parseColor("#FFC24B")

    fun ton(t: Ton) = Color.parseColor(when (t) {
        Ton.BENIM -> "#FFFFFF"
        Ton.HAZIR -> "#FFC24B"
        Ton.FLORT -> "#FF8FA3"
        Ton.ESPRI -> "#7FE0B0"
        Ton.KALITELI -> "#8CC8FF"
        Ton.KURTARICI -> "#CDB4FF"
    })
}

fun Context.dp(v: Int) = (v * resources.displayMetrics.density + .5f).toInt()

fun Context.yazi(s: CharSequence, boyut: Float = 16f, renk: Int = Renk.YAZI, kalin: Boolean = false) = TextView(this).apply {
    text = s
    textSize = boyut
    setTextColor(renk)
    if (kalin) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
}

fun Context.sekil(renk: Int, yaricap: Int, cizgi: Int? = null) = GradientDrawable().apply {
    setColor(renk)
    cornerRadius = dp(yaricap).toFloat()
    cizgi?.let { setStroke(dp(1), it) }
}

fun Context.basilir(renk: Int, yaricap: Int, cizgi: Int? = null) =
    RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), sekil(renk, yaricap, cizgi), null)

fun Context.dugme(s: String, dolu: Boolean = true, tikla: () -> Unit) =
    yazi(s, 16f, if (dolu) Renk.ZEMIN else Renk.YAZI, true).apply {
        gravity = Gravity.CENTER
        minHeight = dp(48)
        setPadding(dp(16), dp(10), dp(16), dp(10))
        background = if (dolu) basilir(Renk.VURGU, 12) else basilir(Color.TRANSPARENT, 12, Renk.CIZGI)
        setOnClickListener { tikla() }
    }

fun kutu(g: Int = MATCH_PARENT, y: Int = WRAP_CONTENT, ust: Int = 0) = LinearLayout.LayoutParams(g, y).apply { topMargin = ust }

/** Ton sekmeleri + cevap satırları. Hem WhatsApp üstündeki panelde hem ana ekranda kullanılır. */
class CevapListesi(private val c: Context, private val sec: (String) -> Unit) {
    val sekmeler = HorizontalScrollView(c).apply { isHorizontalScrollBarEnabled = false }
    val liste = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
    private var cevaplar = emptyList<Cevap>()
    private var secili: Ton? = null

    fun goster(yeni: List<Cevap>) {
        cevaplar = yeni
        ciz()
    }

    private fun ciz() {
        val etkin = secili?.takeIf { s -> cevaplar.any { it.ton == s } }
        val sira = LinearLayout(c)
        val tonlar = Ton.entries.filter { t -> cevaplar.any { it.ton == t } }
        if (tonlar.size > 1) (listOf<Ton?>(null) + tonlar).forEach { t ->
            val acik = t == etkin
            val renk = t?.let(Renk::ton) ?: Renk.YAZI
            sira.addView(c.yazi(t?.ad ?: "Hepsi", 14f, if (acik) Renk.ZEMIN else renk, true).apply {
                gravity = Gravity.CENTER
                minHeight = c.dp(40)
                setPadding(c.dp(14), 0, c.dp(14), 0)
                background = if (acik) c.basilir(renk, 20) else c.basilir(Color.TRANSPARENT, 20, Renk.CIZGI)
                isSelected = acik
                setOnClickListener { secili = t; ciz() }
            }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginEnd = c.dp(8) })
        }
        sekmeler.removeAllViews()
        sekmeler.addView(sira)
        sekmeler.visibility = if (tonlar.size > 1) View.VISIBLE else View.GONE

        liste.removeAllViews()
        cevaplar.filter { etkin == null || it.ton == etkin }.forEach { cevap ->
            liste.addView(LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                background = c.basilir(Renk.KART, 14)
                setPadding(c.dp(14), c.dp(10), c.dp(14), c.dp(11))
                if (etkin == null) addView(c.yazi(cevap.ton.ad, 12f, Renk.ton(cevap.ton), true))
                addView(c.yazi(cevap.metin, 16f))
                setOnClickListener { sec(cevap.metin) }
            }, kutu(ust = c.dp(8)))
        }
    }
}
