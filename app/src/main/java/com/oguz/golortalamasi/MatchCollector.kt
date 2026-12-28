package com.oguz.golortalamasi

/**
 * Kaydırma boyunca okunan maçları biriktirir. Liste hareket ederken düğüm konumları
 * birbirini tutmayabilir; bu yüzden bir satır ancak art arda iki okumada aynı yerde
 * ve aynı içerikte görülürse kabul edilir.
 */
class MatchCollector(val matches: MutableSet<Match> = LinkedHashSet()) {
    private var previous: Map<Match, Int> = emptyMap()
    var changed = false
        private set

    /**
     * Son iki okuma aynıysa true döner; false ise kısa süre sonra yeniden okunmalıdır.
     * [snapshot]: okuma tek bir ekran görüntüsünden geldi, satır konumları tutarlı demektir.
     */
    fun offer(rows: Map<Match, Int>, snapshot: Boolean = false): Boolean {
        changed = false
        for ((match, y) in rows) if ((previous[match] == y || (snapshot && match in previous)) && match !in matches) {
            // Bir takım aynı gün iki maç yapmaz: çelişkide son doğrulanan okuma geçerli.
            matches.removeAll { it.day == match.day && sharesTeam(it, match) }
            matches += match
            changed = true
        }
        return (rows == previous).also { previous = rows }
    }

    fun clear() { matches.clear(); previous = emptyMap() }

    private fun sharesTeam(a: Match, b: Match) =
        a.home == b.home || a.home == b.away || a.away == b.home || a.away == b.away
}
