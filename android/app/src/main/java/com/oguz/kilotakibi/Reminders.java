package com.oguz.kilotakibi;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import org.json.JSONObject;

import java.util.Calendar;

/** Sabah tartı ve gün içi su hatırlatmaları. Ayarlar Profil sekmesinden gelir. */
public class Reminders extends BroadcastReceiver {
    private static final String CH = "hatirlatma";

    static void schedule(Context ctx) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent w = pi(ctx, "w"), su = pi(ctx, "su");
        am.cancel(w); am.cancel(su);
        JSONObject cfg;
        try { cfg = new JSONObject(ctx.getSharedPreferences("rem", Context.MODE_PRIVATE).getString("cfg", "{}")); }
        catch (Exception e) { return; }
        if (cfg.optBoolean("w")) {
            String[] hm = cfg.optString("wt", "08:00").split(":");
            Calendar c = Calendar.getInstance();
            c.set(Calendar.HOUR_OF_DAY, parse(hm, 0, 8)); c.set(Calendar.MINUTE, parse(hm, 1, 0)); c.set(Calendar.SECOND, 0);
            if (c.getTimeInMillis() <= System.currentTimeMillis()) c.add(Calendar.DAY_OF_YEAR, 1);
            am.setInexactRepeating(AlarmManager.RTC_WAKEUP, c.getTimeInMillis(), AlarmManager.INTERVAL_DAY, w);
        }
        if (cfg.optBoolean("su")) {
            Calendar c = Calendar.getInstance();
            c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.add(Calendar.HOUR_OF_DAY, 1);
            am.setInexactRepeating(AlarmManager.RTC_WAKEUP, c.getTimeInMillis(), 2 * AlarmManager.INTERVAL_HOUR, su);
        }
    }

    private static int parse(String[] a, int i, int def) {
        try { return Integer.parseInt(a[i].trim()); } catch (Exception e) { return def; }
    }

    private static PendingIntent pi(Context ctx, String type) {
        Intent i = new Intent(ctx, Reminders.class).setAction("kilo." + type);
        return PendingIntent.getBroadcast(ctx, type.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        String a = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) { schedule(ctx); DayEnd.schedule(ctx); return; }
        boolean water = "kilo.su".equals(a);
        if (water) {
            int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
            if (h < 10 || h > 20) return;
        }
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = ctx.getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel(CH, "Hatırlatmalar", NotificationManager.IMPORTANCE_DEFAULT));
        }
        Intent open = new Intent(ctx, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent tap = PendingIntent.getActivity(ctx, 0, open, PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder n = new NotificationCompat.Builder(ctx, CH)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(water ? "Su içme zamanı" : "Günaydın, tartılma zamanı")
            .setContentText(water ? "Bir bardak su iç ve uygulamada işaretle." : "Aç karnına tartıl ve kilonu kaydet.")
            .setContentIntent(tap).setAutoCancel(true);
        try { NotificationManagerCompat.from(ctx).notify(water ? 2 : 1, n.build()); } catch (SecurityException ignored) { }
    }
}
