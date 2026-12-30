package com.oguz.konum;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import java.util.Locale;

/** Keeps the chosen location alive while the user is in another app. */
public class MockService extends Service {
    private static final String ACTION_STOP = "com.oguz.konum.STOP";
    private static final String LATITUDE = "latitude";
    private static final String LONGITUDE = "longitude";
    private static final String CHANNEL = "mock";
    private static final int NOTIFICATION_ID = 1;
    private static final long INTERVAL_MS = 1000;

    /** Text of the active point, or null when stopped. Main thread only. */
    static String activePoint;
    /** Told on the main thread when activePoint changes. */
    static Runnable listener;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private MockProviders providers;
    private double latitude;
    private double longitude;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            try {
                providers.push(latitude, longitude);
                handler.postDelayed(this, INTERVAL_MS);
            } catch (SecurityException | IllegalArgumentException lostPermission) {
                stopSelf();
            }
        }
    };

    static void start(Context context, double latitude, double longitude) {
        Intent intent = new Intent(context, MockService.class)
                .putExtra(LATITUDE, latitude)
                .putExtra(LONGITUDE, longitude);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent);
        } else {
            context.startService(intent);
        }
    }

    static void stop(Context context) {
        context.stopService(new Intent(context, MockService.class));
    }

    static String format(double latitude, double longitude) {
        return String.format(Locale.US, "%.5f, %.5f", latitude, longitude);
    }

    @Override
    public void onCreate() {
        providers = new MockProviders(this);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager.class).createNotificationChannel(
                    new NotificationChannel(CHANNEL, getString(R.string.channel),
                            NotificationManager.IMPORTANCE_LOW));
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        latitude = intent.getDoubleExtra(LATITUDE, 0);
        longitude = intent.getDoubleExtra(LONGITUDE, 0);
        showNotification();
        try {
            providers.enable();
        } catch (SecurityException notSelected) {
            stopSelf();
            return START_NOT_STICKY;
        }
        setActivePoint(format(latitude, longitude));
        handler.removeCallbacks(tick);
        handler.post(tick);
        return START_REDELIVER_INTENT;
    }

    private void showNotification() {
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, MockService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL)
                : new Notification.Builder(this);
        Notification notification = builder
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(getString(R.string.notification_title))
                .setContentText(format(latitude, longitude))
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(
                        null, getString(R.string.stop), stop).build())
                .build();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private static void setActivePoint(String point) {
        activePoint = point;
        if (listener != null) listener.run();
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(tick);
        providers.disable();
        setActivePoint(null);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
