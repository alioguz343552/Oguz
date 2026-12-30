package com.oguz.cevapasistani

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import kotlin.math.abs

/** WhatsApp'ın üstünde duran baloncuk ve öneri kartı. */
class Overlay(private val context: Context, private val onBubbleTap: () -> Unit) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private val density = context.resources.displayMetrics.density
    private var bubble: View? = null
    private var card: View? = null

    val isBubbleShown get() = bubble != null
    val isCardShown get() = card != null

    private fun dp(value: Int) = (value * density).toInt()

    private fun params(width: Int, height: Int) = WindowManager.LayoutParams(
        width, height,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT,
    )

    fun showBubble() {
        if (bubble != null) return
        val view = ImageView(context).apply {
            setImageResource(R.drawable.ic_launcher)
            contentDescription = "Cevap öner"
            elevation = dp(4).toFloat()
        }
        val layout = params(dp(52), dp(52)).apply {
            gravity = Gravity.END or Gravity.TOP
            x = dp(8)
            y = context.resources.displayMetrics.heightPixels / 2
        }
        makeDraggable(view, layout)
        view.setOnClickListener { onBubbleTap() }
        windows.addView(view, layout)
        bubble = view
    }

    private fun makeDraggable(view: View, layout: WindowManager.LayoutParams) {
        val slop = ViewConfiguration.get(context).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var dragging = false
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = layout.x
                    startY = layout.y
                    dragging = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (abs(dx) > slop || abs(dy) > slop) dragging = true
                    if (dragging) {
                        layout.x = startX - dx.toInt() // sağ kenara göre konumlanıyor
                        layout.y = startY + dy.toInt()
                        windows.updateViewLayout(view, layout)
                    }
                }
                MotionEvent.ACTION_UP -> if (!dragging) view.performClick()
            }
            true
        }
    }

    fun showLoading() = showCard("Yapay zekâ yazıyor…") { body ->
        body.addView(ProgressBar(context))
    }

    fun showMessage(message: String) = showCard("Cevap Asistanı") { body -> body.addView(text(message)) }

    fun showReplies(
        title: String,
        replies: List<String>,
        auto: Boolean,
        onPick: (String) -> Unit,
        onAutoChanged: (Boolean) -> Unit,
        onAnother: (() -> Unit)?,
    ) = showCard(title) { body ->
        replies.forEach { reply ->
            body.addView(
                text(reply).apply {
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    minHeight = dp(48)
                    val shape = GradientDrawable().apply {
                        cornerRadius = dp(12).toFloat()
                        setColor(Color.parseColor("#E8F3F0"))
                    }
                    background = RippleDrawable(ColorStateList.valueOf(Color.parseColor("#330B6E5B")), shape, null)
                    setOnClickListener { onPick(reply) }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(8) },
            )
        }
        if (onAnother != null) {
            body.addView(
                text("Yapay zekâdan başka cevap iste").apply {
                    textSize = 14f
                    setTextColor(ACCENT)
                    gravity = Gravity.CENTER_VERTICAL
                    minHeight = dp(48)
                    setOnClickListener { onAnother() }
                },
            )
        }
        body.addView(
            Switch(context).apply {
                text = "Selam, teşekkür gibi mesajlara otomatik yaz"
                textSize = 14f
                setTextColor(MUTED)
                minHeight = dp(48)
                isChecked = auto
                setOnCheckedChangeListener { _, checked -> onAutoChanged(checked) }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT),
        )
    }

    private fun text(value: String) = TextView(context).apply {
        text = value
        textSize = 16f
        setTextColor(INK)
    }

    private fun showCard(title: String, fill: (LinearLayout) -> Unit) {
        hideCard()
        val body = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        fill(body)
        val header = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(
                text(title).apply { textSize = 14f; setTextColor(MUTED) },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            addView(
                text("✕").apply {
                    contentDescription = "Kapat"
                    gravity = Gravity.CENTER
                    setOnClickListener { hideCard() }
                },
                LinearLayout.LayoutParams(dp(48), dp(48)),
            )
        }
        val view = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(4), dp(8), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(Color.WHITE)
                setStroke(dp(1), Color.parseColor("#CBD8D4"))
            }
            addView(header)
            addView(ScrollView(context).apply {
                setPadding(0, 0, dp(8), 0)
                addView(body)
            })
        }
        // Üstte durur: son mesajlar ve mesaj kutusu görünür kalır.
        val width = context.resources.displayMetrics.widthPixels - dp(24)
        windows.addView(view, params(width, WindowManager.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(72)
        })
        card = view
    }

    fun hideCard() {
        card?.let(windows::removeView)
        card = null
    }

    fun hideAll() {
        hideCard()
        bubble?.let(windows::removeView)
        bubble = null
    }

    private companion object {
        val INK = Color.parseColor("#14201D")
        val ACCENT = Color.parseColor("#0B6E5B")
        val MUTED = Color.parseColor("#4A5753")
    }
}
