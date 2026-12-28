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

    @Test fun evenlySpacedRowsUseCenteredDate() {
        fun compact(y: Int, date: String, h: String, a: String, hg: String, ag: String) = listOf(
            TextItem(date, 30, y + 30, 160, y + 70), TextItem(h, 300, y, 500, y + 40), TextItem(a, 300, y + 60, 500, y + 100),
            TextItem(hg, 900, y, 925, y + 40), TextItem(ag, 900, y + 60, 925, y + 100))
        val r = parse(compact(0, "20.12.26", "Aaa", "Bbb", "3", "1"), compact(120, "14.12.26", "Ccc", "Aaa", "0", "2"),
            compact(240, "07.12.26", "Aaa", "Ddd", "4", "5"))
        assertEquals(setOf(Match(20261220, "Aaa", "Bbb", 3, 1), Match(20261214, "Ccc", "Aaa", 0, 2), Match(20261207, "Aaa", "Ddd", 4, 5)), r.rows.keys)
    }

    @Test fun inlineAndMergedRows() {
        val inline = listOf(TextItem("20.12.", 0, 0, 90, 40), TextItem("Aaa", 100, 0, 200, 40), TextItem("2 - 1", 300, 0, 380, 40), TextItem("Bbb", 400, 0, 500, 40))
        assertEquals(listOf(Match(20261220, "Aaa", "Bbb", 2, 1)), parse(inline).matches)
        val merged = listOf(TextItem("14.12.26, SL, Konyaspor, Galatasaray, 0, 2, G", 0, 0, 900, 100))
        assertEquals(listOf(Match(20261214, "Konyaspor", "Galatasaray", 0, 2)), parse(merged).matches)
        assertTrue(parse(listOf(TextItem("14.12.26, Süper Lig, Konyaspor, Galatasaray, 0, 2", 0, 0, 900, 100))).matches.isEmpty())
    }

    /** Gerçek Flashscore H2H ekranının ölçüleri; ad kutuları skora taşsa da okunmalı. */
    @Test fun realFlashscoreLayout() {
        fun r(y: Int, d: String, h: String, a: String, hg: String, ag: String, res: String) = listOf(
            TextItem(d, 39, y - 18, 180, y + 18), TextItem(h, 170, y - 56, 805, y - 12), TextItem(a, 170, y + 14, 805, y + 58),
            TextItem(hg, 798, y - 52, 820, y - 14), TextItem(ag, 798, y + 14, 820, y + 52), TextItem(res, 895, y - 16, 918, y + 16))
        val p = parse(listOf(TextItem("0-1", 434, 212, 548, 260), TextItem("2. yarı - 64:27", 389, 280, 592, 312)),
            r(566, "18.12.", "Korofina", "Stade Malien", "0", "4", "G"), r(743, "13.12.", "Stade Malien", "USFAS Bamako", "2", "1", "G"),
            r(919, "05.12.", "Stade Malien", "Djoliba", "3", "1", "G"), r(1095, "28.11.", "CS Bamako", "Stade Malien", "1", "1", "B"),
            r(1272, "22.11.", "Stade Malien", "Binga", "1", "1", "B"), listOf(TextItem("Son karşılaşmaları: AS Kayes", 48, 1550, 706, 1600)))
        assertEquals(listOf("AS Kayes"), p.headingTeams)
        val s = Stats.forTeam("Stade Malien", p.matches, 5)!!
        assertEquals(5, s.count); assertEquals(2.2, s.scored, 1e-9); assertEquals(0.8, s.conceded, 1e-9)
    }
}
