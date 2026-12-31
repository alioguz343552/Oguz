package com.oguz.lafasistani

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.SharedPreferences
import android.graphics.PixelFormat
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs

/** WhatsApp açıkken balonu gösterir, son gelen mesajı okur, seçilen cevabı mesaj kutusuna yazar. Göndermez. */
class AsistanServisi : AccessibilityService() {
    private lateinit var wm: WindowManager
    private lateinit var kayit: Kayit
    private var motor: Motor? = null
    private val el = Handler(Looper.getMainLooper())

    private var balon: View? = null
    private var panel: View? = null
    private var mesajYazi: TextView? = null
    private var onceki: TextView? = null
    private var sonraki: TextView? = null
    private var liste: CevapListesi? = null

    private var gelenler = emptyList<String>()
    private var sira = 0
    private var gorulen: String? = null
    private var kalanDeneme = 0

    private val degisti = SharedPreferences.OnSharedPreferenceChangeListener { _, k -> if (k == "sozler") motor = null }
    private val yokla = object : Runnable {
        override fun run() {
            denetle()
            // WhatsApp penceresi geç hazır olursa birkaç kez daha dene.
            if (balon != null || kalanDeneme-- > 0) el.postDelayed(this, 700)
        }
    }

    override fun onServiceConnected() {
        wm = getSystemService(WindowManager::class.java)
        kayit = Kayit(this).also { it.dinle(degisti) }
        planla(0)
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) = planla(120)
    override fun onInterrupt() = kapat()

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        el.removeCallbacksAndMessages(null)
        if (::kayit.isInitialized) { kayit.birak(degisti); kapat() }
        return super.onUnbind(intent)
    }

    private fun planla(gecikme: Long) {
        kalanDeneme = 8
        el.removeCallbacks(yokla)
        el.postDelayed(yokla, gecikme)
    }

    private fun whatsappKoku(): AccessibilityNodeInfo? =
        windows.asSequence().mapNotNull { it.root }.firstOrNull { it.packageName?.toString() in Ekran.PAKETLER }

    private fun denetle() {
        val kok = whatsappKoku() ?: return kapat()
        if (balon == null) balonAc()
        val sohbet = Ekran.oku(kok)
        if (sohbet == null) {
            gorulen = null
            if (panel != null && gelenler.isNotEmpty()) panelKapat()
            return
        }
        val son = sohbet.gelenler.lastOrNull()
        val yeni = son != null && son != gorulen
        gorulen = son
        if (sohbet.gelenler != gelenler || yeni) {
            val secili = gelenler.getOrNull(sira)
            gelenler = sohbet.gelenler
            sira = if (yeni || secili !in gelenler) gelenler.lastIndex else gelenler.lastIndexOf(secili)
            if (panel != null) doldur()
        }
        if (yeni && panel == null && sohbet.sonuncuGelen && kayit.otomatikAc) panelAc()
    }

    private fun kapat() {
        panelKapat()
        balon?.let { wm.removeView(it) }
        balon = null
        gorulen = null
        gelenler = emptyList()
    }

    private fun ekran() = resources.displayMetrics

    private fun ayar(g: Int, y: Int) = LayoutParams(g, y, LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT)

    @SuppressLint("ClickableViewAccessibility")
    private fun balonAc() {
        val boy = dp(54)
        val v = ImageView(this).apply {
            setImageResource(R.drawable.ic_on)
            background = sekil(Renk.ZEMIN, 27, Renk.VURGU)
            contentDescription = "Laf Asistanı: cevap öner"
            elevation = dp(6).toFloat()
            setOnClickListener { if (panel == null) panelAc() else panelKapat() }
        }
        val a = ayar(boy, boy).apply {
            gravity = Gravity.TOP or Gravity.START
            x = kayit.balonX.takeIf { it >= 0 }?.coerceAtMost(ekran().widthPixels - boy) ?: (ekran().widthPixels - boy - dp(8))
            y = kayit.balonY.takeIf { it >= 0 }?.coerceAtMost(ekran().heightPixels - boy) ?: (ekran().heightPixels * 55 / 100)
        }
        var basX = 0f; var basY = 0f; var ilkX = 0; var ilkY = 0; var suruklendi = false
        val esik = ViewConfiguration.get(this).scaledTouchSlop
        v.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { basX = e.rawX; basY = e.rawY; ilkX = a.x; ilkY = a.y; suruklendi = false }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - basX; val dy = e.rawY - basY
                    if (abs(dx) > esik || abs(dy) > esik) suruklendi = true
                    if (suruklendi) {
                        a.x = (ilkX + dx.toInt()).coerceIn(0, ekran().widthPixels - boy)
                        a.y = (ilkY + dy.toInt()).coerceIn(0, ekran().heightPixels - boy)
                        wm.updateViewLayout(v, a)
                    }
                }
                MotionEvent.ACTION_UP -> if (suruklendi) { kayit.balonX = a.x; kayit.balonY = a.y } else v.performClick()
            }
            true
        }
        wm.addView(v, a)
        balon = v
    }

    private fun panelAc() {
        if (panel != null) return
        val kart = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = sekil(Renk.ZEMIN, 20, Renk.CIZGI)
            setPadding(dp(14), dp(8), dp(14), dp(12))
        }
        fun ok(s: String, ad: String, f: () -> Unit) = yazi(s, 22f, Renk.YAZI, true).apply {
            gravity = Gravity.CENTER
            contentDescription = ad
            background = basilir(Renk.ZEMIN, 22)
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            setOnClickListener { f() }
        }
        kart.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(yazi("Gelen mesaj", 14f, Renk.SOLUK, true), LinearLayout.LayoutParams(0, -2, 1f))
            addView(ok("‹", "Önceki gelen mesaj") { sira--; doldur() }.also { onceki = it })
            addView(ok("›", "Sonraki gelen mesaj") { sira++; doldur() }.also { sonraki = it })
            addView(ok("×", "Kapat") { panelKapat() })
        })
        mesajYazi = yazi("", 17f, Renk.YAZI, true).apply { maxLines = 3; ellipsize = android.text.TextUtils.TruncateAt.END }
        kart.addView(mesajYazi, kutu())
        val l = CevapListesi(this, ::yaz)
        liste = l
        kart.addView(l.sekmeler, kutu(ust = dp(10)))
        kart.addView(object : ScrollView(this) {
            override fun onMeasure(g: Int, y: Int) =
                super.onMeasure(g, MeasureSpec.makeMeasureSpec(ekran().heightPixels * 32 / 100, MeasureSpec.AT_MOST))
        }.apply { addView(l.liste) }, kutu(ust = dp(4)))

        // Üstte durur; mesaj kutusu ve klavye açıkta kalır.
        wm.addView(kart, ayar(ekran().widthPixels - dp(16), LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(84)
        })
        panel = kart
        doldur()
    }

    private fun panelKapat() {
        panel?.let { wm.removeView(it) }
        panel = null; mesajYazi = null; liste = null; onceki = null; sonraki = null
    }

    private fun doldur() {
        val m = gelenler.getOrNull(sira)
        mesajYazi?.text = m ?: "Bu ekranda gelen yazılı mesaj göremedim. Bir sohbet aç, cevaplar burada çıksın."
        onceki?.visibility = if (sira > 0 && m != null) View.VISIBLE else View.INVISIBLE
        sonraki?.visibility = if (sira < gelenler.lastIndex) View.VISIBLE else View.INVISIBLE
        val mt = motor ?: kayit.motor().also { motor = it }
        liste?.goster(m?.let(mt::oner).orEmpty())
    }

    private fun yaz(cevap: String) {
        val kutu = whatsappKoku()?.let(Ekran::oku)?.giris
        val oldu = kutu != null && kutu.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,
            Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, cevap) })
        if (!oldu) {
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("cevap", cevap))
            Toast.makeText(this, "Kopyalandı. Mesaj kutusuna basılı tutup yapıştır.", Toast.LENGTH_LONG).show()
        }
        panelKapat()
    }
}
