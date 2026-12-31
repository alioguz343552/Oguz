package com.oguz.askbalonu

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Balona dokununca açılan mesaj paneli. */
@SuppressLint("ViewConstructor", "SetTextI18n")
class PanelView(
    context: Context,
    private val categories: List<Category>,
    private val onPick: (Message) -> Unit,
    onClose: () -> Unit,
) : LinearLayout(context) {

    private val tabs = LinearLayout(context)
    private val list = LinearLayout(context).apply { orientation = VERTICAL }
    private val scroll = ScrollView(context).apply { addView(list) }

    init {
        orientation = VERTICAL
        background = context.rounded(Color.WHITE, 20)
        elevation = context.dp(8).toFloat()
        val pad = context.dp(12)
        setPadding(pad, pad, pad, pad)

        val header = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(
            label("Dokun, kopyalansın 💌", 16f, DARK),
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f),
        )
        header.addView(chip("🎲 Şans", PALE, PINK) {
            onPick(categories.flatMap { it.messages }.random())
        })
        header.addView(chip("✕", PALE, PINK, "Paneli kapat", onClose))
        addView(header)

        addView(
            HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
                addView(tabs)
            },
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
                .apply { topMargin = context.dp(8); bottomMargin = context.dp(8) },
        )
        addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        show(0)
    }

    fun show(index: Int) {
        tabs.removeAllViews()
        categories.forEachIndexed { i, category ->
            val selected = i == index
            tabs.addView(
                chip(category.title, if (selected) PINK else PALE, if (selected) Color.WHITE else PINK) {
                    show(i)
                },
            )
        }
        list.removeAllViews()
        val messages = categories[index].messages
        if (messages.isEmpty()) {
            list.addView(label("Henüz mesajın yok. Aşk Balonu uygulamasını açıp ekleyebilirsin.", 15f, MUTED))
        }
        messages.forEach { message ->
            val row = LinearLayout(context).apply {
                orientation = VERTICAL
                background = context.rounded(PALE, 14)
                val p = context.dp(12)
                setPadding(p, p, p, p)
                addView(label(message.text, 15f, DARK))
                message.note?.let { addView(label("Cevap: $it (kopyalanmaz)", 12f, MUTED)) }
                setOnClickListener { onPick(message) }
            }
            list.addView(
                row,
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = context.dp(8) },
            )
        }
        scroll.scrollTo(0, 0)
    }

    private fun label(value: String, size: Float, color: Int) = TextView(context).apply {
        text = value
        textSize = size
        setTextColor(color)
    }

    private fun chip(
        value: String,
        fill: Int,
        color: Int,
        description: String? = null,
        onClick: () -> Unit,
    ) = label(value, 14f, color).apply {
        background = context.rounded(fill, 20)
        gravity = Gravity.CENTER
        minHeight = context.dp(44)
        minWidth = context.dp(44)
        setPadding(context.dp(12), 0, context.dp(12), 0)
        contentDescription = description
        setOnClickListener { onClick() }
        layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            .apply { marginEnd = context.dp(6) }
    }
}
