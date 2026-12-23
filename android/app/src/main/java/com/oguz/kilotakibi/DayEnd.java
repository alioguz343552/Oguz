package com.oguz.kilotakibi;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.Looper;

import java.util.Calendar;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Her gece 23:55'te adım sayacını okur. Böylece o günün adımları o güne yazılır,
 * telefon uygulamayı gün içinde uyutmuş olsa bile ertesi güne kaymaz.
 */
public class DayEnd extends BroadcastReceiver {

    static void schedule(Context ctx) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 23); c.set(Calendar.MINUTE, 55); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        if (c.getTimeInMillis() <= System.currentTimeMillis() + 60000) c.add(Calendar.DAY_OF_YEAR, 1);
        // uyku modunda da çalışır; tam saniyesinde olmayabilir, birkaç dakika oynayabilir
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, c.getTimeInMillis(), pi(ctx));
    }

    private static PendingIntent pi(Context ctx) {
        Intent i = new Intent(ctx, DayEnd.class).setAction("kilo.dayend");
        return PendingIntent.getBroadcast(ctx, 77, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        Context app = ctx.getApplicationContext();
        schedule(app);
        if (!"kilo.dayend".equals(intent.getAction())) return;
        if (!MainActivity.hasStepPermission(app)) return;
        SensorManager sm = (SensorManager) app.getSystemService(Context.SENSOR_SERVICE);
        Sensor s = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
        if (s == null) return;
        PendingResult res = goAsync();
        AtomicBoolean done = new AtomicBoolean(false);
        Handler h = new Handler(Looper.getMainLooper());
        SensorEventListener l = new SensorEventListener() {
            @Override public void onSensorChanged(SensorEvent e) {
                if (!done.compareAndSet(false, true)) return;
                StepStore.record(app, e.values[0]);
                sm.unregisterListener(this);
                StepWidget.updateAll(app);
                res.finish();
            }
            @Override public void onAccuracyChanged(Sensor sensor, int a) { }
        };
        sm.registerListener(l, s, SensorManager.SENSOR_DELAY_NORMAL);
        h.postDelayed(() -> { if (done.compareAndSet(false, true)) { sm.unregisterListener(l); res.finish(); } }, 8000);
    }
}
