package com.oguz.cevapasistani

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import java.io.File
import java.util.concurrent.Executors

class ReplyService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var settings: Settings
    private lateinit var overlay: Overlay
    private lateinit var history: ChatHistory

    /** Sohbet değişince veya yeni istek başlayınca artar; geç gelen eski cevaplar atılır. */
    private var requestId = 0
    private var busy = false
    private var checkPending = false
    private var currentContact: String? = null
    private var handledKey: String? = null

    private val check = Runnable(::checkScreen)

    override fun onServiceConnected() {
        settings = Settings(this)
        history = ChatHistory(historyDir(this))
        overlay = Overlay(this, ::suggest)
        scheduleCheck(0)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) = scheduleCheck(CHECK_DELAY_MS)

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        main.removeCallbacksAndMessages(null)
        if (::overlay.isInitialized) overlay.hideAll()
        requestId++ // süren isteğin sonucu artık gösterilmesin
        worker.shutdownNow()
        return super.onUnbind(intent)
    }

    private fun scheduleCheck(delay: Long) {
        // Bekleyen kontrol ertelenmez; sürekli olay gelse bile çalışır.
        if (checkPending) return
        checkPending = true
        main.postDelayed(check, delay)
    }

    private fun screen(): WhatsAppScreen? =
        windows.asSequence().mapNotNull { it.root }.mapNotNull(WhatsAppScreen::from).firstOrNull()

    private fun checkScreen() {
        checkPending = false
        val screen = screen()
        if (screen?.contact != currentContact) {
            currentContact = screen?.contact
            requestId++
            busy = false
            overlay.hideCard()
        }
        if (screen == null) {
            overlay.hideAll()
            return // WhatsApp'tan yeni olay gelince tekrar bakılır.
        }
        overlay.showBubble()
        if (!busy && !overlay.isCardShown && settings.isAuto(screen.contact) &&
            screen.isAtBottom && screen.isEntryEmpty
        ) {
            val chat = screen.read()
            val key = chat.pendingKey
            if (key != null && key != handledKey) {
                handledKey = key
                val result = QuickReplies(settings.customReplies).suggest(chat)
                if (result.matched) insert(chat, result.replies.first(), onlyIfEmpty = true)
            }
        }
        // Servise yalnızca WhatsApp olayları geldiği için, uygulamadan çıkıldığını böyle anlarız.
        scheduleCheck(POLL_MS)
    }

    private fun suggest() {
        val screen = screen() ?: return
        val chat = screen.read()
        if (chat.messages.isEmpty()) {
            overlay.showMessage("Ekranda okunabilen mesaj bulunamadı.")
            return
        }
        // Yukarı kaydırılmışsa ekrandakiler son mesajlar değildir; kaydın sırasını bozmasın.
        val full = if (screen.isAtBottom) history.remember(chat) else chat
        if (settings.groqKey.isEmpty()) {
            showReplies(full, "Hazır cevaplar. Yapay zekâ için uygulamaya Groq anahtarını ekle.", quickReplies(full), null)
        } else {
            askAi(full, emptyList())
        }
    }

    private fun quickReplies(chat: Chat) = QuickReplies(settings.customReplies).suggest(chat).replies

    /** Sohbeti yalnızca kullanıcı dokununca gönderir. */
    private fun askAi(chat: Chat, avoid: List<String>) {
        val client = GroqClient(settings.groqKey)
        val notes = settings.notes
        val id = ++requestId
        busy = true
        overlay.showLoading()
        worker.execute {
            val result = runCatching { client.suggest(chat, notes, avoid) }
            main.post {
                if (id != requestId) return@post
                busy = false
                result.onSuccess { replies ->
                    val title = if (chat.messages.last().fromMe) "Son mesaj senden. İstersen ekle:" else "Yazmak için birine dokun"
                    showReplies(chat, title, replies) { askAi(chat, avoid + replies) }
                }.onFailure { error ->
                    val reason = (error as? ReplyException)?.message ?: "Beklenmeyen hata: $error"
                    showReplies(chat, "$reason Hazır cevaplar:", quickReplies(chat)) { askAi(chat, avoid) }
                }
            }
        }
    }

    private fun showReplies(chat: Chat, title: String, replies: List<String>, onAnother: (() -> Unit)?) =
        overlay.showReplies(
            title,
            replies,
            auto = settings.isAuto(chat.contact),
            onPick = { reply ->
                overlay.hideCard()
                insert(chat, reply, onlyIfEmpty = false)
            },
            onAutoChanged = { enabled ->
                // Şu anki mesaj zaten cevaplandı; otomatik yazma bir sonrakinden başlar.
                handledKey = chat.pendingKey
                settings.setAuto(chat.contact, enabled)
            },
            onAnother = onAnother,
        )

    /** Cevap beklerken sohbet değiştiyse yanlış kişiye yazmamak için kontrol eder. */
    private fun insert(chat: Chat, reply: String, onlyIfEmpty: Boolean) {
        val screen = screen()
        if (screen == null || screen.contact != chat.contact) return
        if (onlyIfEmpty && !screen.isEntryEmpty) return
        if (!screen.write(reply)) Toast.makeText(this, "Mesaj kutusuna yazılamadı", Toast.LENGTH_SHORT).show()
    }

    companion object {
        fun historyDir(context: Context) = File(context.noBackupFilesDir, "history")

        private const val CHECK_DELAY_MS = 500L
        private const val POLL_MS = 1000L
    }
}
