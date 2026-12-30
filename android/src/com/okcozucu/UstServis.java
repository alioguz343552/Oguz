package com.okcozucu;

import android.app.*;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.*;
import android.util.DisplayMetrics;
import android.view.*;
import android.widget.TextView;
import android.widget.Toast;
import java.nio.ByteBuffer;

/** Oyunun üstünde duran düğme ve çözüm çizimi. Dokunuşlar çizimin içinden oyuna geçer. */
public class UstServis extends Service {
    static volatile boolean acik;
    private static final int[] HAMLE = {1, 5, 10, 20, 9999}, RENK = {0xFF0F7FDC, 0xFFE0218A, 0xFFE8590C, 0xFF7B3FE4}, BOY = {46, 58, 72};
    private static final float[] BELIRGIN = {0.5f, 0.65f, 0.78f}; // Android 12+: 0.8 üstünde dokunuşlar oyuna geçmez
    private int hamle, renk; private boolean oto, titre; private float yogun;
    private WindowManager.LayoutParams cp; private View menu;
    private android.content.SharedPreferences.OnSharedPreferenceChangeListener dinle;

    private final Handler ana = new Handler(Looper.getMainLooper());
    private HandlerThread is; private Handler arka;
    private WindowManager wm;
    private MediaProjection yansit; private VirtualDisplay ekran; private ImageReader okuyucu;
    private Image sonKare; // yalnızca arka iş parçacığı kullanır
    private int W, H;
    private TextView dugme; private Cizim cizim; private WindowManager.LayoutParams dp;
    private boolean etkin, mesgul, tekrar;
    private Cozucu.Sonuc plan; private int adim; // plan.sira içinde sıradaki hamle
    private int teyit; // gerçekten çıktığı görülen hamle sayısı
    private long sonDokunus; private int bozuk;
    private volatile int kareNo; private int yoklanan = -1;
    private volatile Cozucu.Izgara izgara;
    private volatile int tur; // eski işlerin sonucunu yok saymak için

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int f, int id) {
        if (yansit != null) return START_NOT_STICKY;
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("k", "Çözücü açık", NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, "k").setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("Ok çözücü açık").setContentText("Menü için ÇÖZ düğmesine uzun bas")
            .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, AnaEkran.class), PendingIntent.FLAG_IMMUTABLE)).build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        else startForeground(1, n);
        Intent veri = i == null ? null : (Intent) i.getParcelableExtra("veri");
        if (veri == null) { stopSelf(); return START_NOT_STICKY; }

        acik = true;
        wm = getSystemService(WindowManager.class);
        is = new HandlerThread("cozucu"); is.start(); arka = new Handler(is.getLooper());
        yansit = getSystemService(MediaProjectionManager.class).getMediaProjection(i.getIntExtra("kod", 0), veri);
        yansit.registerCallback(new MediaProjection.Callback() { @Override public void onStop() { stopSelf(); } }, ana);
        DisplayMetrics m = new DisplayMetrics();
        getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(m);
        W = m.widthPixels; H = m.heightPixels;
        okuyucu = ImageReader.newInstance(W, H, PixelFormat.RGBA_8888, 3);
        okuyucu.setOnImageAvailableListener(r -> {
            Image k = r.acquireLatestImage(); if (k == null) return;
            if (sonKare != null) sonKare.close();
            sonKare = k; kareNo++;
        }, arka);
        ekran = yansit.createVirtualDisplay("cozucu", W, H, m.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, okuyucu.getSurface(), null, null);
        yogun = m.density; pencereler(m.density);
        dinle = (p, k) -> ayarla(); Ayar.depo(this).registerOnSharedPreferenceChangeListener(dinle);
        return START_NOT_STICKY;
    }

    private void pencereler(float d) {
        int tip = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        cizim = new Cizim();
        cp = new WindowManager.LayoutParams(W, H, tip,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT);
        cp.gravity = Gravity.TOP | Gravity.LEFT;
        cp.alpha = BELIRGIN[Ayar.BELIRGIN.al(this)];
        if (Build.VERSION.SDK_INT >= 28) cp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        if (Build.VERSION.SDK_INT >= 30) cp.setFitInsetsTypes(0);
        wm.addView(cizim, cp);

        dugme = new TextView(this);
        dugme.setGravity(Gravity.CENTER); dugme.setTextColor(Color.WHITE); dugme.setTextSize(15); dugme.setTypeface(Typeface.DEFAULT_BOLD);
        int b = (int) (BOY[Ayar.BOY.al(this)] * d);
        dp = new WindowManager.LayoutParams(b, b, tip, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT);
        dp.gravity = Gravity.TOP | Gravity.LEFT; dp.x = W - b - (int) (12 * d); dp.y = (int) (H * 0.17);
        dugme.setOnTouchListener(new Surukle(ViewConfiguration.get(this).getScaledTouchSlop()));
        ayarla(); wm.addView(dugme, dp);
    }

    private void ayarla() {
        hamle = HAMLE[Ayar.HAMLE.al(this)]; renk = RENK[Ayar.RENK.al(this)];
        oto = Ayar.OTO.al(this) == 1; titre = Ayar.TITRE.al(this) == 1;
        cp.alpha = BELIRGIN[Ayar.BELIRGIN.al(this)]; dp.width = dp.height = (int) (BOY[Ayar.BOY.al(this)] * yogun);
        if (cizim.isAttachedToWindow()) wm.updateViewLayout(cizim, cp);
        if (dugme.isAttachedToWindow()) wm.updateViewLayout(dugme, dp);
        yaz(); cizim.invalidate();
        if (etkin && plan == null) bekle();
    }

    private void menuKapat() { if (menu != null) { wm.removeView(menu); menu = null; } }

    private void menuAc() {
        menuKapat();
        android.widget.LinearLayout l = new android.widget.LinearLayout(this); l.setOrientation(android.widget.LinearLayout.VERTICAL);
        GradientDrawable g = new GradientDrawable(); g.setColor(0xFFF5EDDA); g.setCornerRadius(14 * yogun); g.setStroke((int) yogun, 0xFF2F1C04); l.setBackground(g);
        secenek(l, "Tahtayı yeniden oku", () -> { etkin = true; yaz(); coz(true); });
        secenek(l, "Bir hamle geri", () -> { if (plan != null && adim > 0) { ana.removeCallbacks(denetle); adim--; teyit = Math.min(teyit, adim); cizim.goster(plan, adim); yaz(); } });
        secenek(l, "Ayarlar", () -> startActivity(new Intent(this, AnaEkran.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        secenek(l, "Uygulamayı kapat", this::stopSelf);
        int en = (int) (220 * yogun), boy = (int) (208 * yogun);
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(en, WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.x = Math.max(0, Math.min(W - en, dp.x + dp.width - en)); p.y = Math.max(0, Math.min(H - boy - dp.height, dp.y + dp.height));
        l.setOnTouchListener((v, e) -> { if (e.getActionMasked() == MotionEvent.ACTION_OUTSIDE) ana.post(this::menuKapat); return false; });
        menu = l; wm.addView(l, p);
    }

    private void secenek(android.widget.LinearLayout l, String ad, Runnable is) {
        TextView t = new TextView(this); t.setText(ad); t.setTextSize(17); t.setTextColor(0xFF2F1C04); t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding((int) (18 * yogun), 0, (int) (18 * yogun), 0); t.setOnClickListener(v -> { menuKapat(); is.run(); });
        l.addView(t, new android.widget.LinearLayout.LayoutParams(-1, (int) (52 * yogun)));
    }

    /** Plan yokken (seviye bitti, reklam, geçiş) arada bir ekrana bakar; yeni tahta gelince çözer. */
    private final Runnable yokla = () -> {
        if (!etkin || !oto || plan != null || mesgul) return;
        final int t = tur;
        if (kareNo == yoklanan) { bekle(); return; } // ekran değişmediyse pil harcama
        yoklanan = kareNo;
        arka.post(() -> {
            boolean v = false;
            try { int[] px = kare(); if (px != null) { Cozucu.Sonuc s = Cozucu.coz(px, W, H, null); v = tahtaMi(s) && s.oklar.size() >= 4; } } catch (RuntimeException e) { }
            final boolean var = v; ana.post(() -> { if (t != tur || !etkin || plan != null || mesgul) return; if (var) coz(false); else bekle(); });
        });
    };
    private void bekle() { ana.removeCallbacks(yokla); if (oto) ana.postDelayed(yokla, 2000); }
    private static boolean tahtaMi(Cozucu.Sonuc s) { return s != null && !s.sira.isEmpty() && s.izgara.guc > 0.8 && s.atlanan <= s.oklar.size(); }

    private void yaz() {
        int kalan = plan == null ? 0 : plan.oklar.size() - adim;
        float o = dp.width / (58 * yogun); // etkinken altta kalan ok sayısı yazar
        dugme.setText(!etkin ? "ÇÖZ" : plan == null ? "GİZLE" : "GİZLE\n" + kalan); dugme.setTextSize((etkin ? 12 : 16) * o);
        GradientDrawable g = new GradientDrawable(); g.setShape(GradientDrawable.OVAL); g.setColor(etkin ? 0xFF2F1C04 : renk);
        g.setStroke(4, Color.WHITE); dugme.setBackground(g);
    }

    private final class Surukle implements View.OnTouchListener {
        private final int esik; private float bx, by; private int px, py; private boolean suruk, uzun;
        private final Runnable kapat = () -> { uzun = true; dugme.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); menuAc(); };
        Surukle(int e) { esik = e; }
        @Override public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_OUTSIDE: // oyuna dokunuldu
                    if (etkin && menu == null) dokunuldu();
                    return false;
                case MotionEvent.ACTION_DOWN:
                    bx = e.getRawX(); by = e.getRawY(); px = dp.x; py = dp.y; suruk = uzun = false; ana.postDelayed(kapat, 500); break;
                case MotionEvent.ACTION_MOVE:
                    if (!suruk && Math.hypot(e.getRawX() - bx, e.getRawY() - by) > esik) { suruk = true; ana.removeCallbacks(kapat); }
                    if (suruk) { dp.x = px + (int) (e.getRawX() - bx); dp.y = py + (int) (e.getRawY() - by); wm.updateViewLayout(dugme, dp); }
                    break;
                case MotionEvent.ACTION_CANCEL: ana.removeCallbacks(kapat); break;
                case MotionEvent.ACTION_UP:
                    ana.removeCallbacks(kapat);
                    if (menu != null && !uzun) { menuKapat(); break; }
                    if (!suruk && !uzun) { etkin = !etkin; yaz(); if (etkin) coz(true); else { tur++; mesgul = false; birak(); dugme.setVisibility(View.VISIBLE); yaz(); } }
            }
            return true;
        }
    }

    private void birak() { plan = null; tekrar = false; ana.removeCallbacks(denetle); ana.removeCallbacks(tazele); ana.removeCallbacks(yokla); cizim.goster(null, 0); }

    private final Runnable tazele = () -> { if (etkin) coz(false); };

    /**
     * Mavi oka dokunulduğu varsayılır ve sıradaki hamle hemen gösterilir. Okun gerçekten
     * çıktığını denetle() arkada, çizimi gizlemeden doğrular.
     */
    private void dokunuldu() {
        sonDokunus = SystemClock.uptimeMillis();
        if (mesgul) { tekrar = true; return; }
        if (plan == null) { ana.removeCallbacks(tazele); ana.postDelayed(tazele, 500); return; }
        if (adim < plan.sira.size()) { adim++; bozuk = 0; }
        cizim.goster(plan, adim); yaz();
        ana.removeCallbacks(denetle); ana.postDelayed(denetle, 150);
    }

    private final Runnable denetle = () -> {
        final Cozucu.Sonuc p = plan; final int a = adim, t = teyit; final boolean[] ortu = cizim.ortulu();
        if (p != null) arka.post(() -> { final int s = bak(p, t, a, ortu); ana.post(() -> karar(p, a, s)); });
    };

    private void karar(Cozucu.Sonuc p, int a, int s) {
        if (!etkin || mesgul || p != plan || a != adim) return; // bu arada yeni dokunuş oldu
        long gecen = SystemClock.uptimeMillis() - sonDokunus;
        bozuk = s < 0 ? bozuk + 1 : 0;
        if (s >= 0) teyit = s;
        if (teyit == a && s >= 0) { if (a == p.sira.size()) { ana.removeCallbacks(tazele); ana.postDelayed(tazele, 300); } return; }
        // Tahta kaydı ya da ok çıkmadı: baştan oku
        if (bozuk >= 3 || gecen > 1300) {
            if (titre && s >= 0) { // tahta yerinde ama ok çıkmadı: büyük olasılıkla başka yere dokunuldu
                Vibrator v = getSystemService(Vibrator.class); if (v != null) v.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE));
            }
            coz(false);
        } else ana.postDelayed(denetle, 100);
    }

    /**
     * Ekrana yalnızca birkaç noktadan bakar. Çıkması beklenen oklar gittiyse yeni teyit sayısını,
     * kalması gereken oklar yerinde değilse -1 döndürür. Çizimimizin örttüğü noktalara bakılmaz.
     */
    private int bak(Cozucu.Sonuc p, int teyit, int adim, boolean[] ortu) {
        Image k = sonKare; if (k == null) return teyit;
        try {
            Image.Plane pl = k.getPlanes()[0]; ByteBuffer b = pl.getBuffer(); int sa = pl.getRowStride(), ps = pl.getPixelStride();
            int[] dolu = new int[p.sira.size()], n = new int[p.sira.size()];
            for (int i = teyit; i < dolu.length; i++) {
                int[][] y = p.oklar.get(p.sira.get(i)).yol;
                for (int j = 1; j < y.length; j++) {
                    if (ortuluMu(ortu, y[j]) || ortuluMu(ortu, y[j - 1])) continue;
                    int X = (int) Math.round(p.izgara.x + (y[j][1] + y[j - 1][1]) * p.izgara.p / 2), Y = (int) Math.round(p.izgara.y + (y[j][0] + y[j - 1][0]) * p.izgara.p / 2);
                    if (X < 0 || Y < 0 || X >= W || Y >= H) continue;
                    int o = Y * sa + X * ps, q = (b.get(o) & 255) << 16 | (b.get(o + 1) & 255) << 8 | b.get(o + 2) & 255;
                    n[i]++; if (Cozucu.farkli(q, p.zemin)) dolu[i]++;
                }
            }
            int kalan = 0, yerinde = 0;
            for (int i = adim; i < n.length; i++) if (n[i] > 0) { kalan++; if (dolu[i] * 10 >= n[i] * 8) yerinde++; }
            if (kalan - yerinde > kalan / 20) return -1; // yerinden oynayan ok var
            // Tamamı çizimin veya düğmenin altında kalan ok (n=0) çıkmış sayılır
            int t = teyit; while (t < adim && dolu[t] == 0) t++;
            return t;
        } catch (RuntimeException e) { return teyit; }
    }

    private static boolean ortuluMu(boolean[] o, int[] p) { int i = p[0] * 512 + p[1]; return i < 0 || i >= o.length || o[i]; }

    /** Kendi çizimimiz görüntüye girmesin diye önce gizlenir, sonra ekran okunur. */
    private void coz(boolean elle) {
        if (mesgul) return;
        birak(); mesgul = true; int t = ++tur, no = kareNo;
        dugme.setVisibility(View.INVISIBLE);
        arka.postDelayed(() -> dene(t, elle, 0, no, null), 100);
    }

    /** Ok kayarken okumamak için art arda iki kare aynı olana kadar bekler, sonra bir kez çözer. */
    private void dene(int t, boolean elle, int kac, int no, int[] onceki) {
        if (t != tur) return;
        int[] px = null; Cozucu.Sonuc s = null; String hata = null;
        try { if (kareNo != no || kac > 6) px = kare(); } catch (RuntimeException e) { hata = String.valueOf(e); }
        if (kac < 25 && !ayni(px, onceki)) { final int[] p = px; arka.postDelayed(() -> dene(t, elle, kac + 1, no, p), 60); return; }
        ana.post(() -> { if (acik && t == tur) dugme.setVisibility(View.VISIBLE); });
        try { if (px != null) s = Cozucu.coz(px, W, H, izgara); } catch (RuntimeException e) { hata = String.valueOf(e); }
        final Cozucu.Sonuc r = s; final String h = hata;
        ana.post(() -> bitti(t, elle, r, h));
    }

    /** Tahta bölgesinde beş binde birden az piksel değiştiyse ekran durmuştur. */
    private boolean ayni(int[] a, int[] b) {
        if (a == null || b == null) return false;
        int fark = 0, n = 0;
        for (int y = H * 16 / 100; y < H * 95 / 100; y += 3) for (int x = 0; x < W; x += 3, n++) if (a[y * W + x] != b[y * W + x]) fark++;
        return fark * 5000L < n;
    }

    private void bitti(int t, boolean elle, Cozucu.Sonuc s, String hata) {
        if (t != tur || !acik) return;
        mesgul = false; dugme.setVisibility(View.VISIBLE);
        boolean var = tahtaMi(s);
        if (var) { izgara = s.izgara; plan = s; adim = teyit = bozuk = 0; cizim.goster(s, 0); }
        if (elle && !var) etkin = false;
        yaz(); if (etkin && !var) bekle();
        if (tekrar) { tekrar = false; ana.postDelayed(tazele, 300); }
        if (elle && !var) {
            Toast.makeText(this, hata != null ? "Okunamadı: " + hata : s == null ? "Ekran görüntüsü alınamadı, tekrar dene" : "Bu ekranda çıkabilecek ok bulamadım", Toast.LENGTH_LONG).show();
        } else if (elle && s.sira.size() < s.oklar.size())
            Toast.makeText(this, (s.oklar.size() - s.sira.size()) + " ok çözülemedi. Tahtanın tamamı ekranda mı?", Toast.LENGTH_LONG).show();
        if (elle && var) for (Cozucu.Boru b : s.borular) if (!b.okundu) { Toast.makeText(this, "Bir borunun sayısını okuyamadım, 1 saydım", Toast.LENGTH_LONG).show(); break; }
    }

    private int[] kare() {
        Image k = sonKare; if (k == null) return null;
        Image.Plane p = k.getPlanes()[0]; ByteBuffer b = p.getBuffer(); int adim = p.getRowStride(), ps = p.getPixelStride();
        int[] px = new int[W * H], satir = new int[W];
        if (ps != 4) throw new IllegalStateException("piksel biçimi");
        b.order(java.nio.ByteOrder.LITTLE_ENDIAN);
        for (int y = 0; y < H; y++) {
            b.position(y * adim); b.asIntBuffer().get(satir, 0, W);
            for (int x = 0, o = y * W; x < W; x++) { int q = satir[x]; px[o + x] = 0xFF000000 | (q & 255) << 16 | q & 0xFF00 | q >> 16 & 255; }
        }
        return px;
    }

    @Override public void onDestroy() {
        if (dinle != null) Ayar.depo(this).unregisterOnSharedPreferenceChangeListener(dinle);
        if (menu != null) menuKapat();
        acik = false; tur++; ana.removeCallbacksAndMessages(null);
        if (dugme != null) { wm.removeView(dugme); wm.removeView(cizim); }
        if (ekran != null) ekran.release();
        if (yansit != null) yansit.stop();
        if (arka != null) arka.post(() -> { if (sonKare != null) sonKare.close(); okuyucu.close(); is.quitSafely(); });
        super.onDestroy();
    }

    private final class Cizim extends View {
        private Cozucu.Sonuc s; private final Paint k = new Paint(Paint.ANTI_ALIAS_FLAG); private final int[] yer = new int[2];
        Cizim() { super(UstServis.this); }
        private java.util.List<int[]> iz; private int bas;
        void goster(Cozucu.Sonuc y, int a) {
            s = y != null && a < y.sira.size() ? y : null; bas = a;
            if (s != null) iz = Cozucu.cikisYolu(s, a);
            invalidate();
        }
        /** Çizimin örttüğü ızgara noktaları (satır * 512 + sütun) */
        boolean[] ortulu() {
            boolean[] o = new boolean[512 * 512]; Cozucu.Sonuc z = plan; if (z == null) return o;
            double p = z.izgara.p; int[] b = new int[2]; dugme.getLocationOnScreen(b); // düğmenin altı da görünmez
            for (int r = (int) Math.floor((b[1] - z.izgara.y) / p); r <= (b[1] + dp.height - z.izgara.y) / p + 1; r++)
                for (int c = (int) Math.floor((b[0] - z.izgara.x) / p); c <= (b[0] + dp.width - z.izgara.x) / p + 1; c++) isaret(o, new int[]{r, c}, 0);
            if (s == null) return o;
            for (int[] q : iz) isaret(o, q, 0);
            for (int[] q : s.oklar.get(s.sira.get(bas)).yol) isaret(o, q, 0);
            for (int i = bas; i < Math.min(bas + hamle, s.sira.size()); i++) isaret(o, s.oklar.get(s.sira.get(i)).yol[0], i == bas ? 1 : 0);
            return o;
        }
        private void isaret(boolean[] o, int[] q, int g) {
            for (int r = q[0] - g; r <= q[0] + g; r++) for (int c = q[1] - g; c <= q[1] + g; c++) if (r >= 0 && c >= 0 && r < 512 && c < 512) o[r * 512 + c] = true;
        }
        private float X(double c) { return (float) (s.izgara.x + c * s.izgara.p); }
        private float Y(double r) { return (float) (s.izgara.y + r * s.izgara.p); }

        @Override protected void onDraw(Canvas c) {
            if (s == null) return;
            getLocationOnScreen(yer); c.translate(-yer[0], -yer[1]);
            float p = (float) s.izgara.p; int n = Math.min(hamle, s.sira.size() - bas);
            for (int i = n - 1; i >= 0; i--) {
                Cozucu.Ok o = s.oklar.get(s.sira.get(bas + i)); int[] b = o.bas(), d = o.yon();
                k.setStyle(Paint.Style.STROKE); k.setStrokeJoin(Paint.Join.ROUND); k.setStrokeCap(Paint.Cap.ROUND);
                if (i == 0) {
                    k.setColor(renk); k.setStrokeWidth(p * 0.16f); k.setPathEffect(new DashPathEffect(new float[]{p * 0.3f, p * 0.45f}, 0));
                    Path cik = new Path(); cik.moveTo(X(b[1]), Y(b[0]));
                    for (int[] q : iz) cik.lineTo(X(q[1]), Y(q[0])); // borudan geçiyorsa borunun içinden
                    k.setStrokeWidth(p * 0.2f); c.drawPath(cik, k); k.setPathEffect(null);
                    k.setStrokeWidth(p * 0.42f);
                    Path y = new Path(); y.moveTo(X(o.yol[0][1]), Y(o.yol[0][0])); for (int[] q : o.yol) y.lineTo(X(q[1]), Y(q[0])); c.drawPath(y, k);
                    k.setStyle(Paint.Style.FILL); float x = X(b[1]), yy = Y(b[0]);
                    Path u = new Path(); u.moveTo(x + d[1] * p * .7f, yy + d[0] * p * .7f);
                    u.lineTo(x - d[1] * p * .15f + d[0] * p * .5f, yy - d[0] * p * .15f + d[1] * p * .5f);
                    u.lineTo(x - d[1] * p * .15f - d[0] * p * .5f, yy - d[0] * p * .15f - d[1] * p * .5f); c.drawPath(u, k);
                }
                float x = X(o.yol[0][1]), y = Y(o.yol[0][0]), q = Math.max(p * 0.5f, W * (i == 0 ? 0.024f : 0.018f));
                k.setStyle(Paint.Style.FILL); k.setColor(i == 0 ? renk : 0xFFFFD23F); c.drawCircle(x, y, q, k);
                k.setColor(i == 0 ? Color.WHITE : 0xFF2F1C04); k.setTextAlign(Paint.Align.CENTER); k.setTypeface(Typeface.DEFAULT_BOLD);
                k.setTextSize(q * (i < 9 ? 1.4f : i < 99 ? 1.2f : 0.95f)); c.drawText(String.valueOf(i + 1), x, y + q * 0.5f, k);
            }
        }
    }
}
