package com.oguz.kilotakibi;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;
import androidx.core.content.ContextCompat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

/**
 * Yürüyüş sırasında konumu kaydeden ön plan servisi. Ekran kapalıyken de çalışır;
 * bildirim çubuğunda "Yürüyüş kaydediliyor" yazar. Rota ve mesafe SharedPreferences'ta tutulur.
 */
public class WalkTracker extends Service implements LocationListener {
    private static final String CH = "yuruyus", PREFS = "track";
    private static final int NOTE = 10, MAX_POINTS = 600;
    private LocationManager lm;

    /** Yürüyüşü başlatır. reset=false ise süren bir kayıt varsa ona devam eder. */
    static void start(Context ctx, boolean reset) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS, MODE_PRIVATE);
        if (reset || !p.getBoolean("on", false)) {
            p.edit().clear().putBoolean("on", true).putLong("start", System.currentTimeMillis())
                .putString("route", "[]").putFloat("km", 0f).apply();
        }
        ContextCompat.startForegroundService(ctx, new Intent(ctx, WalkTracker.class));
    }

    /** Yürüyüşü bitirir ve son durumu döndürür. */
    static String stop(Context ctx) {
        String s = state(ctx);
        ctx.getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean("on", false).apply();
        ctx.stopService(new Intent(ctx, WalkTracker.class));
        return s;
    }

    static String state(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS, MODE_PRIVATE);
        try {
            JSONObject o = new JSONObject();
            o.put("on", p.getBoolean("on", false));
            o.put("start", p.getLong("start", 0));
            o.put("km", p.getFloat("km", 0f));
            o.put("route", new JSONArray(p.getString("route", "[]")));
            o.put("gps", p.getBoolean("gps", false));
            return o.toString();
        } catch (Exception e) { return "{}"; }
    }

    static boolean hasLocation(Context ctx) {
        return ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            || ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        if (!getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean("on", false) || !hasLocation(this)) {
            stopSelf(); return START_NOT_STICKY;
        }
        int type = Build.VERSION.SDK_INT >= 29 ? ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION : 0;
        try { ServiceCompat.startForeground(this, NOTE, note("Konum aranıyor…"), type); }
        catch (Exception e) { stopSelf(); return START_NOT_STICKY; }
        if (lm == null) {
            lm = (LocationManager) getSystemService(LOCATION_SERVICE);
            try {
                if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER))
                    lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 3000, 5, this, Looper.getMainLooper());
                if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER))
                    lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 5000, 10, this, Looper.getMainLooper());
            } catch (SecurityException | IllegalArgumentException ignored) { }
        }
        return START_STICKY;
    }

    @Override public void onLocationChanged(@NonNull Location l) {
        if (l.hasAccuracy() && l.getAccuracy() > 35) return;
        SharedPreferences p = getSharedPreferences(PREFS, MODE_PRIVATE);
        try {
            JSONArray r = new JSONArray(p.getString("route", "[]"));
            float km = p.getFloat("km", 0f);
            double lat = Math.round(l.getLatitude() * 1e5) / 1e5, lon = Math.round(l.getLongitude() * 1e5) / 1e5;
            if (r.length() > 0) {
                JSONArray last = r.getJSONArray(r.length() - 1);
                float[] d = new float[1];
                Location.distanceBetween(last.getDouble(0), last.getDouble(1), lat, lon, d);
                if (d[0] < 8) return;                 // aynı yerde duruyor
                if (d[0] < 500) km += d[0] / 1000f;    // büyük sıçramalar mesafeye eklenmez
            }
            r.put(new JSONArray().put(lat).put(lon));
            if (r.length() > MAX_POINTS) {             // her ikinci noktayı at
                JSONArray t = new JSONArray();
                for (int i = 0; i < r.length(); i++) if (i % 2 == 0 || i == r.length() - 1) t.put(r.get(i));
                r = t;
            }
            p.edit().putString("route", r.toString()).putFloat("km", km).putBoolean("gps", true).apply();
            long min = (System.currentTimeMillis() - p.getLong("start", System.currentTimeMillis())) / 60000;
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.notify(NOTE, note(String.format(Locale.forLanguageTag("tr"), "%.2f km · %d dk", km, min)));
        } catch (Exception ignored) { }
    }

    private Notification note(String text) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel(CH, "Yürüyüş kaydı", NotificationManager.IMPORTANCE_LOW));
        }
        Intent open = new Intent(this, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent tap = PendingIntent.getActivity(this, 5, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new NotificationCompat.Builder(this, CH)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Yürüyüş kaydediliyor")
            .setContentText(text + " · bitirmek için uygulamayı aç")
            .setContentIntent(tap).setOngoing(true).setOnlyAlertOnce(true).build();
    }

    @Override public void onDestroy() {
        if (lm != null) try { lm.removeUpdates(this); } catch (Exception ignored) { }
        super.onDestroy();
    }

    @Override public void onStatusChanged(String provider, int status, Bundle extras) { }
    @Override public void onProviderEnabled(@NonNull String provider) { }
    @Override public void onProviderDisabled(@NonNull String provider) { }
    @Override public IBinder onBind(Intent i) { return null; }
}
