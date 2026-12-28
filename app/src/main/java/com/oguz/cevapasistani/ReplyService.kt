package com.oguz.cevapasistani

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import java.util.concurrent.Executors

class ReplyService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var settings: Settings
    private lateinit var overlay: Overlay
    private lateinit var engine: LocalEngine

    /** Sohbet değişince veya yeni istek başlayınca artar; geç gelen eski cevaplar atılır. */
    private var requestId = 0
    private var busy = false
    private var checkPending = false
    private var currentContact: String? = null
    private var handledKey: String? = null

    private val check = Runnable(::checkScreen)

    /** Model büyük olduğu için kullanılmayınca bellekten çıkarılır. */
    private val unload = Runnable { worker.execute(engine::stop) }

    override fun onServiceConnected() {
        settings = Settings(this)
        engine = LocalEngine(this)
        overlay = Overlay(this, ::suggest)
        scheduleCheck(0)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) = scheduleCheck(CHECK_DELAY_MS)

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        main.removeCallbacksAndMessages(null)
        if (::overlay.isInitialized) overlay.hideAll()
        if (::engine.isInitialized) engine.stop() // süren istek de böylece hemen biter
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
        val chat = screen()?.read() ?: return
        if (chat.messages.isEmpty()) {
            overlay.showMessage("Ekranda okunabilen mesaj bulunamadı.")
            return
        }
        // Bekleyen yapay zekâ isteği varsa sonucu artık bu kartın üstüne yazmasın.
        requestId++
        busy = false
        showReplies(chat, QuickReplies(settings.customReplies).suggest(chat).replies, offerAi = engine.isInstalled)
    }

    private fun askAi(chat: Chat) {
        overlay.showLoading()
        request(chat) { replies -> showReplies(chat, replies, offerAi = false) }
    }

    private fun showReplies(chat: Chat, replies: List<String>, offerAi: Boolean) = overlay.showReplies(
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
        onAskAi = if (offerAi) ({ askAi(chat) }) else null,
    )

    private fun request(chat: Chat, onReplies: (List<String>) -> Unit) {
        val notes = settings.notes
        val id = ++requestId
        busy = true
        main.removeCallbacks(unload)
        worker.execute {
            val result = runCatching { engine.suggest(chat, notes) }
            main.post {
                main.removeCallbacks(unload)
                main.postDelayed(unload, UNLOAD_DELAY_MS)
                if (id != requestId) return@post
                busy = false
                result.onSuccess(onReplies).onFailure {
                    overlay.showMessage((it as? ReplyException)?.message ?: "Beklenmeyen hata: $it")
                }
            }
        }
    }

    /** Cevap beklerken sohbet değiştiyse yanlış kişiye yazmamak için kontrol eder. */
    private fun insert(chat: Chat, reply: String, onlyIfEmpty: Boolean) {
        val screen = screen()
        if (screen == null || screen.contact != chat.contact) return
        if (onlyIfEmpty && !screen.isEntryEmpty) return
        if (!screen.write(reply)) Toast.makeText(this, "Mesaj kutusuna yazılamadı", Toast.LENGTH_SHORT).show()
    }

    private companion object {
        const val CHECK_DELAY_MS = 500L
        const val POLL_MS = 1000L
        const val UNLOAD_DELAY_MS = 3 * 60_000L
    }
}
