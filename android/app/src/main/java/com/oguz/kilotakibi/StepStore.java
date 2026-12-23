package com.oguz.kilotakibi;

import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Date;
import java.util.Locale;

/**
 * Telefonun donanım adım sayacı (TYPE_STEP_COUNTER) açılıştan beri toplam adımı verir.
 * Bu sınıf iki okuma arasındaki farkı o günün adımlarına ekler ve günlük geçmişi saklar.
 */
final class StepStore {
    private static final String PREFS = "steps";

    /** Bir saatte atılabilecek en çok adım (koşu dahil); bunun üstü sensör hatası sayılır. */
    private static final long MAX_PER_HOUR = 9000;

    static synchronized void record(Context ctx, float counter) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int boot = bootCount(ctx);
        float last = p.getFloat("last", -1f);
        int lastBoot = p.getInt("boot", -1);
        long now = System.currentTimeMillis();
        long lastT = p.getLong("lastT", now);
        long add = 0;
        if (last >= 0) {
            if (boot != lastBoot || counter < last) add = (long) counter; // telefon yeniden başladı
            else add = (long) (counter - last);
        }
        SharedPreferences.Editor e = p.edit().putFloat("last", counter).putInt("boot", boot).putLong("lastT", now);
        if (add > 0) {
            // uzun bir aradan sonra gelen adımlar o aradaki günlere paylaştırılır (hepsi bugüne yazılmaz)
            long from = Math.max(Math.min(lastT, now), now - 14L * 86400000L);
            double hours = Math.max(1.0, (now - from) / 3600000.0);
            add = Math.min(add, (long) (hours * MAX_PER_HOUR));
            try {
                JSONObject h = new JSONObject(p.getString("history", "{}"));
                Map<String, Double> share = spread(from, now);
                double total = 0;
                for (double v : share.values()) total += v;
                long given = 0;
                String lastDay = today();
                for (Map.Entry<String, Double> s : share.entrySet()) {
                    long n = total > 0 ? Math.round(add * s.getValue() / total) : 0;
                    if (s.getKey().equals(lastDay)) continue;
                    if (n > 0) h.put(s.getKey(), h.optLong(s.getKey(), 0) + n);
                    given += n;
                }
                long rest = add - given;
                if (rest > 0) h.put(lastDay, h.optLong(lastDay, 0) + rest);
                e.putString("history", h.toString());
            } catch (Exception ignored) { }
        }
        e.apply();
    }

    /** from..to arasındaki zamanı günlere böler; gece saatleri (23–07) az sayılır. */
    private static Map<String, Double> spread(long from, long to) {
        Map<String, Double> m = new LinkedHashMap<>();
        if (to - from < 3600000L) { m.put(day(to), 1.0); return m; }
        Calendar c = Calendar.getInstance();
        for (long t = from; t < to; t += 600000L) { // 10 dakikalık dilimler
            c.setTimeInMillis(t);
            int hr = c.get(Calendar.HOUR_OF_DAY);
            double w = (hr >= 7 && hr < 23) ? 1.0 : 0.1;
            m.merge(day(t), w, Double::sum);
        }
        return m;
    }

    /** Kullanıcı bir günün adımını elle düzeltir. */
    static synchronized void set(Context ctx, String day, long steps) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        try {
            JSONObject h = new JSONObject(p.getString("history", "{}"));
            h.put(day, Math.max(0, steps));
            p.edit().putString("history", h.toString()).apply();
        } catch (Exception ignored) { }
    }

    static synchronized String history(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("history", "{}");
    }

    static String today() { return day(System.currentTimeMillis()); }

    static String day(long t) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(t));
    }

    private static int bootCount(Context ctx) {
        try { return Settings.Global.getInt(ctx.getContentResolver(), Settings.Global.BOOT_COUNT); }
        catch (Exception e) { return 0; }
    }
}
