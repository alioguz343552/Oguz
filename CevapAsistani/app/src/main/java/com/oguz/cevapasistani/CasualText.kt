package com.oguz.cevapasistani

import java.util.Locale

// "I" hariç: İngilizce "I" ve "If" bozulmasın. "TL" gibi kısaltmalar da büyük kalır.
private val SENTENCE_START = Regex("(^|[.!?…]\\s+)((?!I)\\p{Lu})(?!\\p{Lu})")
private val QUOTES = Regex("[\"“”«»]|(?<=\\p{L})['’](?=\\p{L})")
private val DASH = Regex("\\s+[-–—]\\s+|—")
private val BEFORE_LETTER = Regex("[,;!…](?=\\p{L})")
private val AT_WORD_END = Regex("[.,;:!…]+(?=[\\s?]|$)")

/**
 * Cevabı telefondan rahatça yazılmış hâle getirir: cümle başı küçük, noktalama yok.
 * Anlamı değiştirebildiği için soru işaretine; saat, tutar ve bağlantılara dokunmaz.
 */
fun casual(text: String): String = text
    .replace(QUOTES, "")
    .replace(SENTENCE_START) { it.groupValues[1] + it.groupValues[2].lowercase(Locale.forLanguageTag("tr")) }
    .replace(DASH, " ")
    .replace(BEFORE_LETTER, " ")
    .replace(AT_WORD_END, "")
    .replace(Regex("\\?+"), "?")
    .replace(Regex("[ \\t]+"), " ")
    .trim()
