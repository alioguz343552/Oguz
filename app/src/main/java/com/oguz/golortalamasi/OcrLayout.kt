package com.oguz.golortalamasi

import kotlin.math.abs

/** Görüntüden okunan kelimeleri hücrelere ayırır ve okunamayan sayı hücrelerini bulur. */
object OcrLayout {
    private val letters = Regex("""\p{L}{2,}""")
    private val number = Regex("""^\d{1,3}$""")
    private val goalsCell = Regex("""^\d{1,3}\s*:\s*\d{1,3}$""")

    fun cells(lines: List<List<TextItem>>): List<TextItem> {
        val cells = lines.flatMap { line ->
            val out = ArrayList<MutableList<TextItem>>()
            for (w in line.sortedBy { it.left }) {
                val last = out.lastOrNull()?.last()
                if (last != null && w.left - last.right <= (last.bottom - last.top) * 0.9) out.last() += w else out += mutableListOf(w)
            }
            out
        }
        // Takım adları aynı hizada başlar; logodaki yazı ada yapışmışsa o hizadan ayrılır.
        val starts = cells.map { it.first() }.filter { letters.containsMatchIn(it.text) }.map { it.left }
        fun aligned(x: Int, tolerance: Int) = starts.count { abs(it - x) <= tolerance }
        return cells.flatMap { words ->
            val tolerance = words.maxOf { it.bottom - it.top } / 3
            val cut = words.indices.drop(1).firstOrNull { aligned(words[it].left, tolerance).let { n -> n >= 3 && n > aligned(words[0].left, tolerance) } }
            if (cut == null) listOf(join(words)) else listOf(join(words.take(cut)), join(words.drop(cut)))
        }
    }

    private fun join(words: List<TextItem>) = TextItem(fixDigit(words.joinToString(" ") { it.text }),
        words.minOf { it.left }, words.minOf { it.top }, words.maxOf { it.right }, words.maxOf { it.bottom })

    fun fixDigit(s: String) = when (s) {
        "O", "o" -> "0"
        "l", "I", "|" -> "1"
        else -> s
    }

    /** Sayı beklenen ama boş görünen hücreler. Atlanan bir "0" ortalamayı bozar. */
    fun gaps(items: List<TextItem>): List<TextItem> {
        val out = ArrayList<TextItem>()
        val numbers = items.filter { number.matches(it.text) }
        fun sameLine(a: TextItem, b: TextItem) = abs(a.cy - b.cy) <= (b.bottom - b.top) * 0.6
        fun gap(x: Int, y: Int, halfWidth: Int, halfHeight: Int) {
            if (numbers.none { abs(it.cx - x) <= halfWidth && abs(it.cy - y) <= halfHeight })
                out += TextItem("", x - halfWidth, y - halfHeight, x + halfWidth, y + halfHeight)
        }

        val dates = items.filter { MatchParser.isDate(it.text) }
        val names = items.filter { letters.containsMatchIn(it.text) }
        val rows = dates.mapNotNull { d ->
            val h = d.bottom - d.top
            val near = names.filter { it.left > d.right && abs(it.cy - d.cy) <= h * 3 }
            val up = near.filter { it.cy < d.cy - h / 3 }.maxByOrNull { it.right - it.left }
            val down = near.filter { it.cy > d.cy + h / 3 }.maxByOrNull { it.right - it.left }
            if (up == null || down == null) null else Triple(up, down, h)
        }
        val scores = rows.flatMap { listOf(it.first, it.second) }
            .mapNotNull { n -> numbers.filter { it.left > n.right && sameLine(it, n) }.minByOrNull { it.left }?.cx }.sorted()
        if (scores.size >= 2) {
            val x = scores[scores.size / 2]
            for ((up, down, h) in rows) for (n in listOf(up, down)) if (n.right < x - h) gap(x, n.cy, h, (h * 0.9).toInt())
        }

        val goals = items.filter { goalsCell.matches(it.text) }
        val played = goals.mapNotNull { g ->
            val team = names.filter { it.cx < g.left && sameLine(it, g) }.maxByOrNull { it.right - it.left } ?: return@mapNotNull null
            Triple(g, team, numbers.filter { it.left > team.left && it.cx > team.cx && it.cx < g.left && sameLine(it, g) }.minByOrNull { it.left })
        }
        val columns = played.mapNotNull { it.third?.cx }.sorted()
        if (columns.isNotEmpty()) {
            val x = columns[columns.size / 2]
            for ((g, team, cell) in played) {
                val h = g.bottom - g.top
                if (cell == null || cell.cx > x + h) if (team.right < x - h) gap(x, g.cy, h, (h * 0.9).toInt())
            }
        }
        return out
    }

    /** "0000" → "0", "17171717" → "17"; tekrar düzgün değilse null. */
    fun repeatedUnit(text: String, times: Int): String? {
        val s = text.filterNot { it.isWhitespace() }.map { fixDigit(it.toString()) }.joinToString("").let { if (it.all { c -> c == '0' || c == 'O' || c == 'o' || c == 'Q' || c == 'D' }) "0".repeat(it.length) else it }
        if (s.isEmpty() || s.any { !it.isDigit() } || s.length % times != 0) return null
        val unit = s.take(s.length / times)
        return unit.takeIf { it.length <= 2 && it.repeat(times) == s }
    }
}
