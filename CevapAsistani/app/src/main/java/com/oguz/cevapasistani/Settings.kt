package com.oguz.cevapasistani

import android.content.Context

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    init {
        prefs.edit().remove("api_key").apply() // 1.0 sürümünden kalan, artık kullanılmayan anahtar
    }

    /** Boşsa yapay zekâ kapalıdır ve telefondan hiçbir şey çıkmaz. */
    var groqKey: String
        get() = prefs.getString("groq_key", "").orEmpty()
        set(value) = prefs.edit().putString("groq_key", value.filterNot(Char::isWhitespace)).apply()

    var notes: String
        get() = prefs.getString("notes", "").orEmpty()
        set(value) = prefs.edit().putString("notes", value).apply()

    /** Kullanıcının kendi hazır cevapları; biçimi için bkz. [QuickReplies]. */
    var customReplies: String
        get() = prefs.getString("custom_replies", "").orEmpty()
        set(value) = prefs.edit().putString("custom_replies", value).apply()

    fun isAuto(contact: String): Boolean = contact in autoContacts()

    fun setAuto(contact: String, enabled: Boolean) {
        val updated = if (enabled) autoContacts() + contact else autoContacts() - contact
        prefs.edit().putStringSet("auto_contacts", updated).apply()
    }

    private fun autoContacts(): Set<String> = prefs.getStringSet("auto_contacts", emptySet()).orEmpty()
}
