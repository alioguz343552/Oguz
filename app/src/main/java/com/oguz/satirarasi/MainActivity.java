package com.oguz.satirarasi;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.AtomicFile;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Arayüz assets/index.html içindedir; bu sınıf ona ağ, depolama ve pano erişimi verir. */
public class MainActivity extends Activity {
    private WebView web;
    private SecretStore secrets;
    private AtomicFile dataFile;
    private volatile ApiClient active;
    private boolean destroyed;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        secrets = new SecretStore(this);
        dataFile = new AtomicFile(new File(getFilesDir(), "data.json"));

        web = new WebView(this);
        web.setBackgroundColor(getColor(R.color.bg));
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setDefaultFocusHighlightEnabled(false);
        web.getSettings().setJavaScriptEnabled(true);
        web.addJavascriptInterface(new Bridge(), "Native");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return true; // Sayfa uygulamanın dışına çıkamaz.
            }

            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                // Bellek yetersizliğinde sayfa süreci kapanabilir; uygulama çökmesin, yeniden açılsın.
                recreate();
                return true;
            }
        });

        FrameLayout root = new FrameLayout(this);
        root.addView(web);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets i = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return WindowInsets.CONSUMED;
            }
            v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        setContentView(root);
        web.loadUrl("file:///android_asset/index.html");
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("App.back()", handled -> {
            if (!"true".equals(handled)) finish();
        });
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        ApiClient c = active;
        if (c != null) new Thread(c::cancel).start();
        web.destroy();
        super.onDestroy();
    }

    private void js(String call) {
        runOnUiThread(() -> {
            if (!destroyed) web.evaluateJavascript(call, null);
        });
    }

    private final class Bridge {
        @JavascriptInterface
        public boolean isDark() {
            return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;
        }

        @JavascriptInterface
        public String load() {
            try {
                return new String(dataFile.readFully(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                return ""; // İlk açılış
            }
        }

        @JavascriptInterface
        public boolean save(String json) {
            FileOutputStream out = null;
            try {
                out = dataFile.startWrite();
                out.write(json.getBytes(StandardCharsets.UTF_8));
                dataFile.finishWrite(out);
                return true;
            } catch (IOException e) {
                if (out != null) dataFile.failWrite(out);
                return false;
            }
        }

        @JavascriptInterface
        public boolean hasKey() {
            return secrets.has();
        }

        @JavascriptInterface
        public boolean setKey(String key) {
            try {
                if (key.isEmpty()) secrets.clear();
                else secrets.save(key);
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public void copy(String text) {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("Cevap", text));
        }

        @JavascriptInterface
        public void share(String text) {
            Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, text);
            startActivity(Intent.createChooser(send, "Şununla analiz et"));
        }

        @JavascriptInterface
        public void openKeyPage() {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://platform.claude.com/settings/keys")));
            } catch (android.content.ActivityNotFoundException ignored) {
                // Tarayıcı yok; adres ekranda da yazıyor.
            }
        }

        @JavascriptInterface
        public void send(int id, String body) {
            String key = secrets.load();
            if (key == null) {
                js("App.onError(" + id + ",401,'')");
                return;
            }
            ApiClient client = new ApiClient(ApiClient.ENDPOINT);
            active = client;
            new Thread(() -> client.send(key, body, new ApiClient.Listener() {
                @Override
                public void onData(String json) {
                    js("App.onData(" + id + "," + JSONObject.quote(json) + ")");
                }

                @Override
                public void onEnd() {
                    js("App.onEnd(" + id + ")");
                }

                @Override
                public void onError(int status, String errorBody) {
                    js("App.onError(" + id + "," + status + "," + JSONObject.quote(errorBody) + ")");
                }
            })).start();
        }

        @JavascriptInterface
        public void cancel() {
            ApiClient c = active;
            if (c != null) c.cancel();
        }
    }
}
