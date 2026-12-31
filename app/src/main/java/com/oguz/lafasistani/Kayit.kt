package com.oguz.lafasistani

import android.content.Context
import org.json.JSONArray

/** Kullanıcının kendi sözleri ve ayarları. Gelen mesajlar hiçbir yere kaydedilmez. */
class Kayit(private val c: Context) {
    private val p = c.getSharedPreferences("laf", Context.MODE_PRIVATE)

    var otomatikAc: Boolean
        get() = p.getBoolean("otomatik", true)
        set(v) = p.edit().putBoolean("otomatik", v).apply()

    var balonX: Int
        get() = p.getInt("x", -1)
        set(v) = p.edit().putInt("x", v).apply()
    var balonY: Int
        get() = p.getInt("y", -1)
        set(v) = p.edit().putInt("y", v).apply()

    var sozler: List<Pair<String, String>>
        get() = JSONArray(p.getString("sozler", "[]")).let { a -> List(a.length()) { a.getJSONArray(it).run { getString(0) to getString(1) } } }
        set(v) = p.edit().putString("sozler", JSONArray(v.map { JSONArray(listOf(it.first, it.second)) }).toString()).apply()

    fun motor() = Motor(c.assets.open("cevaplar.txt").bufferedReader().use { it.readText() }, sozler)

    fun dinle(l: android.content.SharedPreferences.OnSharedPreferenceChangeListener) = p.registerOnSharedPreferenceChangeListener(l)
    fun birak(l: android.content.SharedPreferences.OnSharedPreferenceChangeListener) = p.unregisterOnSharedPreferenceChangeListener(l)
}
