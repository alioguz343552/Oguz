package com.oguz.cevapasistani

import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo

/** WhatsApp sohbet ekranını erişilebilirlik ağacından okur ve mesaj kutusuna yazar. */
class WhatsAppScreen private constructor(
    private val root: AccessibilityNodeInfo,
    private val entry: AccessibilityNodeInfo,
) {
    private val pkg = root.packageName

    private fun AccessibilityNodeInfo.find(id: String): List<AccessibilityNodeInfo> =
        findAccessibilityNodeInfosByViewId("$pkg:id/$id").orEmpty()

    private fun AccessibilityNodeInfo.textOf(id: String): String =
        find(id).firstOrNull()?.text?.toString()?.trim().orEmpty()

    val contact: String get() = root.textOf("conversation_contact_name")

    val isEntryEmpty: Boolean
        get() {
            entry.refresh()
            return entry.text.isNullOrEmpty() || entry.isShowingHintText ||
                entry.text.toString() == entry.hintText?.toString()
        }

    val entryText: String
        get() {
            entry.refresh()
            return entry.text?.toString().orEmpty()
        }

    private val lists get() = root.findAccessibilityNodeInfosByViewId("android:id/list").orEmpty()

    /** Geçmişe kaydırılmışsa ekrandaki son mesaj, sohbetin son mesajı değildir. */
    val isAtBottom: Boolean
        get() = lists.none { AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD in it.actionList }

    fun read(): Chat {
        val window = Rect().also(root::getBoundsInScreen)
        val rows = lists.flatMap { list -> (0 until list.childCount).mapNotNull(list::getChild) }
        val messages = rows.mapNotNull { row ->
            val time = row.find("date").lastOrNull() ?: return@mapNotNull null // gün ayracı, sistem notu
            val body = row.find("message_text").lastOrNull()
            val bounds = Rect().also(time::getBoundsInScreen)
            body?.let { bounds.union(Rect().also(it::getBoundsInScreen)) }
            ChatMessage(
                fromMe = isFromMe(row.find("status").isNotEmpty(), bounds.left, bounds.right, window.left, window.right),
                text = body?.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                    ?: NON_TEXT_MESSAGE,
                time = time.text?.toString().orEmpty(),
            )
        }
        return Chat(contact, messages)
    }

    fun write(text: String): Boolean = entry.performAction(
        AccessibilityNodeInfo.ACTION_SET_TEXT,
        Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        },
    )

    companion object {
        val PACKAGES = setOf("com.whatsapp", "com.whatsapp.w4b")

        /** Açık bir sohbet ekranı değilse null döner. */
        fun from(root: AccessibilityNodeInfo): WhatsAppScreen? {
            val pkg = root.packageName?.toString()
            if (pkg !in PACKAGES) return null
            val entry = root.findAccessibilityNodeInfosByViewId("$pkg:id/entry").orEmpty().firstOrNull() ?: return null
            return WhatsAppScreen(root, entry).takeIf { it.contact.isNotEmpty() }
        }
    }
}
