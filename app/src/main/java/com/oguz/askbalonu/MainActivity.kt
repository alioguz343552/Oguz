package com.oguz.askbalonu

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

@SuppressLint("SetTextI18n")
class MainActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var startButton: Button
    private lateinit var ownList: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = dp(20)
            setPadding(p, p, p, p)
        }
        root.add(text("Aşk Balonu 💕", 26f, PINK))
        status = text("", 16f, DARK)
        root.add(status)
        startButton = button("", PINK, Color.WHITE) { start() }
        root.add(startButton)
        root.add(button("Balonu kapat", PALE, PINK) {
            stopService(Intent(this, BubbleService::class.java))
        })

        root.add(text("Kendi mesajların", 20f, PINK), top = 28)
        val input = EditText(this).apply {
            hint = "Örn. aranızdaki özel bir şaka"
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        root.add(input)
        root.add(button("Ekle", PALE, PINK) {
            if (Messages.add(this, input.text.toString())) {
                input.text.clear()
                refreshOwn()
            } else {
                Toast.makeText(this, "Mesaj boş ya da zaten ekli.", Toast.LENGTH_SHORT).show()
            }
        })
        ownList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.add(ownList)
        setContentView(ScrollView(this).apply { addView(root) })
        refreshOwn()
    }

    override fun onResume() {
        super.onResume()
        val allowed = Settings.canDrawOverlays(this)
        status.text = if (allowed) {
            "Hazır! Balonu aç, WhatsApp'a geç, kalbe dokun ve mesaj seç. Balonu parmağınla taşıyabilirsin."
        } else {
            "Balonun WhatsApp'ın üstünde görünmesi için izin gerekiyor. Açılan listede Aşk Balonu'nu bulup izni aç."
        }
        startButton.text = if (allowed) "Balonu aç" else "İzin ver"
    }

    private fun start() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")),
            )
            return
        }
        // Bildirim izni verilmese de balon çalışır; yalnızca kapatma bildirimi görünmez.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        startForegroundService(Intent(this, BubbleService::class.java))
    }

    private fun refreshOwn() {
        ownList.removeAllViews()
        val own = Messages.own(this)
        if (own.isEmpty()) return
        ownList.add(text("Silmek için mesaja dokun.", 13f, MUTED))
        own.forEach { message ->
            ownList.add(
                text(message, 15f, DARK).apply {
                    background = rounded(PALE, 14)
                    val p = dp(12)
                    setPadding(p, p, p, p)
                    setOnClickListener { confirmDelete(message) }
                },
            )
        }
    }

    private fun confirmDelete(message: String) {
        AlertDialog.Builder(this)
            .setTitle("Bu mesaj silinsin mi?")
            .setMessage(message)
            .setPositiveButton("Sil") { _, _ ->
                Messages.remove(this, message)
                refreshOwn()
            }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private fun LinearLayout.add(view: View, top: Int = 10) = addView(
        view,
        LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(top) },
    )

    private fun text(value: String, size: Float, color: Int) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
    }

    private fun button(value: String, fill: Int, color: Int, onClick: () -> Unit) = Button(this).apply {
        text = value
        isAllCaps = false
        textSize = 16f
        setTextColor(color)
        background = rounded(fill, 24)
        setOnClickListener { onClick() }
    }
}
