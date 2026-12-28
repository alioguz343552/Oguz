package com.oguz.golortalamasi

import org.junit.Assert.*
import org.junit.Test

class ReportTest {
    private fun t(s: String, cx: Int, cy: Int, w: Int = s.length * 18, sel: Boolean = false) =
        TextItem(s, cx - w / 2, cy - 18, cx + w / 2, cy + 18, sel)

    private val header = listOf(t("28.12.2026 15:00", 491, 352), t("2-0", 491, 440), t("Bitti", 491, 525),
        t("Borneo", 210, 585), t("Madura United", 774, 585), t("KADROLAR", 365, 722), t("H2H", 572, 722), t("PUAN DURUMU", 815, 722))

    private fun row(y: Int, rank: Int, team: String, vararg cells: Pair<String, Int>) =
        listOf(t("$rank.", 94, y), TextItem(team, 236, y - 18, 236 + team.length * 18, y + 18)) + cells.map { t(it.first, it.second, y) }

    @Test fun readsHeaderAndFormTable() {
        val items = header + listOf(t("GENEL", 125, 877), t("DIŞ SAHA", 832, 877), t("5", 88, 1036), t("10", 196, 1036), t("15", 307, 1036), t("20", 417, 1036)) +
            row(1257, 1, "Dewa United", "5" to 588, "17:2" to 733, "13" to 878) + row(1376, 2, "Borneo", "9:1" to 733) +
            row(1495, 3, "FC Bhayangka...", "5" to 588, "6:1" to 733, "11" to 878)
        assertEquals("Borneo" to "Madura United", HeaderParser.parse(items))
        val p = TableParser.parse(items)!!
        assertEquals(TableKind.FORM, p.kind)
        assertEquals(TableRow("Dewa United", 5, 17, 2), p.rows[0])
        assertEquals("okunamayan maç sayısı tamamlanır", TableRow("Borneo", 5, 9, 1), p.rows[1])
    }

    @Test fun selectedTabAndWideTable() {
        val table = row(1257, 1, "Borneo", "8" to 520, "6" to 580, "1" to 640, "1" to 700, "20:6" to 780, "19" to 878)
        fun tabs(sel: Int) = listOf("GENEL", "İÇ SAHA", "DIŞ SAHA").mapIndexed { i, s -> t(s, 120 + i * 250, 877, sel = i == sel) }
        assertEquals(TableKind.IC, TableParser.parse(tabs(1) + table)!!.kind)
        assertEquals(TableKind.DIS, TableParser.parse(tabs(2) + table)!!.kind)
        assertNull(TableParser.parse(tabs(-1) + table)!!.kind)
        assertEquals(TableRow("Borneo", 8, 20, 6), TableParser.parse(tabs(0) + table)!!.rows[0])
    }

    @Test fun nameMatching() {
        assertTrue(Names.same("FC Bhayangka...", "FC Bhayangkara"))
        assertTrue(Names.same("Madura Unlted", "Madura United"))
        assertTrue(Names.same("Beşiktaş", "BESIKTAS"))
        assertFalse(Names.same("Persib", "Persija"))
        assertFalse(Names.same("Borneo U19", "Borneo U21"))
        assertFalse(Names.same("Milan", "Inter"))
        assertFalse(Names.same("A Takımı", "B Takımı"))
        assertFalse(Names.same("Barcelona B", "Barcelona W"))
    }

    @Test fun report() {
        val d = MatchData()
        assertNull(Reporter.build(d))
        d.teams = "Borneo" to "Madura United"
        assertNull(Reporter.build(d))
        d.add(TableKind.IC, listOf(TableRow("Borneo", 10, 20, 5)))
        d.add(TableKind.DIS, listOf(TableRow("Madura United", 10, 5, 20)))
        val r = Reporter.build(d)!!
        assertEquals(2.0, r.homeGoals, 1e-9); assertEquals(0.5, r.awayGoals, 1e-9)
        // Poisson(2.5): P(0..2) = 0.5438
        assertEquals(46, r.over25)
        // (1-e^-2)(1-e^-0.5) = 0.3402
        assertEquals(34, r.btts)
        assertEquals(100.0, (r.homeWin + r.draw + r.awayWin).toDouble(), 1.0)
        assertEquals(setOf("1-0", "2-0"), r.topScores.take(2).map { it.first }.toSet())
        assertEquals(listOf("Form", "Genel", "H2H son maçlar"), r.missing)
        d.add(TableKind.FORM, listOf(TableRow("Borneo", 5, 9, 1), TableRow("Madura Unit...", 5, 3, 8)))
        assertEquals("Form (son 5)", Reporter.build(d)!!.sources[1].title)
        d.add(TableKind.FORM, listOf(TableRow("Borneo", 10, 15, 5)))
        assertNull("5'lik satır 10'lukla karışmaz", d.row(TableKind.FORM, "Madura United"))
    }

