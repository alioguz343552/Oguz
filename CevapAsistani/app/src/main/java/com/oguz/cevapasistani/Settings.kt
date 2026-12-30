package com.oguz.cevapasistani

import android.content.Context

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    init {
        prefs.edit().remove("api_key").apply() // 1.0 sürümünden kalan, artık kullanılmayan anahtar
        // Bir kez doldurulur; kullanıcı değiştirir veya silerse geri gelmez.
        if (!prefs.getBoolean("notes_filled", false)) {
            if (prefs.getString("notes", "").isNullOrBlank()) prefs.edit().putString("notes", DEFAULT_NOTES).apply()
            prefs.edit().putBoolean("notes_filled", true).apply()
        }
    }

    /** İki anahtar da boşsa yapay zekâ kapalıdır ve telefondan hiçbir şey çıkmaz. */
    var geminiKey: String
        get() = prefs.getString("gemini_key", "").orEmpty()
        set(value) = prefs.edit().putString("gemini_key", value.filterNot(Char::isWhitespace)).apply()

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

    private companion object {
        const val DEFAULT_NOTES =
            "Zeki, sempatik, cana yakın ve kendine güvenen bir erkeğim. Rahat ve kısa yazarım, imla kullanmam. " +
                "Karşımdakini dinlerim, küçük ayrıntıları yakalarım, ilgimi belli ederim ama yapışmam. " +
                "Yeri gelince espri yapar, tatlı tatlı takılır, ince flört ederim; karşımdaki üzgünse şakayı bırakırım. " +
                "Samimiyeti karşımdakine göre ayarlarım, aşkım hayatım gibi hitapları yeri gelince kullanırım. " +
                "Nasihat vermem, lafı uzatmam, eski konuları açmam. " +
                "Cevaplarım hoşuna gitsin, vay be dedirtsin ama yapmacık durmasın."
    }
}
