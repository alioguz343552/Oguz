package com.oguz.cevapasistani

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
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
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var settings: Settings
    private lateinit var store: ModelStore
    private val main = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        settings = Settings(this)
        store = ModelStore(this)
        findViewById<EditText>(R.id.custom_replies).setText(settings.customReplies)
        findViewById<EditText>(R.id.notes).setText(settings.notes)
        findViewById<Button>(R.id.download).setOnClickListener { download() }
        findViewById<Button>(R.id.open_accessibility).setOnClickListener {
            startActivity(Intent(ACTION_ACCESSIBILITY_SETTINGS))
        }
        findViewById<Button>(R.id.open_app_info).setOnClickListener {
            startActivity(Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
    }

    override fun onResume() {
        super.onResume()
        refreshDownload()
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
        settings.customReplies = findViewById<EditText>(R.id.custom_replies).text.toString()
        settings.notes = findViewById<EditText>(R.id.notes).text.toString()
        super.onPause()
    }

    private fun download() {
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
        startForegroundService(Intent(this, DownloadService::class.java))
        main.postDelayed(::refreshDownload, 300)
    }

    private fun refreshDownload() {
        main.removeCallbacksAndMessages(null)
        val state = DownloadService.state
        val running = state as? DownloadService.State.Running
        findViewById<TextView>(R.id.model_status).text = when {
            store.isReady -> "Hazır. İnternet olmadan da çalışır."
            running != null && running.percent == 100 -> "Dosya kontrol ediliyor…"
            running != null -> "İndiriliyor: %${running.percent}. Uygulamadan çıkabilirsin."
            state is DownloadService.State.Failed -> state.message
            else -> "Hazır cevaplar bunsuz da çalışır. Bir kez indirilir, 2,5 GB; cevabı birkaç dakika sürebilir." + memoryWarning()
        }
        findViewById<ProgressBar>(R.id.model_progress).apply {
            visibility = if (running != null) View.VISIBLE else View.GONE
            progress = running?.percent ?: 0
        }
        findViewById<Button>(R.id.download).visibility =
            if (store.isReady || running != null) View.GONE else View.VISIBLE
        if (running != null) main.postDelayed(::refreshDownload, 1_000)
    }

    private fun memoryWarning(): String {
        val memory = ActivityManager.MemoryInfo().also(getSystemService(ActivityManager::class.java)::getMemoryInfo)
        return if (memory.totalMem < MIN_COMFORTABLE_MEMORY) {
            " Bu telefonun belleği az; cevaplar çok yavaş gelebilir veya hiç gelmeyebilir."
        } else {
            ""
        }
    }

    private fun isServiceEnabled(): Boolean =
        Secure.getString(contentResolver, Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            .split(':')
            .any { ComponentName.unflattenFromString(it) == ComponentName(this, ReplyService::class.java) }

    private companion object {
        /** "6 GB" telefonlar yaklaşık 5,5 GB bildirir. */
        const val MIN_COMFORTABLE_MEMORY = 5_300_000_000L
    }
}