    @Test fun headToHead() {
        val d = MatchData().apply {
            teams = "A Takımı" to "B Takımı"
            matches += Match(1, "A Takımı", "B Takımı", 2, 0); matches += Match(2, "B Takımı", "A Takımı", 1, 1); matches += Match(3, "B Takımı", "A Takımı", 3, 0)
        }
        assertEquals(HeadToHead(3, 1, 1, 1, 7 / 3.0), Reporter.build(d)!!.headToHead)
    }

    @Test fun statistics() {
        val items = listOf(t("1.85", 80, 100), t("Gol beklentisi (xG)", 491, 100), t("0.64", 900, 100),
            t("58%", 80, 200), t("Topla oynama", 491, 200), t("42%", 900, 200), t("Goller", 491, 300))
        assertEquals(listOf(StatLine("Gol beklentisi (xG)", "1.85", "0.64"), StatLine("Topla oynama", "58%", "42%")), StatisticsParser.parse(items, 982))
        assertTrue("puan durumu istatistik sanılmaz", StatisticsParser.parse(header + row(1257, 1, "Dewa United", "5" to 588, "17:2" to 733, "13" to 878), 982).isEmpty())
    }

    /** Gerçek görüntüden: "0" okunamamış, logo yazısı takım adına yapışmış. */
    @Test fun ocrRepairs() {
        fun w(s: String, l: Int, y: Int, r: Int) = TextItem(s, l, y - 15, r, y + 15)
        val lines = listOf(listOf(w("18.12.", 46, 622, 147)), listOf(w("Korofina", 286, 584, 442)), listOf(w("Stade", 283, 660, 400), w("Malien", 410, 660, 541)), listOf(w("4", 879, 660, 900)),
            listOf(w("13.12.", 47, 816, 147)), listOf(w("Stade", 283, 777, 400), w("Malien", 410, 777, 541)), listOf(w("2", 880, 780, 899)),
            listOf(w("AHD", 204, 852, 262), w("USFAS", 284, 852, 400), w("Bamako", 410, 852, 578)), listOf(w("1", 882, 851, 894)))
        val cells = OcrLayout.cells(lines)
        assertTrue(cells.any { it.text == "USFAS Bamako" })
        val gap = OcrLayout.gaps(cells).single()
        assertTrue(gap.cx in 875..905 && gap.cy == 584)
        val fixed = cells + TextItem("0", 880, 570, 900, 599)
        assertEquals(setOf(Match(20261218, "Korofina", "Stade Malien", 0, 4), Match(20261213, "Stade Malien", "USFAS Bamako", 2, 1)), MatchParser.parse(fixed, 20261228).rows.keys)
        assertEquals("0", OcrLayout.repeatedUnit("OO00", 4)); assertEquals("17", OcrLayout.repeatedUnit("1717 1717", 4)); assertNull(OcrLayout.repeatedUnit("----", 4))
    }

    @Test fun tabIsRememberedAfterScrolling() {
        val d = MatchData()
        val a = TableRow("Borneo", 8, 20, 6); val b = TableRow("Persib", 8, 12, 9)
        assertNull(d.resolveKind(ParsedTable(null, listOf(b)), false))
        assertEquals(TableKind.IC, d.resolveKind(ParsedTable(TableKind.IC, listOf(a)), true)); d.add(TableKind.IC, listOf(a))
        assertEquals(TableKind.IC, d.resolveKind(ParsedTable(null, listOf(b)), false))
        assertNull("düğmeler görünüyor ama seçili belli değil", d.resolveKind(ParsedTable(null, listOf(b)), true))
        assertNull("aynı takım farklı değerle: başka tablo", d.resolveKind(ParsedTable(null, listOf(a.copy(scored = 40))), false))
    }
}
