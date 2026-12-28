package com.oguz.golortalamasi

import org.junit.Assert.*
import org.junit.Test

class ParserTest {
    private val today = 20261228

    private fun row(y: Int, date: String, home: String, away: String, h: String, a: String, dateDy: Int = 27) = listOf(
        TextItem(date, 30, y + dateDy, 160, y + dateDy + 40), TextItem("SL", 180, y + 27, 220, y + 67),
        TextItem(home, 300, y, 300 + home.length * 20, y + 44), TextItem(away, 300, y + 54, 300 + away.length * 20, y + 98),
        TextItem(h, 900, y, 925, y + 44), TextItem(a, 900, y + 54, 925, y + 98), TextItem("G", 1000, y + 27, 1030, y + 67))

    private fun parse(vararg rows: List<TextItem>) = MatchParser.parse(rows.toList().flatten(), today)

    @Test fun readsRowsAndHeading() {
        val r = parse(listOf(TextItem("Son maçlar: Galatasaray", 30, 0, 600, 40)),
            row(100, "20.12.26", "Galatasaray", "Rizespor", "3", "1"),
            row(250, "14.12.26", "Konyaspor", "Galatasaray", "0", "2"))
        assertEquals(listOf("Galatasaray"), r.headingTeams)
        assertEquals(listOf(Match(20261220, "Galatasaray", "Rizespor", 3, 1), Match(20261214, "Konyaspor", "Galatasaray", 0, 2)), r.matches)
    }

    @Test fun dateAlignedWithHomeLine() =
        assertEquals(1, parse(row(100, "20.12.26", "Galatasaray", "Rizespor", "3", "1", 0)).matches.size)

    @Test fun halfVisibleRowIsSkippedNotMisread() {
        val cut = row(0, "21.12.26", "Fenerbahçe", "Samsunspor", "9", "8").filter { it.top >= 50 }
        assertEquals(listOf(Match(20261214, "Konyaspor", "Galatasaray", 0, 2)),
            parse(cut, row(150, "14.12.26", "Konyaspor", "Galatasaray", "0", "2")).matches)
    }

    @Test fun unplayedMatchIsSkipped() =
        assertTrue(parse(row(0, "30.12.26", "Fenerbahçe", "Samsunspor", "-", "-")).matches.isEmpty())

    @Test fun extraScoreColumnDoesNotDuplicate() {
        val extra = listOf(TextItem("1", 960, 100, 985, 144), TextItem("1", 960, 154, 985, 198))
        assertEquals(listOf(Match(20261214, "Bir Takım", "İki Takım", 2, 1)),
            parse(row(100, "14.12.26", "Bir Takım", "İki Takım", "2", "1"), extra).matches)
    }

    @Test fun yearlessDateIsNeverInFuture() {
        assertEquals(20251229, parse(row(0, "29.12.", "Aaa", "Bbb", "1", "1")).matches[0].day)
        assertEquals(20261227, parse(row(0, "27.12.", "Aaa", "Bbb", "1", "1")).matches[0].day)
    }

    @Test fun stats() {
        val ms = listOf(Match(3, "A", "X", 3, 1), Match(2, "Y", "A", 0, 1), Match(1, "A", "Z", 5, 5), Match(3, "B", "Q", 2, 0))
        val a = Stats.forTeam("A", ms, 2)!!
        assertEquals(2.0, a.scored, 1e-9); assertEquals(0.5, a.conceded, 1e-9)
        assertEquals(50, a.over25); assertEquals(50, a.btts); assertEquals(3, Stats.forTeam("A", ms, 0)!!.count)
        val e = Stats.expected(a, Stats.forTeam("B", ms, 5)!!)
        assertEquals(1.0, e.first, 1e-9); assertEquals(1.25, e.second, 1e-9)
        assertEquals("A", Stats.mainTeams(ms, emptyList())[0])
        assertEquals("B", Stats.mainTeams(ms, listOf("b"))[0])
    }

    @Test fun collectorAcceptsOnlyRowsStableAcrossTwoReads() {
        val real = Match(5, "A", "B", 1, 0); val garbled = Match(5, "A", "B", 1, 4); val c = MatchCollector()
        assertFalse(c.offer(mapOf(garbled to 300)))
        assertFalse(c.offer(mapOf(real to 200)))
        assertTrue(c.matches.isEmpty())
        assertFalse(c.offer(mapOf(real to 150)))
        assertTrue(c.matches.isEmpty())
        assertTrue(c.offer(mapOf(real to 150)))
        assertEquals(setOf(real), c.matches)
    }

    @Test fun collectorReplacesConflictingMatchOnSameDay() {
        val wrong = Match(5, "A", "X", 9, 9); val real = Match(5, "A", "B", 1, 0); val c = MatchCollector()
        repeat(2) { c.offer(mapOf(wrong to 1)) }
        repeat(2) { c.offer(mapOf(real to 1)) }
        assertEquals(setOf(real), c.matches)
    }
}
