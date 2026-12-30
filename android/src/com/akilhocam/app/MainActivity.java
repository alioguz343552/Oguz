package com.akilhocam.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;

/** Akıl hocam sayfasını telefondaki Claude oturumuyla, uygulama içi sekmede açar. */
public class MainActivity extends Activity {
    private static final String URL = "https://claude.ai/artifact/LHESWwKDEGhAYFoMg622cQ";
    private static final int DEEP = 0xFF08262C;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Bundle extras = new Bundle();
        // Boş oturum, tarayıcıya sayfayı "Custom Tab" olarak açmasını söyler.
        extras.putBinder("android.support.customtabs.extra.SESSION", null);
        extras.putInt("android.support.customtabs.extra.TOOLBAR_COLOR", DEEP);
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(URL)).putExtras(extras);
        try {
            startActivity(intent);
            finish();
        } catch (ActivityNotFoundException e) {
            TextView t = new TextView(this);
            t.setText(R.string.no_browser);
            t.setTextSize(20);
            t.setGravity(Gravity.CENTER);
            t.setPadding(64, 64, 64, 64);
            setContentView(t);
        }
    }
}
