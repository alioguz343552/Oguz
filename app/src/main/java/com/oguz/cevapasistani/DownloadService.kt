package com.oguz.cevapasistani

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import java.io.IOException
import kotlin.concurrent.thread

/** Modeli, uygulamadan çıkılsa da sürecek şekilde indirir. */
class DownloadService : Service() {
    private var worker: Thread? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "İndirme", NotificationManager.IMPORTANCE_LOW))
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, notification(0), type) else startForeground(1, notification(0))
        if (worker == null) {
            state = State.Running(0)
            worker = thread { run() }
        }
        return START_NOT_STICKY
    }

    private fun run() {
        val store = ModelStore(this)
        val notifications = getSystemService(NotificationManager::class.java)
        var shown = -1
        var failures = 0
        while (true) {
            try {
                store.download { bytes ->
                    failures = 0
                    val percent = (bytes * 100 / ModelStore.SIZE).toInt()
                    if (percent != shown) {
                        shown = percent
                        state = State.Running(percent)
                        notifications.notify(1, notification(percent))
                    }
                }
                state = State.Idle
                break
            } catch (e: InterruptedException) {
                state = State.Idle
                break
            } catch (e: NotEnoughSpaceException) {
                state = State.Failed("Telefonda yer yok. ${e.missingBytes / 1_000_000 + 1} MB daha boşalt.")
                break
            } catch (e: IOException) {
                // Bağlantı kısa süre kesilirse kaldığı yerden devam eder.
                if (++failures >= MAX_FAILURES) {
                    state = State.Failed("İndirme durdu (${e.message}). Tekrar dokunursan kaldığı yerden devam eder.")
                    break
                }
                try {
                    Thread.sleep(5_000)
                } catch (e: InterruptedException) {
                    state = State.Idle
                    break
                }
            }
        }
        stopSelf()
    }

    private fun notification(percent: Int): Notification = Notification.Builder(this, CHANNEL)
        .setSmallIcon(android.R.drawable.stat_sys_download)
        .setContentTitle("Yapay zekâ indiriliyor")
        .setContentText("%$percent")
        .setProgress(100, percent, percent == 0)
        .setOngoing(true)
        .setContentIntent(
            PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
        )
        .build()

    override fun onTimeout(startId: Int, fgsType: Int) = stopSelf()

    override fun onDestroy() {
        worker?.interrupt()
        super.onDestroy()
    }

    sealed interface State {
        data object Idle : State
        data class Running(val percent: Int) : State
        data class Failed(val message: String) : State
    }

    companion object {
        private const val CHANNEL = "download"
        private const val MAX_FAILURES = 6

        @Volatile
        var state: State = State.Idle
            private set
    }
}
