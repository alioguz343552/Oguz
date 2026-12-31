package com.oguz.askbalonu

import android.content.Context
import android.graphics.drawable.GradientDrawable

const val PINK = 0xFFD81B60.toInt()
const val PALE = 0xFFFCE4EC.toInt()
const val DARK = 0xFF3A2230.toInt()
const val MUTED = 0xFF7A5A68.toInt()

fun Context.dp(value: Int) = (value * resources.displayMetrics.density).toInt()

fun Context.rounded(color: Int, radiusDp: Int) = GradientDrawable().apply {
    setColor(color)
    cornerRadius = dp(radiusDp).toFloat()
}
