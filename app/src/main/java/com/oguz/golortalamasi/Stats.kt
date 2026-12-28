package com.oguz.golortalamasi

data class TeamStats(
    val team: String, val count: Int, val scored: Double, val conceded: Double,
    val over15: Int, val over25: Int, val btts: Int, val firstDay: Int, val lastDay: Int
) {
    val total get() = scored + conceded
}

object Stats {
    /** [limit] 0 ise bütün maçlar, değilse en yeni [limit] maç kullanılır. */
    fun forTeam(team: String, matches: Collection<Match>, limit: Int): TeamStats? {
        val own = matches.filter { it.home == team || it.away == team }.sortedByDescending { it.day }
            .let { if (limit > 0) it.take(limit) else it }
        if (own.isEmpty()) return null
        fun percent(test: (Match) -> Boolean) = Math.round(own.count(test) * 100.0 / own.size).toInt()
        return TeamStats(
            team, own.size,
            own.sumOf { if (it.home == team) it.homeGoals else it.awayGoals } / own.size.toDouble(),
            own.sumOf { if (it.home == team) it.awayGoals else it.homeGoals } / own.size.toDouble(),
            percent { it.homeGoals + it.awayGoals >= 2 },
            percent { it.homeGoals + it.awayGoals >= 3 },
            percent { it.homeGoals > 0 && it.awayGoals > 0 },
            own.last().day, own.first().day
        )
    }

    /** Takımın attığı ile rakibin yediği ortalamanın ortası. */
    fun expected(a: TeamStats, b: TeamStats): Pair<Double, Double> =
        (a.scored + b.conceded) / 2 to (b.scored + a.conceded) / 2

    /** Önce başlıklardaki takımlar; başlık yoksa listede en sık geçenler. */
    fun mainTeams(matches: Collection<Match>, headingTeams: Collection<String>): List<String> {
        val counts = LinkedHashMap<String, Int>()
        matches.forEach { m -> listOf(m.home, m.away).forEach { counts[it] = (counts[it] ?: 0) + 1 } }
        val fromHeadings = headingTeams.mapNotNull { h -> counts.keys.find { it.equals(h, ignoreCase = true) } }
        val byCount = counts.entries.sortedByDescending { it.value }.map { it.key }
        return (fromHeadings + byCount).distinct()
    }
}
