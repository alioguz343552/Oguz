package com.okcozucu;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionConfig;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.*;

/** İzinleri alıp üstte duran servisi başlatır. */
public class AnaEkran extends Activity {
    private TextView yazi;
    private Button dugme;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        int d = (int) (24 * getResources().getDisplayMetrics().density);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL); l.setGravity(Gravity.CENTER_VERTICAL); l.setPadding(d, d, d, d);
        TextView t = new TextView(this);
        t.setText("Ok çözücü"); t.setTextSize(34); t.setTextColor(0xFF2F1C04);
        yazi = new TextView(this);
        yazi.setTextSize(17); yazi.setTextColor(0xFF2F1C04); yazi.setPadding(0, d / 2, 0, d); yazi.setLineSpacing(0, 1.25f);
        dugme = new Button(this); dugme.setAllCaps(false); dugme.setTextSize(18); dugme.setMinHeight(d * 5 / 2);
        dugme.setOnClickListener(v -> bas());
        l.addView(t); l.addView(yazi); l.addView(dugme);
        setContentView(l);
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }

    @Override protected void onResume() { super.onResume(); yenile(); }

    private void yenile() {
        if (UstServis.acik) {
            yazi.setText("Çözücü açık. Oyuna geç ve mavi ÇÖZ düğmesine dokun.\n\nDüğmeyi sürükleyerek taşıyabilirsin. Kapatmak için düğmeye uzun bas.");
            dugme.setText("Kapat");
        } else if (!Settings.canDrawOverlays(this)) {
            yazi.setText("Oyunun üstünde durabilmem için izin gerekiyor. Açılan listede Ok çözücü uygulamasını bulup izni aç, sonra buraya dön.");
            dugme.setText("Üstte durma iznini aç");
        } else {
            yazi.setText("Başlat'a dokununca Android ekranını paylaşmak için onay ister. Tüm ekranı seç.\n\nEkran görüntüsü yalnızca telefonunda okunur; bu uygulamanın internet izni yok.");
            dugme.setText("Başlat");
        }
    }

    private void bas() {
        if (UstServis.acik) { stopService(new Intent(this, UstServis.class)); UstServis.acik = false; yenile(); return; }
        if (!Settings.canDrawOverlays(this)) {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            return;
        }
        MediaProjectionManager m = getSystemService(MediaProjectionManager.class);
        startActivityForResult(Build.VERSION.SDK_INT >= 34
            ? m.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
            : m.createScreenCaptureIntent(), 2);
    }

    @Override protected void onActivityResult(int istek, int sonuc, Intent veri) {
        if (istek != 2 || sonuc != RESULT_OK || veri == null) return;
        startForegroundService(new Intent(this, UstServis.class).putExtra("kod", sonuc).putExtra("veri", veri));
        UstServis.acik = true; yenile();
    }
}
