package com.oguz.kilotakibi;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Uygulama kapalıyken de 15 dakikada bir adım sayacını okur, adımlar doğru güne yazılır. */
public class StepWorker extends Worker {
    public StepWorker(@NonNull Context c, @NonNull WorkerParameters p) { super(c, p); }

    @NonNull @Override
    public Result doWork() {
        Context ctx = getApplicationContext();
        if (!MainActivity.hasStepPermission(ctx)) return Result.success();
        SensorManager sm = (SensorManager) ctx.getSystemService(Context.SENSOR_SERVICE);
        Sensor s = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
        if (s == null) return Result.success();
        CountDownLatch done = new CountDownLatch(1);
        SensorEventListener l = new SensorEventListener() {
            @Override public void onSensorChanged(SensorEvent e) { StepStore.record(ctx, e.values[0]); done.countDown(); }
            @Override public void onAccuracyChanged(Sensor sensor, int a) { }
        };
        sm.registerListener(l, s, SensorManager.SENSOR_DELAY_NORMAL);
        try { done.await(10, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
        sm.unregisterListener(l);
        StepWidget.updateAll(ctx);
        return Result.success();
    }
}
