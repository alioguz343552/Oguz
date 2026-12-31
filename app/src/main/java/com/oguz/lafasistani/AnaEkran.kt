package com.oguz.lafasistani

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.Toast

class AnaEkran : Activity() {
    private lateinit var kayit: Kayit
    private lateinit var motor: Motor
    private lateinit var durum: LinearLayout
    private lateinit var benim: LinearLayout

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        kayit = Kayit(this)
        motor = kayit.motor()
        val sayfa = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(20), dp(18), dp(40))
            isFocusableInTouchMode = true
        }
        sayfa.addView(yazi("Laf Asistanı", 30f, Renk.YAZI, true))
        sayfa.addView(yazi("WhatsApp'ta gelen mesajı okur, ona göre cevap önerir.", 16f, Renk.SOLUK), kutu(ust = dp(2)))
        durum = dikey()
        sayfa.addView(durum, kutu(ust = dp(18)))

        baslik(sayfa, "Dene")
        val denenen = giris("Karşıdan gelen mesajı yaz")
        val l = CevapListesi(this) { kopyala(it) }
        denenen.degisince { s -> l.goster(if (s.isBlank()) emptyList() else motor.oner(s)) }
        sayfa.addView(denenen, kutu(ust = dp(10)))
        sayfa.addView(l.sekmeler, kutu(ust = dp(10)))
        sayfa.addView(l.liste, kutu())

        baslik(sayfa, "Kendi sözlerin")
        val t = giris("O şunu yazarsa")
        val c = giris("Ben bunu diyeyim")
        sayfa.addView(t, kutu(ust = dp(10)))
        sayfa.addView(c, kutu(ust = dp(8)))
        sayfa.addView(dugme("Sözü ekle", false) {
            val a = t.text.toString().replace('|', ' ').trim(); val d = c.text.toString().trim()
            if (Motor.kelimeler(a).isEmpty() || d.isEmpty()) uyar("İki kutuyu da doldur.")
            else {
                kaydet(kayit.sozler + (a to d)); t.text.clear(); c.text.clear()
                getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(c.windowToken, 0)
                uyar("Eklendi.")
            }
        }, kutu(ust = dp(8)))
        benim = dikey()
        sayfa.addView(benim, kutu())
        benimCiz()

        baslik(sayfa, "Böyle deme, şöyle de")
        assets.open("boyle_deme.txt").bufferedReader().useLines { s ->
            s.filter { '|' in it }.toList()
        }.forEach { s ->
            val (deme, de) = s.split('|')
            sayfa.addView(dikey().apply {
                background = basilir(Renk.KART, 14)
                setPadding(dp(14), dp(10), dp(14), dp(11))
                addView(yazi(deme, 14f, Renk.SOLUK).apply { paintFlags = paintFlags or android.graphics.Paint.STRIKE_THRU_TEXT_FLAG })
                addView(yazi(de, 16f))
                setOnClickListener { kopyala(de) }
            }, kutu(ust = dp(8)))
        }
        setContentView(ScrollView(this).apply { addView(sayfa) })
    }

    override fun onResume() {
        super.onResume()
        durumCiz()
    }

    private fun durumCiz() {
        durum.removeAllViews()
        durum.background = sekil(Renk.KART, 18)
        durum.setPadding(dp(16), dp(16), dp(16), dp(16))
        if (acikMi()) {
            durum.addView(yazi("Asistan açık", 20f, Renk.ton(Ton.ESPRI), true))
            durum.addView(yazi("WhatsApp'ta bir sohbet aç. Cevaba dokununca mesaj kutusuna yazılır, göndermek sana kalır.", 16f), kutu(ust = dp(4)))
            durum.addView(Switch(this).apply {
                text = "Yeni mesaj gelince cevapları kendiliğinden aç"
                textSize = 16f
                setTextColor(Renk.YAZI)
                minHeight = dp(48)
                isChecked = kayit.otomatikAc
                setOnCheckedChangeListener { _, v -> kayit.otomatikAc = v }
            }, kutu(ust = dp(8)))
            durum.addView(dugme("WhatsApp'ı aç") {
                val i = Ekran.PAKETLER.firstNotNullOfOrNull { packageManager.getLaunchIntentForPackage(it) }
                if (i != null) startActivity(i) else uyar("Bu telefonda WhatsApp bulunamadı.")
            }, kutu(ust = dp(8)))
        } else {
            durum.addView(yazi("Bir izin kaldı", 20f, Renk.VURGU, true))
            durum.addView(yazi("Gelen mesajı okuyabilmesi için Erişilebilirlik ayarlarında Laf Asistanı'nı aç. Uygulamanın internet izni yok, mesajların telefonundan çıkmaz.", 16f), kutu(ust = dp(4)))
            durum.addView(dugme("Erişilebilirlik ayarlarını aç") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }, kutu(ust = dp(12)))
            if (Build.VERSION.SDK_INT >= 33) {
                durum.addView(yazi("\"Kısıtlanmış ayar\" uyarısı çıkarsa: uygulama bilgisini aç, sağ üstteki üç noktadan \"Kısıtlanmış ayarlara izin ver\"i seç, sonra yukarıdaki adımı tekrarla.", 14f, Renk.SOLUK), kutu(ust = dp(14)))
                durum.addView(dugme("Uygulama bilgisini aç", false) {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                }, kutu(ust = dp(8)))
            }
        }
    }

    private fun acikMi(): Boolean {
        val ben = ComponentName(this, AsistanServisi::class.java)
        return Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            .split(':').any { ComponentName.unflattenFromString(it) == ben }
    }

    private fun kaydet(v: List<Pair<String, String>>) {
        kayit.sozler = v
        motor = kayit.motor()
        benimCiz()
    }

    private fun benimCiz() {
        benim.removeAllViews()
        kayit.sozler.forEachIndexed { i, (t, c) ->
            benim.addView(LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                background = sekil(Renk.KART, 14)
                setPadding(dp(14), dp(6), dp(4), dp(6))
                addView(dikey().apply { addView(yazi(t, 14f, Renk.SOLUK)); addView(yazi(c, 16f)) }, LinearLayout.LayoutParams(0, -2, 1f))
                addView(yazi("Sil", 15f, Renk.ton(Ton.FLORT), true).apply {
                    gravity = Gravity.CENTER; minHeight = dp(48); minWidth = dp(56)
                    setOnClickListener { kaydet(kayit.sozler.filterIndexed { j, _ -> j != i }) }
                })
            }, kutu(ust = dp(8)))
        }
    }

    private fun dikey() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun baslik(l: LinearLayout, s: String) = l.addView(yazi(s, 22f, Renk.YAZI, true), kutu(ust = dp(32)))

    private fun giris(ipucu: String) = EditText(this).apply {
        hint = ipucu
        textSize = 16f
        setTextColor(Renk.YAZI)
        setHintTextColor(Renk.SOLUK)
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        background = sekil(Renk.ZEMIN, 12, Renk.CIZGI)
        setPadding(dp(14), dp(13), dp(14), dp(13))
    }

    private fun EditText.degisince(f: (String) -> Unit) = addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
        override fun afterTextChanged(s: Editable) = f(s.toString())
    })

    private fun kopyala(s: String) {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("cevap", s))
        if (Build.VERSION.SDK_INT < 33) uyar("Kopyalandı")
    }

    private fun uyar(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
