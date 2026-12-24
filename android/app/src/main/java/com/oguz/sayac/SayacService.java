package com.oguz.sayac;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Sayacı diğer uygulamaların üstünde gösterir. */
public class SayacService extends Service {
    private WindowManager wm;
    private WindowManager.LayoutParams konum;
    private SharedPreferences kayit;
    private View panel;
    private TextView sayi;
    private int n;

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        onPlanaAl();
        if (!Settings.canDrawOverlays(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (panel == null) panelAc();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (panel != null) wm.removeView(panel);
        super.onDestroy();
    }

    private void onPlanaAl() {
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("sayac", getString(R.string.app_name), NotificationManager.IMPORTANCE_LOW));
        Notification bildirim = new Notification.Builder(this, "sayac")
                .setSmallIcon(R.drawable.ic_on)
                .setContentTitle(getString(R.string.calisiyor))
                .setContentIntent(PendingIntent.getActivity(this, 0,
                        new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE))
                .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, bildirim, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, bildirim);
        }
    }

    private void panelAc() {
        wm = getSystemService(WindowManager.class);
        kayit = getSharedPreferences("sayac", MODE_PRIVATE);
        n = kayit.getInt("n", 0);

        LinearLayout p = new Suruklenen(this);
        p.setGravity(Gravity.CENTER_VERTICAL);
        p.setPadding(dp(6), dp(6), dp(6), dp(6));
        p.setBackground(zemin(0xE617212B, 18));

        sayi = yazi(String.valueOf(n), 28, 0xFFFFFFFF);
        sayi.setMinWidth(dp(52));
        sayi.setPadding(dp(8), 0, dp(8), 0);
        p.addView(sayi);
        p.addView(tus("+", R.string.artir, 64, 0xFF7DDC6F, 0xFF10210F, () -> ayarla(n + 1)));
        p.addView(tus("↺", R.string.sifirla, 44, 0xFF3A4A5A, 0xFFFFFFFF, () -> ayarla(0)));
        p.addView(tus("✕", R.string.kapat, 44, 0xFF3A4A5A, 0xFFFFFFFF, this::stopSelf));

        konum = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        konum.gravity = Gravity.TOP | Gravity.LEFT;
        konum.x = kayit.getInt("x", dp(40));
        konum.y = kayit.getInt("y", dp(40));
        wm.addView(p, konum);
        panel = p;
    }

    private void ayarla(int yeni) {
        n = yeni;
        sayi.setText(String.valueOf(n));
        kayit.edit().putInt("n", n).apply();
    }

    private TextView tus(String s, int aciklama, int en, int arka, int renk, Runnable is) {
        TextView t = yazi(s, 24, renk);
        t.setContentDescription(getString(aciklama));
        t.setBackground(zemin(arka, 12));
        t.setOnClickListener(v -> is.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(en), dp(48));
        lp.leftMargin = dp(6);
        t.setLayoutParams(lp);
        return t;
    }

    private TextView yazi(String s, int boy, int renk) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(boy);
        t.setTextColor(renk);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private GradientDrawable zemin(int renk, int kose) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(renk);
        g.setCornerRadius(dp(kose));
        return g;
    }

    private int dp(int d) {
        return Math.round(d * getResources().getDisplayMetrics().density);
    }

    /** Dokunma tuşa gider; parmak kayarsa panel sürüklenir. */
    private class Suruklenen extends LinearLayout {
        private final int esik = ViewConfiguration.get(getContext()).getScaledTouchSlop();
        private float basX, basY;
        private int ilkX, ilkY;

        Suruklenen(Context c) {
            super(c);
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                basX = e.getRawX();
                basY = e.getRawY();
                ilkX = konum.x;
                ilkY = konum.y;
            }
            return e.getActionMasked() == MotionEvent.ACTION_MOVE
                    && Math.hypot(e.getRawX() - basX, e.getRawY() - basY) > esik;
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                DisplayMetrics ekran = getResources().getDisplayMetrics();
                konum.x = sinirla(ilkX + (int) (e.getRawX() - basX), ekran.widthPixels - getWidth());
                konum.y = sinirla(ilkY + (int) (e.getRawY() - basY), ekran.heightPixels - getHeight());
                wm.updateViewLayout(this, konum);
            } else if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                kayit.edit().putInt("x", konum.x).putInt("y", konum.y).apply();
            }
            return true;
        }

        private int sinirla(int deger, int enFazla) {
            return Math.max(0, Math.min(deger, Math.max(0, enFazla)));
        }
    }
}
