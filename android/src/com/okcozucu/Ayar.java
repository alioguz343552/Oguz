package com.okcozucu;

import android.content.Context;
import android.content.SharedPreferences;

/** Kalıcı ayarlar. Her ayar, seçenek listesindeki bir sıradır. */
enum Ayar {
    HAMLE("Gösterilen hamle", 2, "1", "5", "10", "20", "Hepsi"),
    RENK("Sıradaki okun rengi", 0, "Mavi", "Pembe", "Turuncu", "Mor"),
    BOY("Düğme boyutu", 1, "Küçük", "Orta", "Büyük"),
    BELIRGIN("Çizimin belirginliği", 2, "Az", "Orta", "Çok"),
    OTO("Yeni seviyeyi kendisi çözsün", 1, "Kapalı", "Açık"),
    TITRE("Ok çıkmazsa titresin", 1, "Kapalı", "Açık");

    final String ad; final String[] secenek; private final int ilk;
    Ayar(String ad, int ilk, String... s) { this.ad = ad; this.ilk = ilk; secenek = s; }

    static SharedPreferences depo(Context c) { return c.getSharedPreferences("ayar", Context.MODE_PRIVATE); }
    int al(Context c) { return Math.max(0, Math.min(secenek.length - 1, depo(c).getInt(name(), ilk))); }
    void ver(Context c, int i) { depo(c).edit().putInt(name(), i).apply(); }
}
