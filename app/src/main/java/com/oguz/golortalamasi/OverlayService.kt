package com.oguz.golortalamasi

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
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
import android.widget.TextView
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

/** Flashscore öndeyken GOL düğmesini gösterir; panel açıkken ekrandaki skorları toplar. */
class OverlayService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private val density by lazy { resources.displayMetrics.density }
    private val wm by lazy { getSystemService(WINDOW_SERVICE) as WindowManager }

    private var bubble: View? = null
    private var panel: LinearLayout? = null
    private var bubbleX = -1
    private var bubbleY = -1
    private var panelAtTop = false

    private val collector = MatchCollector()
    private val scanned get() = collector.matches
    private val headings = LinkedHashSet<String>()
    /** Kullanıcının dokunarak seçtiği takımlar; null ise otomatik. */
    private val picked = arrayOfNulls<String>(2)
    private var limit = 5
    private var manual = false
    private val manualMatches = ArrayList<Match>()
    private val manualGoals = intArrayOf(0, 0)

    private var status = ""
    private var tickPending = false
    private val tick = Runnable { tickPending = false; update() }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.packageName == packageName && event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        // Kaydırma sürerken de okunsun diye bekleyen iş ertelenmez.
        scheduleTick()
    }

    private fun scheduleTick() {
        if (tickPending) return
        tickPending = true
        handler.postDelayed(tick, 200)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        remove(bubble); remove(panel)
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
        } else if (!manual) scan(root)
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
        val c = Calendar.getInstance()
        val today = c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH)
        val result = MatchParser.parse(items, today)
        if (!collector.offer(result.rows)) scheduleTick()
        val newStatus = "Ekranda ${items.size} yazı, ${result.dateCount} tarih görüldü."
        val statusChanged = scanned.isEmpty() && newStatus != status
        status = newStatus
        if (headings.addAll(result.headingTeams) or collector.changed or statusChanged) render()
    }

    private fun collect(node: AccessibilityNodeInfo, out: MutableList<TextItem>, depth: Int) {
        if (depth > 60) return
        val text = node.text?.takeIf { it.isNotBlank() } ?: node.contentDescription
        // refresh(): önbellekteki eski konum yerine güncel olanı alır.
        if (!text.isNullOrBlank() && node.refresh() && node.isVisibleToUser) {
            val r = Rect().also(node::getBoundsInScreen)
            out += TextItem(text.toString(), r.left, r.top, r.right, r.bottom)
        }
        for (i in 0 until node.childCount) node.getChild(i)?.let { collect(it, out, depth + 1) }
    }

    /** Ekranın metin yapısını kullanıcının seçtiği uygulamayla paylaşır; kendiliğinden bir yere gitmez. */
    private fun shareReport() {
        val root = targetRoot() ?: return
        val sb = StringBuilder("Gol Ortalaması 1.1 · Android ${Build.VERSION.SDK_INT} · ${root.packageName} · yoğunluk $density\n")
        dump(root, sb, 0)
        val report = sb.toString().take(90_000)
        (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("rapor", report))
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report)
        startActivity(Intent.createChooser(send, "Raporu paylaş").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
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
        clear()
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

    private fun clear() {
        collector.clear(); headings.clear(); picked.fill(null)
        manualMatches.clear(); manualGoals.fill(0)
    }

    // --- Panel içeriği ---

    private fun render() {
        val p = panel ?: return
        p.removeAllViews()
        row(p).apply {
            addView(chip("Ekran", !manual) { manual = false; render(); update() })
            addView(chip("Elle", manual) { manual = true; render() })
            addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
            addView(chip("Sıfırla", false) { clear(); render(); update() })
            addView(chip("↕", false) { panelAtTop = !panelAtTop; wm.updateViewLayout(p, panelParams()) }
                .apply { contentDescription = "Paneli yukarı veya aşağı taşı" })
            addView(chip("✕", false) { closePanel() }.apply { contentDescription = "Kapat" })
        }
        if (manual) renderManual(p) else renderScan(p)
    }

    private fun renderScan(p: LinearLayout) {
        if (scanned.isEmpty()) {
            p.addView(label("Skor bekleniyor. Maçın H2H sekmesini aç ve listeyi yavaşça kaydır.\nHiç maç eklenmezse H2H listesi açıkken Rapor'a bas.\n$status", 14f, MUTED))
            row(p).addView(chip("Rapor", true) { shareReport() })
            return
        }
        row(p).apply {
            for ((n, title) in listOf(5 to "Son 5", 10 to "Son 10", 0 to "Tümü"))
                addView(chip(title, limit == n) { limit = n; render() })
            addView(label("${scanned.size} maç okundu", 12f, MUTED))
        }
        val teams = Stats.mainTeams(scanned, headings)
        val a = picked[0] ?: teams[0]
        // İkinci takım kesinleşmeden listedeki rastgele bir rakip gösterilmez.
        val b = picked[1] ?: teams.firstOrNull { t ->
            t != a && (headings.any { it.equals(t, ignoreCase = true) } || scanned.count { it.home == t || it.away == t } > 1)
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
        row(p).apply {
            addView(label("Takım yanlışsa adına dokunarak değiştir.", 11f, MUTED), LinearLayout.LayoutParams(0, -2, 1f))
            addView(chip("Rapor", false) { shareReport() })
        }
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
            minWidth = dp(38); minHeight = dp(38)
            setPadding(dp(11), 0, dp(11), 0)
            background = shape(if (on) GREEN else CHIP, 19)
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(6) }
            setOnClickListener { action() }
        }

    private fun shape(color: Int, radius: Int) =
        GradientDrawable().apply { setColor(color); cornerRadius = radius * density }

    private fun dp(v: Int) = (v * density).toInt()
    private fun num(d: Double) = String.format(Locale("tr"), "%.2f", d)
    private fun day(d: Int) = String.format(Locale.ROOT, "%02d.%02d.%02d", d % 100, d / 100 % 100, d / 10000 % 100)

    private companion object {
        const val HOME = "Ev sahibi"
        const val AWAY = "Deplasman"
        val GREEN = Color.parseColor("#3DDC84")
        val DARK = Color.parseColor("#06281D")
        val PANEL = Color.parseColor("#101A17")
        val CHIP = Color.parseColor("#2B3A35")
        val MUTED = Color.parseColor("#A9BBB4")
    }
}
