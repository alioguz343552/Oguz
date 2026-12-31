package com.oguz.askbalonu

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.widget.ImageView
import android.widget.Toast
import kotlin.math.abs

/** Diğer uygulamaların üstünde duran balon. Ekrandaki hiçbir içeriği okumaz. */
class BubbleService : Service() {

    private val windows by lazy { getSystemService(WindowManager::class.java) }
    private var bubble: View? = null
    private var panel: View? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        startInForeground()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
        } else if (bubble == null) {
            showBubble()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        closePanel()
        bubble?.let { windows.removeView(it) }
        bubble = null
        super.onDestroy()
    }

    private fun startInForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Balon açık", NotificationManager.IMPORTANCE_LOW),
        )
        val stop = PendingIntent.getService(
            this, 0,
            Intent(this, BubbleService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_heart)
            .setContentTitle("Aşk Balonu açık")
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Balonu kapat", stop).build())
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, notification)
        }
    }

    // NOT_FOCUSABLE: WhatsApp'ın klavyesi balon açıkken de çalışmaya devam eder.
    private fun overlayParams(width: Int, height: Int) = LayoutParams(
        width, height,
        LayoutParams.TYPE_APPLICATION_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT,
    )

    @SuppressLint("ClickableViewAccessibility")
    private fun showBubble() {
        val size = dp(56)
        val params = overlayParams(size, size).apply {
            gravity = Gravity.TOP or Gravity.START
            x = resources.displayMetrics.widthPixels - size - dp(8)
            y = resources.displayMetrics.heightPixels / 3
        }
        val view = ImageView(this).apply {
            setImageResource(R.drawable.ic_heart)
            background = rounded(PINK, 28)
            val p = dp(14)
            setPadding(p, p, p, p)
            contentDescription = "Aşk Balonu mesajlarını aç"
            setOnClickListener { togglePanel() }
        }
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var dragging = false
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX; downY = event.rawY
                    startX = params.x; startY = params.y
                    dragging = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (abs(dx) > slop || abs(dy) > slop) dragging = true
                    if (dragging) {
                        val screen = resources.displayMetrics
                        params.x = (startX + dx.toInt()).coerceIn(0, maxOf(0, screen.widthPixels - size))
                        params.y = (startY + dy.toInt()).coerceIn(0, maxOf(0, screen.heightPixels - size))
                        windows.updateViewLayout(v, params)
                    }
                }
                MotionEvent.ACTION_UP -> if (!dragging) v.performClick()
            }
            true
        }
        windows.addView(view, params)
        bubble = view
    }

    private fun togglePanel() {
        if (panel != null) {
            closePanel()
            return
        }
        val screen = resources.displayMetrics
        val params = overlayParams(
            minOf(screen.widthPixels - dp(24), dp(420)),
            minOf(screen.heightPixels / 2, dp(420)),
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(64)
        }
        val view = PanelView(this, Messages.all(this), ::copy, ::closePanel)
        windows.addView(view, params)
        panel = view
    }

    private fun closePanel() {
        panel?.let { windows.removeView(it) }
        panel = null
    }

    private fun copy(message: Message) {
        getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("Aşk Balonu", message.text))
        Toast.makeText(this, "Kopyalandı! Mesaj kutusuna basılı tutup yapıştır.", Toast.LENGTH_SHORT).show()
        closePanel()
    }

    companion object {
        const val ACTION_STOP = "com.oguz.askbalonu.STOP"
        private const val CHANNEL = "bubble"
    }
}
