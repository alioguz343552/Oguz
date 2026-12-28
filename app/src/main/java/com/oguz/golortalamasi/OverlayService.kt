package com.oguz.golortalamasi

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

/** Flashscore öndeyken GOL düğmesini gösterir; panel açıkken gezilen sekmelerdeki verileri toplar. */
class OverlayService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private val density by lazy { resources.displayMetrics.density }
    private val wm by lazy { getSystemService(WINDOW_SERVICE) as WindowManager }

    private var bubble: View? = null
    private var panel: LinearLayout? = null
    private var bubbleX = -1
    private var bubbleY = -1
    private var panelAtTop = false

    private enum class Tab(val title: String) { COLLECT("Topla"), MATCHES("Maçlar"), REPORT("Rapor"), MANUAL("Elle") }

    private val data = MatchData()
    private val collector = MatchCollector(data.matches)
    private val scanned get() = data.matches
    /** Bir okumada görülen, ikinci okumada doğrulanınca kabul edilecek değerler. */
    private var pendingHeader: Pair<String, String>? = null
    private var pendingRows: Set<Pair<TableKind?, TableRow>> = emptySet()
    private var pendingStats: Set<StatLine> = emptySet()
    /** Hangi sekme olduğu anlaşılamayan tablo; kullanıcıya sorulur. */
    private var unknownTable: List<TableRow>? = null

    private val reader = ScreenReader()
    /** Flashscore yazıları kendisi veriyorsa ekran görüntüsüne gerek kalmaz. */
    private var treeWorks = false
    private var shotRunning = false
    private val headings = LinkedHashSet<String>()
    /** Kullanıcının dokunarak seçtiği takımlar; null ise otomatik. */
    private val picked = arrayOfNulls<String>(2)
    private var limit = 5
    private var tab = Tab.COLLECT
    private val manualMatches = ArrayList<Match>()
    private val manualGoals = intArrayOf(0, 0)

    private var status = ""
    private var statusView: TextView? = null
    private var tickPending = false
    private val tick = Runnable { tickPending = false; update() }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.packageName == packageName && event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        // Kaydırma sürerken de okunsun diye bekleyen iş ertelenmez.
        scheduleTick(200)
    }

    private fun scheduleTick(delay: Long) {
        if (tickPending) return
        tickPending = true
        handler.postDelayed(tick, delay)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        remove(bubble); remove(panel)
        reader.close()
        super.onDestroy()
    }

    private fun update() {
        val root = targetRoot()
        if (root == null) {
            remove(bubble); bubble = null
            remove(panel); panel = null
            return
        }
        if (panel == null) {
            if (bubble == null) showBubble()
        } else if (tab == Tab.COLLECT || tab == Tab.MATCHES) scan(root)
    }

    /** Öndeki uygulama hedefse kök düğümü. Kendi pencerelerimiz ve klavye uygulama penceresi sayılmaz. */
    private fun targetRoot(): AccessibilityNodeInfo? {
        val apps = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        val front = apps.firstOrNull { it.isFocused } ?: apps.maxByOrNull { it.layer } ?: return null
        val root = front.root ?: return null
        val pkg = root.packageName?.toString().orEmpty().lowercase(Locale.ROOT)
        val flashscore = "flashscore" in pkg || pkg.startsWith("eu.livesport")
        return root.takeIf { flashscore || (Prefs.allApps(this) && pkg != packageName) }
    }

    private fun scan(root: AccessibilityNodeInfo) {
        val items = ArrayList<TextItem>()
        collect(root, items, 0)
        val table = TableParser.parse(items)
        if (table != null || MatchParser.parse(items, today()).rows.isNotEmpty()) treeWorks = true
        val needsColor = table != null && table.kind == null
        if (treeWorks && !needsColor) {
            if (!ingest(items, false)) scheduleTick(250)
            return
        }
        if (Build.VERSION.SDK_INT < 30) {
            ingest(items, false)
            return
        }
        capture { bitmap, error ->
            if (panel == null) return@capture
            if (bitmap == null) {
                setStatus(error ?: "Ekran görüntüsü alınamadı.")
                ingest(items, false)
                scheduleTick(3000)
            } else if (needsColor) {
                if (!ingest(ScreenReader.markSelected(items, bitmap), false)) scheduleTick(SHOT_INTERVAL)
            } else reader.read(bitmap) { read ->
                if (panel != null) {
                    if (read == null) setStatus("Görüntüdeki yazılar okunamadı.")
                    else ingest(outsidePanel(read), true)
                    // Flashscore kaydırmayı bildirmeyebilir; panel açıkken düzenli bakılır.
                    scheduleTick(SHOT_INTERVAL)
                }
            }
        }
    }

    @SuppressLint("NewApi")
    private fun capture(done: (Bitmap?, String?) -> Unit) {
        if (shotRunning) return
        shotRunning = true
        takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
            override fun onSuccess(result: ScreenshotResult) {
                shotRunning = false
                val bitmap = result.hardwareBuffer.use { buffer ->
                    Bitmap.wrapHardwareBuffer(buffer, result.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                }
                done(bitmap, null)
            }

            override fun onFailure(code: Int) {
                shotRunning = false
                if (code == ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT) scheduleTick(SHOT_INTERVAL)
                else done(null, "Ekran görüntüsü alınamadı (kod $code). Servisi kapatıp yeniden aç.")
            }
        })
    }

    /** Kendi panelimizin yazıları Flashscore verisi sanılmasın. */
    private fun outsidePanel(items: List<TextItem>): List<TextItem> {
        val p = panel ?: return items
        val at = IntArray(2).also(p::getLocationOnScreen)
        return items.filter { it.bottom <= at[1] || it.top >= at[1] + p.height }
    }

    private fun today(): Int {
        val c = Calendar.getInstance()
        return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH)
    }

    /** Okunan ekranı veriye işler. Son iki okuma aynıysa true döner. */
    private fun ingest(items: List<TextItem>, snapshot: Boolean): Boolean {
        var changed = false
        var settled = true

        val header = HeaderParser.parse(items)
        if (header != null) {
            val before = pendingHeader
            val confirmed = before != null && Names.same(before.first, header.first) && Names.same(before.second, header.second)
            val current = data.teams
            if (!confirmed) settled = false
            else if (current == null || !Names.same(current.first, header.first) || !Names.same(current.second, header.second)) {
                // Başka maç açıldı: eski maçın verisi karışmasın. Takım henüz bilinmiyorsa toplananlar kalır.
                if (current != null) clearCollected()
                data.teams = header
                changed = true
            }
            pendingHeader = header
        }

        val parsed = MatchParser.parse(items, today())
        val rows = parsed.rows.mapKeys { (m, _) -> m.copy(home = canonical(m.home), away = canonical(m.away)) }
        if (!collector.offer(rows, snapshot)) settled = false
        if (collector.changed) changed = true
        if (headings.addAll(parsed.headingTeams.map(::canonical))) changed = true

        val table = TableParser.parse(items)
        val kind = table?.let { t -> data.resolveKind(t, items.any { TableParser.tabKind(it.text) != null }) }
        val seen = table?.rows?.map { kind to it }?.toSet().orEmpty()
        val sure = seen.filter { it in pendingRows }.map { it.second }
        if (seen != pendingRows) settled = false
        pendingRows = seen
        if (sure.isNotEmpty() && kind != null) {
            val before = data.tables[kind]?.toMap()
            data.add(kind, sure)
            if (before != data.tables[kind]) changed = true
        }
        val unknown = if (kind == null && sure.isNotEmpty()) sure else null
        if ((unknown == null) != (unknownTable == null)) changed = true
        unknownTable = unknown

        val stats = StatisticsParser.parse(items, resources.displayMetrics.widthPixels).toSet()
        if (stats != pendingStats) settled = false
        for (s in stats) if (s in pendingStats && data.statistics.put(s.name, s) != s) changed = true
        pendingStats = stats

        val source = if (snapshot) "görüntüden" else "ekrandan"
        setStatus("${items.size} yazı $source okundu · ${parsed.dateCount} maç tarihi · ${seen.size} tablo satırı")
        if (changed) render()
        return settled
    }

    private fun setStatus(s: String) {
        if (s == status) return
        status = s
        statusView?.text = s
    }

    /** Aynı takımın farklı okunmuş yazılışlarını tek ada indirir. */
    private fun canonical(name: String): String {
        val teams = data.teams
        val known = listOfNotNull(teams?.first, teams?.second) + headings + scanned.flatMap { listOf(it.home, it.away) }
        return known.firstOrNull { Names.normalize(it) == Names.normalize(name) } ?: known.firstOrNull { Names.same(it, name) } ?: name
    }

    private fun collect(node: AccessibilityNodeInfo, out: MutableList<TextItem>, depth: Int) {
        if (depth > 60) return
        val text = node.text?.takeIf { it.isNotBlank() } ?: node.contentDescription
        // refresh(): önbellekteki eski konum yerine güncel olanı alır.
        if (!text.isNullOrBlank() && node.refresh() && node.isVisibleToUser) {
            val r = Rect().also(node::getBoundsInScreen)
            out += TextItem(text.toString(), r.left, r.top, r.right, r.bottom, node.isSelected || node.isChecked)
        }
        for (i in 0 until node.childCount) node.getChild(i)?.let { collect(it, out, depth + 1) }
    }

    /** Ekranın metin yapısını kullanıcının seçtiği uygulamayla paylaşır; kendiliğinden bir yere gitmez. */
    private fun shareDiagnostics() {
        val root = targetRoot() ?: return
        val sb = StringBuilder("Gol Ortalaması 1.2 · Android ${Build.VERSION.SDK_INT} · ${root.packageName} · yoğunluk $density · $status\n")
        dump(root, sb, 0)
        share(sb.toString().take(90_000), "Tanı bilgisini paylaş")
    }

    private fun share(text: String, title: String) {
        (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(title, text))
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun dump(node: AccessibilityNodeInfo, sb: StringBuilder, depth: Int) {
        if (depth > 60) return
        val r = Rect().also(node::getBoundsInScreen)
        sb.append(" ".repeat(depth)).append(node.className?.toString()?.substringAfterLast('.') ?: "?")
            .append(" [${r.left},${r.top},${r.right},${r.bottom}]")
        if (!node.isVisibleToUser) sb.append(" gizli")
        node.text?.let { sb.append(" t=\"$it\"") }
        node.contentDescription?.let { sb.append(" d=\"$it\"") }
        sb.append('\n')
        for (i in 0 until node.childCount) node.getChild(i)?.let { dump(it, sb, depth + 1) }
    }

    // --- Pencereler ---

    private fun params(w: Int, h: Int) = LayoutParams(
        w, h, LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT)

    private fun remove(v: View?) { if (v != null) wm.removeViewImmediate(v) }

    @SuppressLint("ClickableViewAccessibility")
    private fun showBubble() {
        val size = dp(56)
        val metrics = resources.displayMetrics
        val lp = params(size, size).apply {
            gravity = Gravity.TOP or Gravity.START
            x = if (bubbleX >= 0) bubbleX.coerceAtMost(metrics.widthPixels - size) else metrics.widthPixels - size - dp(8)
            y = if (bubbleY >= 0) bubbleY.coerceAtMost(metrics.heightPixels - size) else metrics.heightPixels * 3 / 5
        }
        val v = label("GOL", 15f, DARK, true).apply {
            gravity = Gravity.CENTER
            background = shape(GREEN, 28)
            contentDescription = "Gol ortalaması panelini aç"
        }
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var dragging = false
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        v.setOnClickListener { openPanel() }
        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startX = lp.x; startY = lp.y; dragging = false }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (abs(dx) > slop || abs(dy) > slop) dragging = true
                    if (dragging) {
                        lp.x = (startX + dx.toInt()).coerceIn(0, metrics.widthPixels - size)
                        lp.y = (startY + dy.toInt()).coerceIn(0, metrics.heightPixels - size)
                        bubbleX = lp.x; bubbleY = lp.y
                        wm.updateViewLayout(v, lp)
                    }
                }
                MotionEvent.ACTION_UP -> if (!dragging) v.performClick()
            }
            true
        }
        wm.addView(v, lp)
        bubble = v
    }

    private fun openPanel() {
        remove(bubble); bubble = null
        val p = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(12))
            background = shape(PANEL, 18)
        }
        panel = p
        render()
        wm.addView(p, panelParams())
        update()
    }

    private fun panelParams() = params(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
        gravity = if (panelAtTop) Gravity.TOP else Gravity.BOTTOM
        y = dp(if (panelAtTop) 32 else 8)
        horizontalMargin = 0.02f
    }

    private fun closePanel() {
        remove(panel); panel = null
        update()
    }

    private fun clearCollected() {
        data.clear(); collector.clear(); headings.clear(); picked.fill(null)
        pendingHeader = null; pendingRows = emptySet(); pendingStats = emptySet(); unknownTable = null
    }

    private fun clear() {
        clearCollected()
        manualMatches.clear(); manualGoals.fill(0)
    }

    // --- Panel içeriği ---

    private fun render() {
        val p = panel ?: return
        p.removeAllViews()
        statusView = null
        row(p).apply {
            for (t in Tab.entries) addView(chip(t.title, tab == t) { tab = t; render(); update() })
            addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
            addView(chip("↕", false) { panelAtTop = !panelAtTop; wm.updateViewLayout(p, panelParams()) }
                .apply { contentDescription = "Paneli yukarı veya aşağı taşı" })
            addView(chip("✕", false) { closePanel() }.apply { contentDescription = "Kapat" })
        }
        when (tab) {
            Tab.COLLECT -> renderCollect(p)
            Tab.MATCHES -> renderScan(p)
            Tab.REPORT -> renderReport(p)
            Tab.MANUAL -> renderManual(p)
        }
    }

    private fun renderCollect(p: LinearLayout) {
        val teams = data.teams
        p.addView(label(teams?.let { "${it.first} – ${it.second}" } ?: "Maç sayfasını en üste kaydır (takım adları görünsün)",
            15f, if (teams == null) MUTED else Color.WHITE, true))
        val unknown = unknownTable
        if (unknown != null) {
            p.addView(label("Bu hangi tablo?", 13f, GREEN))
            row(p).apply {
                for (k in listOf(TableKind.GENEL, TableKind.IC, TableKind.DIS)) addView(chip(k.title, true) {
                    data.chooseKind(k, unknown)
                    unknownTable = null
                    render()
                })
            }
        }
        fun mark(title: String, found: List<Boolean>) = when {
            found.all { it } -> "✓ $title"
            found.any { it } -> "◐ $title"
            else -> "○ $title"
        }
        fun has(kind: TableKind, vararg names: String?) = names.map { it != null && data.row(kind, it) != null }
        val h = teams?.first
        val a = teams?.second
        fun played(name: String?) = name != null && (Stats.forTeam(name, scanned, 5)?.count ?: 0) >= 3
        p.addView(label(listOf(
            mark("Genel", has(TableKind.GENEL, h, a)), mark("İç saha", has(TableKind.IC, h)), mark("Dış saha", has(TableKind.DIS, a))
        ).joinToString("    "), 14f, Color.WHITE).apply { setPadding(0, dp(4), 0, dp(4)) })
        p.addView(label(listOf(
            mark("Form", has(TableKind.FORM, h, a)), mark("H2H", listOf(played(h), played(a))), mark("İstatistik", listOf(data.statistics.isNotEmpty()))
        ).joinToString("    "), 14f, Color.WHITE))
        if (teams != null) p.addView(label("Her sekmede 2-3 sn dur. ◐ : diğer takıma kaydır.", 12f, MUTED))
        row(p).apply {
            statusView = label(status, 11f, MUTED)
            addView(statusView, LinearLayout.LayoutParams(0, -2, 1f))
            addView(chip("Tanı", false) { shareDiagnostics() })
            addView(chip("Sıfırla", false) { clear(); render(); update() })
        }
    }

    private fun renderReport(p: LinearLayout) {
        val r = Reporter.build(data)
        if (r == null && data.statistics.isEmpty()) {
            p.addView(label("Rapor için henüz yeterli veri yok. \"Topla\" açıkken PUAN DURUMU ve H2H sekmelerini gez.", 14f, MUTED))
            return
        }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (r != null) reportBody(box, r)
        if (data.statistics.isNotEmpty()) {
            box.addView(label("Bu maçın istatistikleri", 14f, GREEN, true).apply { setPadding(0, dp(8), 0, 0) })
            for (s in data.statistics.values) box.addView(label("${s.home}   ${s.name}   ${s.away}", 13f, Color.WHITE))
        }
        p.addView(ScrollView(this).apply { addView(box) },
            LinearLayout.LayoutParams(-1, resources.displayMetrics.heightPixels * 11 / 20))
        row(p).addView(chip("Raporu paylaş", true) { share(reportText(box), "Raporu paylaş") })
    }

    private fun reportBody(box: LinearLayout, r: MatchReport) {
        fun line(s: String, size: Float = 13f, color: Int = Color.WHITE, bold: Boolean = false, top: Int = 0) =
            box.addView(label(s, size, color, bold).apply { setPadding(0, dp(top), 0, 0) })
        line("${r.home} – ${r.away}", 16f, bold = true)
        line("Tahmini gol: ${num(r.homeGoals)} – ${num(r.awayGoals)}  (toplam ${num(r.homeGoals + r.awayGoals)})", 16f, GREEN, true, 4)
        line("MS 1 %${r.homeWin} · X %${r.draw} · 2 %${r.awayWin}", 14f, top = 4)
        line("1.5 Üst %${r.over15} · 2.5 Üst %${r.over25} · KG Var %${r.btts}", 14f)
        line("Olası skorlar: " + r.topScores.joinToString("  ") { "${it.first} (%${it.second})" })
        line("Yorum", 14f, GREEN, true, 8)
        r.comments.forEach { line("• $it") }
        line("Kaynaklar (maç başı attığı / yediği)", 14f, GREEN, true, 8)
        for (s in r.sources) {
            line(s.title, bold = true, top = 2)
            line("${r.home}: ${num(s.homeScored)} / ${num(s.homeConceded)} (${s.homePlayed} maç)")
            line("${r.away}: ${num(s.awayScored)} / ${num(s.awayConceded)} (${s.awayPlayed} maç)")
        }
        r.headToHead?.let {
            line("Aralarındaki ${it.count} maç", 14f, GREEN, true, 8)
            line("${r.home} ${it.homeWins} galibiyet · ${it.draws} beraberlik · ${r.away} ${it.awayWins} galibiyet")
            line("Maç başı ${num(it.averageGoals)} gol")
        }
        if (r.missing.isNotEmpty()) line("Eksik veri: ${r.missing.joinToString(", ")}. Rapor bunlarsız hesaplandı.", 12f, MUTED, top = 8)
        line("Geçmiş gollere dayalı istatistiksel tahmindir; sakatlık, kadro ve motivasyonu bilmez.", 11f, MUTED, top = 4)
    }

    private fun reportText(box: LinearLayout) =
        (0 until box.childCount).joinToString("\n") { (box.getChildAt(it) as TextView).text }

    private fun renderScan(p: LinearLayout) {
        if (scanned.isEmpty()) {
            p.addView(label("Maçın H2H sekmesini aç ve listeyi yavaşça kaydır.", 14f, MUTED))
            statusView = label(status, 11f, MUTED)
            p.addView(statusView)
            return
        }
        row(p).apply {
            for ((n, title) in listOf(5 to "Son 5", 10 to "Son 10", 0 to "Tümü"))
                addView(chip(title, limit == n) { limit = n; render() })
            addView(label("${scanned.size} maç okundu", 12f, MUTED))
        }
        val known = data.teams?.let { listOf(it.first, it.second) }.orEmpty() + headings
        val teams = Stats.mainTeams(scanned, known)
        val a = picked[0] ?: teams[0]
        // İkinci takım kesinleşmeden listedeki rastgele bir rakip gösterilmez.
        val b = picked[1] ?: teams.firstOrNull { t ->
            t != a && (known.any { it.equals(t, ignoreCase = true) } || scanned.count { it.home == t || it.away == t } > 1)
        }
        val sa = Stats.forTeam(a, scanned, limit)
        val sb = b?.let { Stats.forTeam(it, scanned, limit) }
        fun cycle(slot: Int, current: String, other: String?) {
            val options = teams.filter { it != other }
            picked[slot] = options[(options.indexOf(current) + 1) % options.size]
            picked[1 - slot] = other
            render()
        }
        if (sa != null) teamBlock(p, sa) { cycle(0, a, b) }
        if (sb != null) teamBlock(p, sb) { cycle(1, b, a) }
        if (sa != null && sb != null) summary(p, sa, sb)
        if (sb == null) p.addView(label("İkinci takım için listeyi aşağı kaydır.", 13f, GREEN))
        p.addView(label("Takım yanlışsa adına dokunarak değiştir.", 11f, MUTED))
    }

    private fun teamBlock(p: LinearLayout, s: TeamStats, onName: (() -> Unit)?) {
        row(p).apply {
            addView(label(s.team + if (onName != null) " ⟳" else "", 15f, Color.WHITE, true).apply {
                maxLines = 1
                if (onName != null) setOnClickListener { onName() }
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(label("Maç başı ${num(s.total)}", 15f, GREEN, true))
        }
        val range = if (onName != null) " (${day(s.firstDay)}–${day(s.lastDay)})" else ""
        p.addView(label("Attığı ${num(s.scored)} · Yediği ${num(s.conceded)} · ${s.count} maç$range", 13f, Color.WHITE))
        p.addView(label("1.5 Üst %${s.over15} · 2.5 Üst %${s.over25} · KG Var %${s.btts}", 13f, MUTED))
    }

    private fun summary(p: LinearLayout, a: TeamStats, b: TeamStats) {
        val (ea, eb) = Stats.expected(a, b)
        p.addView(label("Beklenen gol: ${num(ea)} – ${num(eb)}  (toplam ${num(ea + eb)})", 16f, GREEN, true)
            .apply { setPadding(0, dp(8), 0, dp(2)) })
    }

    private fun renderManual(p: LinearLayout) {
        row(p).apply {
            stepper(this, "Attığı", 0)
            stepper(this, "Yediği", 1)
        }
        row(p).apply {
            listOf(HOME, AWAY).forEach { team ->
                addView(chip("+ $team", true) {
                    manualMatches += Match(manualMatches.size, team, "", manualGoals[0], manualGoals[1])
                    manualGoals.fill(0)
                    render()
                })
            }
            if (manualMatches.isNotEmpty()) addView(chip("Geri al", false) {
                manualMatches.removeAt(manualMatches.size - 1)
                render()
            })
        }
        val sa = Stats.forTeam(HOME, manualMatches, 0)
        val sb = Stats.forTeam(AWAY, manualMatches, 0)
        if (sa == null && sb == null)
            p.addView(label("Takımın her maçı için golleri seç, sonra takıma ekle.", 13f, MUTED))
        if (sa != null) teamBlock(p, sa, null)
        if (sb != null) teamBlock(p, sb, null)
        if (sa != null && sb != null) summary(p, sa, sb)
    }

    private fun stepper(parent: LinearLayout, title: String, i: Int) {
        parent.addView(label("$title ", 14f, Color.WHITE))
        parent.addView(chip("−", false) { if (manualGoals[i] > 0) manualGoals[i]--; render() }.apply { contentDescription = "$title azalt" })
        parent.addView(label("${manualGoals[i]}", 18f, GREEN, true).apply { setPadding(dp(4), 0, dp(10), 0) })
        parent.addView(chip("+", false) { if (manualGoals[i] < 20) manualGoals[i]++; render() }.apply { contentDescription = "$title artır" })
    }

    // --- Küçük yardımcılar ---

    private fun row(p: LinearLayout) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(4), 0, dp(4))
        p.addView(this)
    }

    private fun label(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun chip(s: String, on: Boolean, action: () -> Unit) =
        label(s, 14f, if (on) DARK else Color.WHITE, on).apply {
            gravity = Gravity.CENTER
            minWidth = dp(36); minHeight = dp(38)
            setPadding(dp(9), 0, dp(9), 0)
            background = shape(if (on) GREEN else CHIP, 19)
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(4) }
            setOnClickListener { action() }
        }

    private fun shape(color: Int, radius: Int) =
        GradientDrawable().apply { setColor(color); cornerRadius = radius * density }

    private fun dp(v: Int) = (v * density).toInt()
    private fun num(d: Double) = String.format(Locale("tr"), "%.2f", d)
    private fun day(d: Int) = String.format(Locale.ROOT, "%02d.%02d.%02d", d % 100, d / 100 % 100, d / 10000 % 100)

    private companion object {
        /** Android saniyede birden sık ekran görüntüsüne izin vermez. */
        const val SHOT_INTERVAL = 1100L
        const val HOME = "Ev sahibi"
        const val AWAY = "Deplasman"
        val GREEN = Color.parseColor("#3DDC84")
        val DARK = Color.parseColor("#06281D")
        val PANEL = Color.parseColor("#101A17")
        val CHIP = Color.parseColor("#2B3A35")
        val MUTED = Color.parseColor("#A9BBB4")
    }
}
