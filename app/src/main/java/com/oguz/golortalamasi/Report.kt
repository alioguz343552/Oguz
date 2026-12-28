package com.oguz.golortalamasi

import kotlin.math.exp

/** Bir kaynaktan iki takımın maç başı attığı ve yediği gol. */
data class SourceLine(
    val title: String, val weight: Double,
    val homeScored: Double, val homeConceded: Double, val homePlayed: Int,
    val awayScored: Double, val awayConceded: Double, val awayPlayed: Int
) {
    val homeGoals get() = (homeScored + awayConceded) / 2
    val awayGoals get() = (awayScored + homeConceded) / 2
}

data class HeadToHead(val count: Int, val homeWins: Int, val draws: Int, val awayWins: Int, val averageGoals: Double)

data class MatchReport(
    val home: String, val away: String, val sources: List<SourceLine>, val missing: List<String>,
    val homeGoals: Double, val awayGoals: Double,
    val homeWin: Int, val draw: Int, val awayWin: Int, val over15: Int, val over25: Int, val btts: Int,
    val topScores: List<Pair<String, Int>>, val headToHead: HeadToHead?, val comments: List<String>
)

/** Sekmelerden toplanan her şey. Android'e bağlı değildir. */
class MatchData {
    var teams: Pair<String, String>? = null
    val tables = HashMap<TableKind, LinkedHashMap<String, TableRow>>()
    val matches = LinkedHashSet<Match>()
    /** Bu maçın kendi istatistikleri; tahmine katılmaz, raporda ayrı gösterilir. */
    val statistics = LinkedHashMap<String, StatLine>()

    fun row(kind: TableKind, team: String): TableRow? =
        tables[kind]?.values?.let { rows -> rows.find { Names.normalize(it.team) == Names.normalize(team) } ?: rows.find { Names.same(it.team, team) } }

    /** Son görülen sekme. Liste aşağı kayınca sekme düğmeleri ekrandan çıkar ama tablo aynıdır. */
    private var lastKind: TableKind? = null

    /** Tablonun sekmesi; bilinemiyorsa null. [tabsVisible]: sekme düğmelerinden en az biri ekranda. */
    fun resolveKind(table: ParsedTable, tabsVisible: Boolean): TableKind? {
        if (table.kind != null) return table.kind.also { lastKind = it }
        val last = lastKind ?: return null
        if (tabsVisible) return null
        val known = tables[last]?.values.orEmpty()
        val conflict = table.rows.any { r -> known.any { Names.same(it.team, r.team) && it != r.copy(team = it.team) } }
        return if (conflict) null else last
    }

    fun chooseKind(kind: TableKind, rows: List<TableRow>) { lastKind = kind; add(kind, rows) }

    fun add(kind: TableKind, rows: List<TableRow>) {
        val table = tables.getOrPut(kind) { LinkedHashMap() }
        // Form'da 5'ten 10'a geçilince eski satırlar başka maç sayısına aittir.
        if (kind == TableKind.FORM && table.values.any { it.played != rows[0].played }) table.clear()
        for (r in rows) {
            val key = table.keys.find { Names.same(it, r.team) } ?: r.team
            table[key] = r
        }
    }

    fun clear() { teams = null; lastKind = null; tables.clear(); matches.clear(); statistics.clear() }
}

object Reporter {
    private const val MAX = 10

