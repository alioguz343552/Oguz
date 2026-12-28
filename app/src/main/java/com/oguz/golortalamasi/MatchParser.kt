package com.oguz.golortalamasi

import kotlin.math.abs

/** Ekrandaki bir metin parçası ve piksel konumu. */
data class TextItem(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val cx get() = (left + right) / 2
    val cy get() = (top + bottom) / 2
}

/** [day] yyyymmdd biçimindedir. */
data class Match(val day: Int, val home: String, val away: String, val homeGoals: Int, val awayGoals: Int)

/** [rows]: maç → satırın ekrandaki dikey konumu. */
data class ParsedScreen(val rows: Map<Match, Int>, val headingTeams: List<String>) {
    val matches get() = rows.keys.toList()
}

/**
 * Flashscore'un H2H / sonuç listelerini konuma bakarak çözer. Her satırda bir tarih,
 * alt alta iki takım ve alt alta iki skor beklenir. Emin olunmayan satır atlanır:
 * eksik maç, yanlış maçtan iyidir.
 */
object MatchParser {
    private val date = Regex("""^(\d{1,2})[./](\d{1,2})[./](\d{2}|\d{4})?$""")
    private val goals = Regex("""^\d{1,2}$""")
    private val letters = Regex("""\p{L}{2,}""")
    private val heading = Regex("""^(?:last matches|son maçlar[ıi]?|son karşılaşmalar[ıi]?)\s*[:\-–]\s*(.+)$""", RegexOption.IGNORE_CASE)

    fun parse(items: List<TextItem>, today: Int): ParsedScreen {
        val clean = items.map { it.copy(text = it.text.trim()) }.filter { it.text.isNotEmpty() }.distinct()
        val dates = clean.mapNotNull { i -> parseDate(i.text, today)?.let { i to it } }
        val rows = LinkedHashMap<Match, Int>()
        val used = HashSet<TextItem>()
        for ((homeScore, awayScore) in scorePairs(clean)) {
            val mid = (homeScore.cy + awayScore.cy) / 2
            val gap = awayScore.cy - homeScore.cy
            val (dateItem, day) = dates
                .filter { it.first !in used && it.first.right <= homeScore.left && abs(it.first.cy - mid) <= gap }
                .minByOrNull { abs(it.first.cy - mid) } ?: continue
            val home = teamFor(clean, homeScore, dateItem, gap) ?: continue
            val away = teamFor(clean, awayScore, dateItem, gap) ?: continue
            if (home == away) continue
            used += dateItem
            rows[Match(day, home, away, homeScore.text.toInt(), awayScore.text.toInt())] = mid
        }
        val teams = clean.sortedBy { it.top }.mapNotNull { heading.find(it.text)?.groupValues?.get(1)?.trim() }
        return ParsedScreen(rows, teams.distinct())
    }

    /** Aynı sütunda, birbirine en yakın duran rakamları ev/deplasman skoru olarak eşler. */
    private fun scorePairs(items: List<TextItem>): List<Pair<TextItem, TextItem>> {
        val pairs = ArrayList<Pair<TextItem, TextItem>>()
        val rest = items.filter { goals.matches(it.text) }.sortedBy { it.cx }.toMutableList()
        while (rest.isNotEmpty()) {
            val first = rest.first()
            val tolerance = maxOf(first.bottom - first.top, 12) / 2
            val column = rest.filter { abs(it.cx - first.cx) <= tolerance }.sortedBy { it.cy }
            rest.removeAll(column)
            var i = 0
            while (i < column.size - 1) {
                val a = column[i]
                val b = column[i + 1]
                val gap = b.cy - a.cy
                val nextGap = column.getOrNull(i + 2)?.let { it.cy - b.cy } ?: Int.MAX_VALUE
                val height = minOf(a.bottom - a.top, b.bottom - b.top)
                if (gap >= height / 2 && gap <= height * 2 && gap < nextGap) {
                    pairs += a to b
                    i += 2
                } else i++
            }
        }
        // Birden çok skor sütunu varsa (uzatma vb.) soldaki, yani maç sonucu önce gelir.
        return pairs.sortedWith(compareBy({ it.first.left }, { it.first.top }))
    }

    private fun teamFor(items: List<TextItem>, score: TextItem, date: TextItem, gap: Int): String? =
        items.filter {
            it.left >= date.right && it.right <= score.left &&
                abs(it.cy - score.cy) <= gap / 3 && letters.containsMatchIn(it.text)
        }.maxByOrNull { it.right - it.left }?.text

    private fun parseDate(text: String, today: Int): Int? {
        val m = date.find(text) ?: return null
        val d = m.groupValues[1].toInt()
        val mo = m.groupValues[2].toInt()
        if (d !in 1..31 || mo !in 1..12) return null
        val monthDay = mo * 100 + d
        val y = m.groupValues[3]
        val year = when (y.length) {
            4 -> y.toInt()
            2 -> 2000 + y.toInt()
            else -> if (monthDay <= today % 10000) today / 10000 else today / 10000 - 1
        }
        return year * 10000 + monthDay
    }
}
