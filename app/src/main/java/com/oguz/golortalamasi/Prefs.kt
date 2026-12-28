package com.oguz.golortalamasi

import android.content.Context

object Prefs {
    private fun prefs(c: Context) = c.getSharedPreferences("ayarlar", Context.MODE_PRIVATE)
    fun allApps(c: Context) = prefs(c).getBoolean("allApps", false)
    fun setAllApps(c: Context, on: Boolean) = prefs(c).edit().putBoolean("allApps", on).apply()
}
