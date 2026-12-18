package com.oguz.kilotakibi;

import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Telefonun donanım adım sayacı (TYPE_STEP_COUNTER) açılıştan beri toplam adımı verir.
 * Bu sınıf iki okuma arasındaki farkı o günün adımlarına ekler ve günlük geçmişi saklar.
 */
final class StepStore {
    private static final String PREFS = "steps";

    static synchronized void record(Context ctx, float counter) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int boot = bootCount(ctx);
        float last = p.getFloat("last", -1f);
        int lastBoot = p.getInt("boot", -1);
        long add = 0;
        if (last >= 0) {
            if (boot != lastBoot || counter < last) add = (long) counter; // telefon yeniden başladı
            else add = (long) (counter - last);
        }
        SharedPreferences.Editor e = p.edit().putFloat("last", counter).putInt("boot", boot);
        if (add > 0 && add < 100000) {
            try {
                JSONObject h = new JSONObject(p.getString("history", "{}"));
                String day = today();
                h.put(day, h.optLong(day, 0) + add);
                e.putString("history", h.toString());
            } catch (Exception ignored) { }
        }
        e.apply();
    }

    static synchronized String history(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("history", "{}");
    }

    static String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    private static int bootCount(Context ctx) {
        try { return Settings.Global.getInt(ctx.getContentResolver(), Settings.Global.BOOT_COUNT); }
        catch (Exception e) { return 0; }
    }
}
