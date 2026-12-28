package com.oguz.golortalamasi

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (20 * resources.displayMetrics.density).toInt()
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }
        fun text(s: String, size: Float) = TextView(this).apply {
            text = s; textSize = size; setTextColor(Color.WHITE); setPadding(0, 0, 0, pad)
        }.also(box::addView)
        fun button(s: String, action: () -> Unit) =
            box.addView(Button(this).apply { text = s; isAllCaps = false; setOnClickListener { action() } })

        text("Gol Ortalaması", 28f)
        status = text("", 18f)
        text("1. Aşağıdaki düğmeyle erişilebilirlik ayarlarını aç, \"Gol Ortalaması\"nı bul ve etkinleştir.\n" +
            "Android \"kısıtlanmış ayar\" uyarısı verirse: Uygulama bilgisi → sağ üstte ⋮ → Kısıtlanmış ayarlara izin ver, sonra tekrar dene.\n\n" +
            "2. Flashscore'da bir maç aç ve yeşil GOL düğmesine dokun.\n\n" +
            "3. PUAN DURUMU altında Genel, İç saha, Dış saha ve Form'u, sonra H2H'yi gez. Her sekmede 2-3 saniye dur, iki takım da görünsün.\n\n" +
            "4. Panelde Rapor'a bas.", 15f)
        button("Erişilebilirlik ayarlarını aç") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        button("Uygulama bilgisi") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
        box.addView(CheckBox(this).apply {
            text = "GOL düğmesini her uygulamada göster (düğme Flashscore'da çıkmazsa veya siteyi tarayıcıda kullanıyorsan)"
            setTextColor(Color.WHITE)
            isChecked = Prefs.allApps(this@MainActivity)
            setOnCheckedChangeListener { _, on -> Prefs.setAllApps(this@MainActivity, on) }
        })
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(box)
        })
    }

    override fun onResume() {
        super.onResume()
        val name = ComponentName(this, OverlayService::class.java)
        val on = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty().split(':').any { ComponentName.unflattenFromString(it) == name }
        status.text = if (on) "● Servis açık" else "● Servis kapalı"
        status.setTextColor(Color.parseColor(if (on) "#3DDC84" else "#FF6B6B"))
    }
}
