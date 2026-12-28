package com.oguz.golortalamasi

import kotlin.math.abs

data class StatLine(val name: String, val home: String, val away: String)

/** İstatistikler sekmesi: ortada ad, iki yanında takımların değeri. */
object StatisticsParser {
    private val value = Regex("""^\d{1,4}(?:[.,]\d{1,2})?\s*%?(?:\s*\(\d+/\d+\))?$|^%\s*\d{1,3}$""")
    private val letters = Regex("""\p{L}{2,}""")

    fun parse(items: List<TextItem>, screenWidth: Int): List<StatLine> {
        val center = screenWidth / 2
        val rows = items.filter { letters.containsMatchIn(it.text) && abs(it.cx - center) <= screenWidth / 10 }.mapNotNull { name ->
            val line = items.filter { value.matches(it.text.trim()) && abs(it.cy - name.cy) <= (name.bottom - name.top) * 0.6 }
            val home = line.filter { it.right <= name.left }.minByOrNull { it.left } ?: return@mapNotNull null
            val away = line.filter { it.left >= name.right }.maxByOrNull { it.right } ?: return@mapNotNull null
            StatLine(name.text.trim(), home.text.trim(), away.text.trim())
        }
        // Tek satır başka bir ekrandan rastlantı olabilir.
        return if (rows.size >= 2) rows else emptyList()
    }
}
