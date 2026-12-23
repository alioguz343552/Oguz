package com.oguz.kilotakibi;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.os.PowerManager;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.webkit.WebViewAssetLoader;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

public class MainActivity extends AppCompatActivity implements SensorEventListener {
    private static final int REQ_STEPS = 1, REQ_LOC = 2, REQ_NOTIF = 3, REQ_TRACK = 4;
    private int pendingTrack = 0;
    private WebView web;
    private SensorManager sensors;
    private Sensor stepSensor;
    private GeolocationPermissions.Callback geoCallback;
    private String geoOrigin;
    private ValueCallback<Uri[]> fileCallback;
    private String pendingBackup;
    private long lastWidget;

    // yedek dosyasını kaydetme ve açma (sistemin dosya seçicisi)
    private final ActivityResultLauncher<String> createDoc =
        registerForActivityResult(new ActivityResultContracts.CreateDocument("application/json"), this::writeBackup);
    private final ActivityResultLauncher<String[]> openDoc =
        registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::readPicked);

    static boolean hasStepPermission(Context c) {
        return Build.VERSION.SDK_INT < 29 ||
            ContextCompat.checkSelfPermission(c, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED;
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        sensors = (SensorManager) getSystemService(SENSOR_SERVICE);
        stepSensor = sensors == null ? null : sensors.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);

        WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this)).build();
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setGeolocationEnabled(true);
        s.setAllowFileAccess(false);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return loader.shouldInterceptRequest(r.getUrl());
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback cb) {
                if (ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                    cb.invoke(origin, true, false);
                } else {
                    geoCallback = cb; geoOrigin = origin;
                    ActivityCompat.requestPermissions(MainActivity.this,
                        new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOC);
                }
            }
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                try { openDoc.launch(new String[]{"application/json", "text/plain", "application/octet-stream", "*/*"}); }
                catch (Exception e) { fileCallback = null; return false; }
                return true;
            }
        });
        web.addJavascriptInterface(new Bridge(), "AndroidSteps");
        setContentView(web);
        web.loadUrl("https://appassets.androidplatform.net/assets/web/index.html");

        WorkManager.getInstance(this).enqueueUniquePeriodicWork("steps",
            ExistingPeriodicWorkPolicy.KEEP,
            new PeriodicWorkRequest.Builder(StepWorker.class, 15, TimeUnit.MINUTES).build());
        Reminders.schedule(this);
        DayEnd.schedule(this);

        if (stepSensor != null && !hasStepPermission(this)) askSteps();
        else askBatteryOnce();
    }

    /** Android 13+: yürüyüş bildirimi görünsün diye bildirim izni (verilmezse kayıt yine çalışır). */
    void askNotif() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
    }

    /** Pil kısıtlaması kalkarsa telefon adım okumasını arka planda durdurmaz. */
    boolean batteryOk() {
        if (Build.VERSION.SDK_INT < 23) return true;
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        return pm == null || pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    void askBattery() {
        if (batteryOk() || Build.VERSION.SDK_INT < 23) return;
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            try { startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); } catch (Exception ignored) { }
        }
    }

    private void askBatteryOnce() {
        if (stepSensor == null || batteryOk()) return;
        android.content.SharedPreferences p = getSharedPreferences("steps", MODE_PRIVATE);
        if (p.getBoolean("askedBattery", false)) return;
        p.edit().putBoolean("askedBattery", true).apply();
        askBattery();
    }

    private void askSteps() {
        if (Build.VERSION.SDK_INT >= 29)
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.ACTIVITY_RECOGNITION}, REQ_STEPS);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (stepSensor != null && hasStepPermission(this))
            sensors.registerListener(this, stepSensor, SensorManager.SENSOR_DELAY_UI);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (sensors != null) sensors.unregisterListener(this);
        StepWidget.updateAll(this);
    }

    @Override public void onSensorChanged(SensorEvent e) {
        StepStore.record(this, e.values[0]);
        long now = System.currentTimeMillis();
        if (now - lastWidget > 60000) { lastWidget = now; StepWidget.updateAll(this); }
    }
    @Override public void onAccuracyChanged(Sensor s, int a) { }

    @Override
    public void onRequestPermissionsResult(int code, @NonNull String[] p, @NonNull int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        boolean ok = r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED;
        if (code == REQ_STEPS && ok) { onResume(); askBatteryOnce(); }
        if (code == REQ_TRACK) {
            if (ok && pendingTrack > 0) { WalkTracker.start(this, pendingTrack == 2); askNotif(); }
            pendingTrack = 0;
        }
        if (code == REQ_LOC && geoCallback != null) { geoCallback.invoke(geoOrigin, ok, false); geoCallback = null; }
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack(); else super.onBackPressed();
    }

    private void writeBackup(Uri uri) {
        boolean ok = false;
        if (uri != null && pendingBackup != null) {
            try (OutputStream o = getContentResolver().openOutputStream(uri, "wt")) {
                o.write(pendingBackup.getBytes(StandardCharsets.UTF_8)); ok = true;
            } catch (Exception ignored) { }
        }
        pendingBackup = null;
        if (uri != null) web.evaluateJavascript("window.kiloBackupSaved&&kiloBackupSaved(" + ok + ")", null);
    }

    private void readPicked(Uri uri) {
        ValueCallback<Uri[]> cb = fileCallback; fileCallback = null;
        if (uri == null) { if (cb != null) cb.onReceiveValue(null); return; }
        // dosyanın metnini doğrudan sayfaya veriyoruz; içerik sağlayıcı adresleri WebView'de okunamayabilir
        if (cb != null) cb.onReceiveValue(null);
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192]; int n;
            while ((n = in.read(buf)) > 0 && bo.size() < 20_000_000) bo.write(buf, 0, n);
            String txt = bo.toString("UTF-8");
            web.evaluateJavascript("window.kiloRestore&&kiloRestore(" + JSONObject.quote(txt) + ")", null);
        } catch (Exception e) {
            web.evaluateJavascript("window.kiloBackupSaved&&document.getElementById('bkMsg')&&(document.getElementById('bkMsg').textContent='Dosya açılamadı.')", null);
        }
    }

    /** index.html bu nesneyi window.AndroidSteps olarak görür. */
    private class Bridge {
        @JavascriptInterface public boolean available() { return stepSensor != null; }
        @JavascriptInterface public boolean permitted() { return hasStepPermission(MainActivity.this); }
        @JavascriptInterface public void requestPermission() { runOnUiThread(MainActivity.this::askSteps); }
        @JavascriptInterface public String history() { return StepStore.history(MainActivity.this); }
        @JavascriptInterface public boolean canTrack() { return true; }
        /** Yürüyüş kaydı: izin yoksa önce konum izni istenir, sonra servis başlar. */
        @JavascriptInterface public void startTrack(boolean reset) {
            runOnUiThread(() -> {
                if (WalkTracker.hasLocation(MainActivity.this)) { WalkTracker.start(MainActivity.this, reset); askNotif(); }
                else {
                    pendingTrack = reset ? 2 : 1;
                    ActivityCompat.requestPermissions(MainActivity.this,
                        new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_TRACK);
                }
            });
        }
        @JavascriptInterface public String trackState() { return WalkTracker.state(MainActivity.this); }
        @JavascriptInterface public String stopTrack() { return WalkTracker.stop(MainActivity.this); }
        @JavascriptInterface public boolean batteryOk() { return MainActivity.this.batteryOk(); }
        @JavascriptInterface public void askBattery() { runOnUiThread(MainActivity.this::askBattery); }
        @JavascriptInterface public void setSteps(String day, int steps) {
            if (day != null && day.matches("\\d{4}-\\d{2}-\\d{2}")) StepStore.set(MainActivity.this, day, steps);
            StepWidget.updateAll(MainActivity.this);
        }

        @JavascriptInterface public void exportBackup(String json, String name) {
            pendingBackup = json;
            runOnUiThread(() -> createDoc.launch(name));
        }
        @JavascriptInterface public void setReminders(String json) {
            getSharedPreferences("rem", MODE_PRIVATE).edit().putString("cfg", json).apply();
            Reminders.schedule(MainActivity.this);
            try {
                JSONObject o = new JSONObject(json);
                if ((o.optBoolean("w") || o.optBoolean("su")) && Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                    runOnUiThread(() -> ActivityCompat.requestPermissions(MainActivity.this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF));
            } catch (Exception ignored) { }
        }
        @JavascriptInterface public void setSummary(String json) {
            getSharedPreferences("widget", MODE_PRIVATE).edit().putString("sum", json).putString("day", StepStore.today()).apply();
            StepWidget.updateAll(MainActivity.this);
        }
    }
}
