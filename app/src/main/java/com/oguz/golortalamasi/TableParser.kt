package com.oguz.golortalamasi

import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

enum class TableKind(val title: String) { GENEL("Genel"), IC("İç saha"), DIS("Dış saha"), FORM("Form") }

data class TableRow(val team: String, val played: Int, val scored: Int, val conceded: Int)

/** [kind] null ise tablo okundu ama hangi sekmenin seçili olduğu anlaşılamadı. */
data class ParsedTable(val kind: TableKind?, val rows: List<TableRow>)

object Names {
    fun normalize(s: String): String =
        Normalizer.normalize(s.replace('ı', 'i').replace('İ', 'I'), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    /** Kısaltılmış ("FC Bhayangka…") ve bir iki harfi yanlış okunmuş adları da eşler. */
    fun same(a: String, b: String): Boolean {
        val x = normalize(a)
        val y = normalize(b)
        if (x.isEmpty() || y.isEmpty()) return false
        if (x == y) return true
        fun cut(s: String) = s.trimEnd().let { it.endsWith("…") || it.endsWith("..") }
        if (cut(a) && x.length >= 4 && y.startsWith(x)) return true
        if (cut(b) && y.length >= 4 && x.startsWith(y)) return true
        // Rakam farkı (II / 2, U19 / U21) başka takım demektir.
        if (x.filter(Char::isDigit) != y.filter(Char::isDigit)) return false
        // "A Takımı / B Takımı" ve "Barcelona B / W" gibi adlar karışmasın diye uçlar aynı olmalı.
        if (x.first() != y.first() || x.last() != y.last()) return false
        return distance(x, y) <= minOf(x.length, y.length) / 8
    }

    private fun distance(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length)
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            prev = cur
        }
        return prev[b.length]
    }
}

/** Puan durumu tablosu: takım, oynadığı maç, "attığı:yediği" aynı satırda. */
object TableParser {
    private val goals = Regex("""^(\d{1,3})\s*:\s*(\d{1,3})$""")
    private val number = Regex("""^\d{1,3}$""")
    private val letters = Regex("""\p{L}{2,}""")

    fun parse(items: List<TextItem>): ParsedTable? {
        val isForm = isFormSelector(items)
        class Raw(val team: String, val played: Int?, val scored: Int, val conceded: Int)
        val raw = items.mapNotNull { cell ->
            val m = goals.find(cell.text.trim()) ?: return@mapNotNull null
            val line = items.filter { it !== cell && abs(it.cy - cell.cy) <= (cell.bottom - cell.top) * 0.6 }
            val team = line.filter { it.cx < cell.left && letters.containsMatchIn(it.text) }
                .maxByOrNull { it.right - it.left } ?: return@mapNotNull null
            val played = line.filter { it.cx > team.cx && it.left > team.left && it.cx < cell.left && number.matches(it.text.trim()) }
                .minByOrNull { it.left }?.text?.trim()?.toInt()
            Raw(team.text.trim(), played, m.groupValues[1].toInt(), m.groupValues[2].toInt())
        }
        // Form tablosunda bütün takımların maç sayısı aynıdır; okunamayan hücre tamamlanabilir.
        val common = raw.mapNotNull { it.played }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        val rows = raw.mapNotNull { r ->
            val played = r.played ?: if (isForm) common else null
            if (played == null || played == 0) null else TableRow(r.team, played, r.scored, r.conceded)
        }
        if (rows.isEmpty()) return null
        return ParsedTable(if (isForm) TableKind.FORM else items.firstOrNull { it.selected && tabKind(it.text) != null }?.let { tabKind(it.text) }, rows)
    }

    fun tabKind(text: String): TableKind? = when (Names.normalize(text)) {
        "genel", "overall" -> TableKind.GENEL
        "ic saha", "lc saha", "1c saha", "home" -> TableKind.IC
        "dis saha", "dls saha", "d1s saha", "away" -> TableKind.DIS
        "form" -> TableKind.FORM
        else -> null
    }

    /** Yalnızca Form sekmesinde bulunan "5 10 15 20" satırı. */
    private fun isFormSelector(items: List<TextItem>) = items.filter { it.text.trim() == "10" }.any { ten ->
        val h = ten.bottom - ten.top
        listOf("15", "20").any { n -> items.any { it.text.trim() == n && it.left > ten.right && abs(it.cy - ten.cy) <= h / 2 } } &&
            items.none { goals.matches(it.text.trim()) && abs(it.cy - ten.cy) <= h }
    }
}

/** Maç sayfasının üstündeki "tarih saat" yazısının altında, iki yanda duran takım adları. */
object HeaderParser {
    private val dateTime = Regex("""^\d{1,2}[./]\d{1,2}[./]\d{4}\s+\d{1,2}[:.]\d{2}$""")
    private val letters = Regex("""\p{L}{2,}""")

    fun parse(items: List<TextItem>): Pair<String, String>? {
        val date = items.firstOrNull { dateTime.matches(it.text.trim()) } ?: return null
        val height = date.bottom - date.top
        val tabs = items.filter { it.text.trim() == "H2H" && it.top > date.bottom }.minOfOrNull { it.top }
            ?: (date.bottom + height * 12)
        val zone = items.filter { it.top > date.bottom && it.bottom < tabs && letters.containsMatchIn(it.text) }
        var best: Pair<TextItem, TextItem>? = null
        for (l in zone) for (r in zone) {
            if (l.cx >= date.left || r.cx <= date.right || abs(l.cy - r.cy) > height / 2) continue
            if (best == null || l.cy > best.first.cy) best = l to r
        }
        return best?.let { it.first.text.trim() to it.second.text.trim() }
    }
}
