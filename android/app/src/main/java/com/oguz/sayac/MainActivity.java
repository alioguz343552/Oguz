package com.oguz.sayac;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    private TextView metin;
    private Button dugme;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        int bosluk = (int) (24 * getResources().getDisplayMetrics().density);

        LinearLayout kok = new LinearLayout(this);
        kok.setOrientation(LinearLayout.VERTICAL);
        kok.setGravity(Gravity.CENTER);
        kok.setPadding(bosluk, bosluk, bosluk, bosluk);
        kok.setBackgroundColor(0xFF17212B);

        metin = new TextView(this);
        metin.setTextSize(18);
        metin.setTextColor(0xFFFFFFFF);
        metin.setGravity(Gravity.CENTER);
        metin.setPadding(0, 0, 0, bosluk);
        kok.addView(metin);

        dugme = new Button(this);
        dugme.setTextSize(18);
        dugme.setAllCaps(false);
        dugme.setOnClickListener(v -> tikla());
        kok.addView(dugme, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        setContentView(kok);
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean izin = Settings.canDrawOverlays(this);
        metin.setText(izin ? R.string.aciklama : R.string.izin_gerekli);
        dugme.setText(izin ? R.string.sayaci_ac : R.string.izin_ver);
    }

    private void tikla() {
        if (Settings.canDrawOverlays(this)) {
            startForegroundService(new Intent(this, SayacService.class));
        } else {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
        }
    }
}
