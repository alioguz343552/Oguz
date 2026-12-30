package com.oguz.cevapasistani

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import android.provider.Settings.Secure
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import java.io.File
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var settings: Settings
    private val main = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        settings = Settings(this)
        findViewById<EditText>(R.id.custom_replies).setText(settings.customReplies)
        findViewById<EditText>(R.id.notes).setText(settings.notes)
        findViewById<EditText>(R.id.gemini_key).setText(settings.geminiKey)
        findViewById<EditText>(R.id.groq_key).setText(settings.groqKey)
        findViewById<Button>(R.id.get_gemini_key).setOnClickListener { browse("https://aistudio.google.com/apikey") }
        findViewById<Button>(R.id.get_key).setOnClickListener { browse("https://console.groq.com/keys") }
        findViewById<Button>(R.id.data_controls).setOnClickListener { browse("https://console.groq.com/settings/data-controls") }
        findViewById<Button>(R.id.test_key).setOnClickListener { testKey() }
        findViewById<Button>(R.id.clear_history).setOnClickListener {
            ChatHistory(ReplyService.historyDir(this)).clear()
            Toast.makeText(this, "Saklanan mesajlar silindi", Toast.LENGTH_SHORT).show()
        }
        // 2.0 ve 3.0 sürümlerinin indirdiği 2,5 GB'lık model artık kullanılmıyor.
        thread { File(noBackupFilesDir, "model").deleteRecursively() }
        findViewById<Button>(R.id.open_accessibility).setOnClickListener {
            startActivity(Intent(ACTION_ACCESSIBILITY_SETTINGS))
        }
        findViewById<Button>(R.id.open_app_info).setOnClickListener {
            startActivity(Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
    }

    override fun onResume() {
        super.onResume()
        showKeyStatus()
        findViewById<TextView>(R.id.service_status).text = when {
            isServiceEnabled() -> "Açık. WhatsApp'ta bir sohbet aç, baloncuk sağda görünecek."
            Build.VERSION.SDK_INT >= 33 ->
                "Kapalı. Listeden Cevap Asistanı'nı bulup aç. “Kısıtlanmış ayar” uyarısı çıkarsa: Uygulama bilgisi, " +
                    "sağ üstteki ⋮ menüsü, “Kısıtlanmış ayarlara izin ver”, sonra tekrar dene."
            else -> "Kapalı. Listeden Cevap Asistanı'nı bulup aç."
        }
    }

    override fun onPause() {
        main.removeCallbacksAndMessages(null)
        saveKeys()
        settings.customReplies = findViewById<EditText>(R.id.custom_replies).text.toString()
        settings.notes = findViewById<EditText>(R.id.notes).text.toString()
        super.onPause()
    }

    private fun browse(url: String) = startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    private fun showKeyStatus() {
        findViewById<TextView>(R.id.key_status).text =
            listOfNotNull("Gemini".takeIf { settings.geminiKey.isNotEmpty() }, "Groq".takeIf { settings.groqKey.isNotEmpty() })
                .joinToString(" ve ").ifEmpty { null }?.let { "$it anahtarı kayıtlı." }
                ?: "Anahtar yok. Şimdilik yalnızca hazır cevaplar çıkar."
    }

    private fun saveKeys() {
        settings.geminiKey = findViewById<EditText>(R.id.gemini_key).text.toString()
        settings.groqKey = findViewById<EditText>(R.id.groq_key).text.toString()
    }

    private fun testKey() {
        saveKeys()
        val status = findViewById<TextView>(R.id.key_status)
        val client = AiClient(settings.geminiKey, settings.groqKey)
        if (!client.isConfigured) return showKeyStatus()
        status.text = "Deneniyor…"
        thread {
            val result = runCatching { client.check() }.getOrElse { "Beklenmeyen hata: $it" }
            main.post { status.text = result }
        }
    }

    private fun isServiceEnabled(): Boolean =
        Secure.getString(contentResolver, Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            .split(':')
            .any { ComponentName.unflattenFromString(it) == ComponentName(this, ReplyService::class.java) }
}
