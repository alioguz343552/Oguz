package com.oguz.golortalamasi

import kotlin.math.abs

/** Ekrandaki bir metin parçası ve piksel konumu. */
data class TextItem(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int, val selected: Boolean = false) {
    val cx get() = (left + right) / 2
    val cy get() = (top + bottom) / 2
}

/** [day] yyyymmdd biçimindedir. */
data class Match(val day: Int, val home: String, val away: String, val homeGoals: Int, val awayGoals: Int)

/** [rows]: maç → satırın ekrandaki dikey konumu. */
data class ParsedScreen(val rows: Map<Match, Int>, val headingTeams: List<String>, val dateCount: Int) {
    val matches get() = rows.keys.toList()
}

/**
 * Flashscore'un H2H / sonuç listelerini konuma bakarak çözer. Üç düzen tanınır:
 * alt alta takım ve skorlar, tek satırda "Ev 2-1 Deplasman" ve tek metinde birleşik satır. Emin olunmayan satır atlanır:
 * eksik maç, yanlış maçtan iyidir.
 */
object MatchParser {
    private val date = Regex("""^(\d{1,2})[./](\d{1,2})[./]?(\d{4}|\d{2})?(?:\s+\d{1,2}:\d{2})?$""")
    private val inlineScore = Regex("""^(\d{1,2})\s*[-–]\s*(\d{1,2})$""")
    private val separators = Regex("""[\n,;|]+""")
    private val goals = Regex("""^\d{1,2}$""")
    private val letters = Regex("""\p{L}{2,}""")
    private val heading = Regex("""^(?:last matches|son maçlar[ıi]?|son karşılaşmalar[ıi]?)\s*[:\-–]\s*(.+)$""", RegexOption.IGNORE_CASE)

    fun parse(items: List<TextItem>, today: Int): ParsedScreen {
        val clean = items.map { it.copy(text = it.text.trim()) }.filter { it.text.isNotEmpty() }.distinct()
        val dates = clean.mapNotNull { i -> parseDate(i.text, today)?.let { i to it } }
        val rows = LinkedHashMap<Match, Int>()
        val used = HashSet<TextItem>()
        for ((homeScore, awayScore, needsCenteredDate) in scorePairs(clean)) {
            val mid = (homeScore.cy + awayScore.cy) / 2
            val gap = awayScore.cy - homeScore.cy
            val (dateItem, day) = dates
                .filter { it.first !in used && it.first.cx < homeScore.left && abs(it.first.cy - mid) <= if (needsCenteredDate) gap / 4 else gap }
                .minByOrNull { abs(it.first.cy - mid) } ?: continue
            val home = teamFor(clean, homeScore, dateItem, gap) ?: continue
            val away = teamFor(clean, awayScore, dateItem, gap) ?: continue
            if (home == away) continue
            used += dateItem
            rows[Match(day, home, away, homeScore.text.toInt(), awayScore.text.toInt())] = mid
        }
        addInlineRows(clean, dates, used, rows)
        for (item in clean) parseMerged(item.text, today)?.let { if (it !in rows) rows[it] = item.cy }
        val teams = clean.sortedBy { it.top }.mapNotNull { heading.find(it.text)?.groupValues?.get(1)?.trim() }
        return ParsedScreen(rows, teams.distinct(), dates.size)
    }

    /** Tek satır düzeni: tarih, ev sahibi, "2 - 1", deplasman aynı hizada. */
    private fun addInlineRows(items: List<TextItem>, dates: List<Pair<TextItem, Int>>, used: MutableSet<TextItem>, rows: MutableMap<Match, Int>) {
        for (score in items) {
            val m = inlineScore.find(score.text) ?: continue
            val line = (score.bottom - score.top) / 2
            val (dateItem, day) = dates.filter { it.first !in used && abs(it.first.cy - score.cy) <= line }
                .minByOrNull { abs(it.first.cy - score.cy) } ?: continue
            val names = items.filter { it !== score && it !== dateItem && abs(it.cy - score.cy) <= line && letters.containsMatchIn(it.text) }
            val home = names.filter { it.right <= score.left }.maxByOrNull { it.right }?.text ?: continue
            val away = names.filter { it.left >= score.right }.minByOrNull { it.left }?.text ?: continue
            used += dateItem
            rows[Match(day, home, away, m.groupValues[1].toInt(), m.groupValues[2].toInt())] = score.cy
        }
    }

    /** Bütün satır tek metin olarak verilmişse: "20.12.26, SL, Ev, Deplasman, 3, 1, G". */
    private fun parseMerged(text: String, today: Int): Match? {
        val parts = text.split(separators).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size < 4) return null
        val days = parts.mapNotNull { parseDate(it, today) }
        if (days.size != 1) return null
        val inline = parts.mapNotNull { inlineScore.find(it) }.singleOrNull()
        val plain = parts.withIndex().filter { goals.matches(it.value) }
        val score = when {
            inline != null -> inline.groupValues[1].toInt() to inline.groupValues[2].toInt()
            plain.size == 2 -> plain[0].value.toInt() to plain[1].value.toInt()
            else -> return null
        }
        // Lig kodu (SL) ve sonuç harfi (G/B/M) takım değildir; tam iki ad kalmıyorsa emin olunamaz.
        val names = parts.filter { letters.containsMatchIn(it) && !(it.length <= 3 && it == it.uppercase()) }
        return if (names.size == 2 && names[0] != names[1]) Match(days[0], names[0], names[1], score.first, score.second) else null
    }

    /** Aynı sütunda, birbirine en yakın duran rakamları ev/deplasman skoru olarak eşler. */
    private fun scorePairs(items: List<TextItem>): List<Triple<TextItem, TextItem, Boolean>> {
        val pairs = ArrayList<Triple<TextItem, TextItem, Boolean>>()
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
                val previousGap = column.getOrNull(i - 1)?.let { a.cy - it.cy } ?: Int.MAX_VALUE
                // Satırlar eşit aralıklıysa eşleşme rakamlardan anlaşılmaz; tarihin tam ortada olması gerekir.
                val even = abs(gap - nextGap) <= gap / 8 || abs(gap - previousGap) <= gap / 8
                val plausible = gap >= height / 2 && gap <= height * 3
                if (plausible && even) {
                    pairs += Triple(a, b, true)
                    i++
                } else if (plausible && gap < nextGap) {
                    pairs += Triple(a, b, false)
                    i += 2
                } else i++
            }
        }
        // Birden çok skor sütunu varsa (uzatma vb.) soldaki, yani maç sonucu önce gelir.
        return pairs.sortedWith(compareBy({ it.first.left }, { it.first.top }))
    }

    private fun teamFor(items: List<TextItem>, score: TextItem, date: TextItem, gap: Int): String? =
        items.filter {
            it.cx > date.cx && it.left > date.left && it.cx < score.cx && it.left < score.left &&
                abs(it.cy - score.cy) <= gap / 3 && letters.containsMatchIn(it.text)
        }.maxByOrNull { it.right - it.left }?.text

    fun isDate(text: String) = parseDate(text.trim(), 20000101) != null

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
