package com.oguz.bahissim;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public class MainActivity extends Activity {
    private static final int DOSYA_SEC = 7;
    private WebView web;
    private ValueCallback<Uri[]> dosyaCb;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.parseColor("#0E3B2E"));
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (dosyaCb != null) dosyaCb.onReceiveValue(null);
                dosyaCb = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                try {
                    startActivityForResult(Intent.createChooser(i, "CSV dosyası seç"), DOSYA_SEC);
                } catch (Exception e) {
                    dosyaCb = null;
                    return false;
                }
                return true;
            }
        });
        web.addJavascriptInterface(new Kopru(), "Android");
        web.setBackgroundColor(Color.parseColor("#0B1F18"));
        web.loadUrl("file:///android_asset/index.html");
        setContentView(web);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req != DOSYA_SEC || dosyaCb == null) { super.onActivityResult(req, res, data); return; }
        Uri[] sonuc = null;
        if (res == RESULT_OK && data != null) {
            if (data.getClipData() != null) {
                int n = data.getClipData().getItemCount();
                sonuc = new Uri[n];
                for (int k = 0; k < n; k++) sonuc[k] = data.getClipData().getItemAt(k).getUri();
            } else if (data.getData() != null) {
                sonuc = new Uri[]{data.getData()};
            }
        }
        dosyaCb.onReceiveValue(sonuc);
        dosyaCb = null;
    }

    /** JavaScript'ten çağrılan yardımcılar. */
    class Kopru {
        @JavascriptInterface
        public void indir(final String adres, final String id) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    boolean ok = false;
                    String metin;
                    try {
                        metin = getir(adres, 0);
                        ok = true;
                    } catch (Exception e) {
                        metin = e.getClass().getSimpleName() + ": " + e.getMessage();
                    }
                    final String js = "window.indirSonuc(" + JSONObject.quote(id) + "," + ok + "," + JSONObject.quote(metin) + ")";
                    web.post(new Runnable() {
                        @Override
                        public void run() { web.evaluateJavascript(js, null); }
                    });
                }
            }).start();
        }

        @JavascriptInterface
        public void paylas(final String metin) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    Intent i = new Intent(Intent.ACTION_SEND);
                    i.setType("text/plain");
                    i.putExtra(Intent.EXTRA_TEXT, metin);
                    startActivity(Intent.createChooser(i, "Yedeği paylaş"));
                }
            });
        }
    }

    private static String getir(String adres, int yonlendirme) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(adres).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) BahisSimulatoru");
        int kod = c.getResponseCode();
        if ((kod == 301 || kod == 302 || kod == 307 || kod == 308) && yonlendirme < 4) {
            String yeni = c.getHeaderField("Location");
            c.disconnect();
            return getir(new URL(new URL(adres), yeni).toString(), yonlendirme + 1);
        }
        if (kod != 200) throw new Exception("HTTP " + kod);
        InputStream in = c.getInputStream();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] b = new byte[16384];
        int n;
        while ((n = in.read(b)) > 0) out.write(b, 0, n);
        in.close();
        c.disconnect();
        return out.toString("ISO-8859-1");
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("window.geriTusu && window.geriTusu()", v -> {
            if (!"true".equals(v)) MainActivity.super.onBackPressed();
        });
    }
}