    fun build(data: MatchData): MatchReport? {
        val (home, away) = data.teams ?: return null
        val sources = ArrayList<SourceLine>()
        val missing = ArrayList<String>()

        fun table(title: String, weight: Double, homeKind: TableKind, awayKind: TableKind) {
            val h = data.row(homeKind, home)
            val a = data.row(awayKind, away)
            if (h == null || a == null) { missing += title; return }
            sources += SourceLine(
                if (homeKind == TableKind.FORM) "Form (son ${h.played})" else title, weight,
                h.scored / h.played.toDouble(), h.conceded / h.played.toDouble(), h.played,
                a.scored / a.played.toDouble(), a.conceded / a.played.toDouble(), a.played)
        }
        // Evin iç saha, deplasmanın dış saha performansı bu maça en yakın veridir.
        table("İç / dış saha", 0.40, TableKind.IC, TableKind.DIS)
        table("Form", 0.25, TableKind.FORM, TableKind.FORM)
        table("Genel", 0.20, TableKind.GENEL, TableKind.GENEL)

        val named = data.matches.map { it.copy(home = canon(it.home, home, away), away = canon(it.away, home, away)) }
        val hs = Stats.forTeam(home, named, 5)
        val aw = Stats.forTeam(away, named, 5)
        if (hs != null && aw != null && hs.count >= 3 && aw.count >= 3)
            sources += SourceLine("Son maçlar (H2H)", 0.15, hs.scored, hs.conceded, hs.count, aw.scored, aw.conceded, aw.count)
        else missing += "H2H son maçlar"
        if (sources.isEmpty()) return null

        val total = sources.sumOf { it.weight }
        val lh = sources.sumOf { it.homeGoals * it.weight } / total
        val la = sources.sumOf { it.awayGoals * it.weight } / total
        val ph = poisson(lh)
        val pa = poisson(la)
        fun chance(test: (Int, Int) -> Boolean): Double {
            var sum = 0.0
            for (i in 0..MAX) for (j in 0..MAX) if (test(i, j)) sum += ph[i] * pa[j]
            return sum
        }
        val all = chance { _, _ -> true }
        fun percent(test: (Int, Int) -> Boolean) = Math.round(chance(test) / all * 100).toInt()
        val scores = (0..MAX).flatMap { i -> (0..MAX).map { j -> "$i-$j" to ph[i] * pa[j] / all } }
            .sortedByDescending { it.second }.take(3).map { it.first to Math.round(it.second * 100).toInt() }

        val mutual = named.filter { setOf(it.home, it.away) == setOf(home, away) }
        val h2h = if (mutual.isEmpty()) null else HeadToHead(
            mutual.size,
            mutual.count { (it.home == home && it.homeGoals > it.awayGoals) || (it.away == home && it.awayGoals > it.homeGoals) },
            mutual.count { it.homeGoals == it.awayGoals },
            mutual.count { (it.home == away && it.homeGoals > it.awayGoals) || (it.away == away && it.awayGoals > it.homeGoals) },
            mutual.sumOf { it.homeGoals + it.awayGoals } / mutual.size.toDouble())

        val win = percent { i, j -> i > j }
        val lose = percent { i, j -> i < j }
        val over25 = percent { i, j -> i + j >= 3 }
        val btts = percent { i, j -> i > 0 && j > 0 }
        return MatchReport(home, away, sources, missing, lh, la, win, percent { i, j -> i == j }, lose,
            percent { i, j -> i + j >= 2 }, over25, btts, scores, h2h,
            comments(home, away, sources, win, lose, over25, btts))
    }

    private fun comments(home: String, away: String, sources: List<SourceLine>, win: Int, lose: Int, over25: Int, btts: Int): List<String> {
        val out = ArrayList<String>()
        out += when {
            win - lose >= 25 -> "$home belirgin favori."
            lose - win >= 25 -> "$away belirgin favori."
            win - lose >= 10 -> "$home hafif önde."
            lose - win >= 10 -> "$away hafif önde."
            else -> "Dengeli bir maç görünüyor."
        }
        out += when {
            over25 >= 60 -> "Veriler gollü bir maça işaret ediyor."
            over25 <= 40 -> "Veriler az gollü bir maça işaret ediyor."
            else -> "2.5 gol sınırı ortada, net bir eğilim yok."
        }
        if (btts >= 60) out += "İki takımın da gol bulması olası."
        if (btts <= 40) out += "Takımlardan birinin gol atamaması olası."
        val form = sources.find { it.title.startsWith("Form") }
        val general = sources.find { it.title == "Genel" }
        if (form != null && general != null) {
            fun trend(team: String, now: Double, usual: Double) {
                if (now - usual >= 0.5) out += "$team son maçlarda normalinden çok atıyor."
                if (usual - now >= 0.5) out += "$team son maçlarda normalinden az atıyor."
            }
            trend(home, form.homeScored, general.homeScored)
            trend(away, form.awayScored, general.awayScored)
        }
        return out
    }

    private fun canon(name: String, home: String, away: String) = when {
        Names.same(name, home) -> home
        Names.same(name, away) -> away
        else -> name
    }

    private fun poisson(rate: Double): DoubleArray {
        val p = DoubleArray(MAX + 1)
        p[0] = exp(-rate)
        for (i in 1..MAX) p[i] = p[i - 1] * rate / i
        return p
    }
}
