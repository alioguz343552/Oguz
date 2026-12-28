package com.oguz.cevapasistani

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import android.provider.Settings.Secure
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var settings: Settings
    private lateinit var keyStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        settings = Settings(this)
        keyStatus = findViewById(R.id.key_status)
        keyStatus.text = if (settings.apiKey == null) {
            "console.anthropic.com adresinden alabilirsin."
        } else {
            "Anahtar kayıtlı. Değiştirmek istersen yenisini yaz."
        }
        findViewById<EditText>(R.id.notes).setText(settings.notes)
        findViewById<Button>(R.id.save).setOnClickListener { saveAndTest() }
        findViewById<Button>(R.id.open_accessibility).setOnClickListener {
            startActivity(Intent(ACTION_ACCESSIBILITY_SETTINGS))
        }
        findViewById<Button>(R.id.open_app_info).setOnClickListener {
            startActivity(Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
    }

    override fun onResume() {
        super.onResume()
        findViewById<TextView>(R.id.service_status).text = when {
            isServiceEnabled() -> "Açık. WhatsApp'ta bir sohbet aç, baloncuk sağda görünecek."
            Build.VERSION.SDK_INT >= 33 ->
                "Kapalı. Listeden Cevap Asistanı'nı bulup aç. “Kısıtlanmış ayar” uyarısı çıkarsa: Uygulama bilgisi, " +
                    "sağ üstteki ⋮ menüsü, “Kısıtlanmış ayarlara izin ver”, sonra tekrar dene."
            else -> "Kapalı. Listeden Cevap Asistanı'nı bulup aç."
        }
    }

    private fun isServiceEnabled(): Boolean =
        Secure.getString(contentResolver, Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            .split(':')
            .any { ComponentName.unflattenFromString(it) == ComponentName(this, ReplyService::class.java) }

    private fun saveAndTest() {
        val keyField = findViewById<EditText>(R.id.api_key)
        keyField.text.toString().trim().takeIf { it.isNotEmpty() }?.let {
            settings.apiKey = it
            keyField.text.clear()
        }
        val notes = findViewById<EditText>(R.id.notes).text.toString()
        settings.notes = notes
        val key = settings.apiKey
        if (key == null) {
            keyStatus.text = "Önce API anahtarını yaz."
            return
        }
        val button = findViewById<Button>(R.id.save)
        button.isEnabled = false
        keyStatus.text = "Kaydedildi, deneniyor…"
        thread {
            val sample = Chat("Deneme", listOf(ChatMessage(false, "Merhaba, nasılsın?", "12:00")))
            val message = runCatching { ReplyGenerator(key).suggest(sample, notes) }.fold(
                { "Çalışıyor. “Merhaba, nasılsın?” için örnek cevap: ${it.first()}" },
                { (it as? ReplyException)?.message ?: "Beklenmeyen hata: $it" },
            )
            runOnUiThread {
                keyStatus.text = message
                button.isEnabled = true
            }
        }
    }
}
