package com.okcozucu;

import java.util.*;

/** cozucu.js dosyasının Java karşılığı. Android'e bağımlı değildir, bilgisayarda da denenebilir. */
public final class Cozucu {
    public static final class Izgara { public double p, x, y, guc; }
    public static final class Ok {
        public int[][] yol; // kuyruktan başa {satır, sütun}
        public int[] bas() { return yol[yol.length - 1]; }
        public int[] yon() { int[] a = yol[yol.length - 2], b = bas(); return new int[]{b[0] - a[0], b[1] - a[1]}; }
    }
    public static final class Sonuc {
        public List<Ok> oklar = new ArrayList<>();
        public List<Integer> sira = new ArrayList<>();
        public Izgara izgara;
        public int atlanan;
        /** İki karenin aynı tahtayı gösterip göstermediğini anlamak için */
        public String imza() {
            StringBuilder s = new StringBuilder();
            for (Ok o : oklar) s.append(Arrays.deepToString(o.yol));
            if (izgara != null) s.append(Math.round(izgara.p)).append(',').append(Math.round(izgara.x)).append(',').append(Math.round(izgara.y));
            return s.toString();
        }
    }

    private final byte[] m;
    private final int W, H, y0, y1;
    private double[] hx, hy;
    private Izgara g;

    private Cozucu(int[] px, int W, int H) {
        this.W = W; this.H = H;
        boolean tel = (double) H / W > 1.6;
        y0 = tel ? (int) Math.round(H * 0.16) : 0;
        y1 = tel ? (int) Math.round(H * 0.95) : H;
        m = maskele(px);
    }

    /** px: ARGB pikseller. onceki: az ok kaldığında kullanılacak son ızgara (null olabilir). */
    public static Sonuc coz(int[] px, int W, int H, Izgara onceki) {
        Cozucu c = new Cozucu(px, W, H);
        c.sayimYap();
        Sonuc s = c.oku(c.izgaraBul());
        if (s.oklar.size() < 8 && onceki != null) {
            Izgara e = c.oturt(onceki.p);
            Sonuc t = c.oku(e);
            if (e.guc > 0.85 && t.oklar.size() >= s.oklar.size() && t.atlanan <= s.atlanan) s = t;
        }
        s.sira = sirala(s.oklar, new int[]{0, 0});
        return s;
    }

    private byte[] maskele(int[] d) {
        int[][] say = new int[4096][4];
        for (int y = 0; y < H; y += 7) for (int x = 0; x < W; x += 7) {
            int q = d[y * W + x], r = q >> 16 & 255, gr = q >> 8 & 255, b = q & 255;
            int[] s = say[(r >> 4) << 8 | (gr >> 4) << 4 | b >> 4];
            s[0]++; s[1] += r; s[2] += gr; s[3] += b;
        }
        int[] s = say[0];
        for (int[] t : say) if (t[0] > s[0]) s = t;
        int R = s[1] / s[0], G = s[2] / s[0], B = s[3] / s[0];
        byte[] o = new byte[W * H];
        for (int i = 0; i < o.length; i++) {
            int q = d[i];
            if (Math.abs((q >> 16 & 255) - R) + Math.abs((q >> 8 & 255) - G) + Math.abs((q & 255) - B) > 80) o[i] = 1;
        }
        return o;
    }

    private void sayimYap() {
        double kalin = Math.max(4, W * 0.014);
        hx = new double[2 * W]; hy = new double[2 * H];
        for (int y = y0; y < y1; y++) for (int x = 0, b = -1; x <= W; x++) {
            boolean v = x < W && m[y * W + x] != 0;
            if (v && b < 0) b = x;
            if (!v && b >= 0) { if (x - b <= kalin && x - b > 1) hx[b + x - 1]++; b = -1; }
        }
        for (int x = 0; x < W; x++) for (int y = y0, b = -1; y <= y1; y++) {
            boolean v = y < y1 && m[y * W + x] != 0;
            if (v && b < 0) b = y;
            if (!v && b >= 0) { if (y - b <= kalin && y - b > 1) hy[b + y - 1]++; b = -1; }
        }
    }

    private static double[] faz(double[] h, double p) {
        double a = 0, b = 0, n = 0;
        for (int i = 0; i < h.length; i++) if (h[i] != 0) {
            double t = Math.PI * i / p; a += h[i] * Math.cos(t); b += h[i] * Math.sin(t); n += h[i];
        }
        return new double[]{n > 0 ? Math.hypot(a, b) / n : 0, Math.atan2(b, a) / (2 * Math.PI) * p};
    }

    private Izgara izgara(double p) {
        double[] a = faz(hx, p), b = faz(hy, p);
        Izgara i = new Izgara(); i.p = p; i.x = a[1]; i.y = b[1]; i.guc = (a[0] + b[0]) / 2;
        return i;
    }

    private Izgara izgaraBul() {
        List<double[]> aday = new ArrayList<>(); double enIyi = 0;
        for (double p = W * 0.012; p < W * 0.2; p *= 1.0007) {
            double q = faz(hx, p)[0] + faz(hy, p)[0]; aday.add(new double[]{p, q}); enIyi = Math.max(enIyi, q);
        }
        int i = aday.size() - 1;
        while (i > 0 && aday.get(i)[1] < enIyi * 0.88) i--;
        while (i > 0 && aday.get(i - 1)[1] > aday.get(i)[1]) i--;
        return izgara(aday.get(i)[0]);
    }

    /** Bilinen adımın çok yakınında en iyi oturan ızgara */
    private Izgara oturt(double p) {
        Izgara e = izgara(p);
        for (double k = 0.995; k <= 1.005; k += 0.0005) { Izgara t = izgara(p * k); if (t.guc > e.guc) e = t; }
        return e;
    }

    private int al(double dx, double dy) {
        int x = (int) Math.floor(dx + 0.5), y = (int) Math.floor(dy + 0.5);
        return x >= 0 && y >= y0 && x < W && y < y1 ? m[y * W + x] : 0;
    }

    private boolean bagli(int r, int c, int dr, int dc) {
        double X = g.x + c * g.p, Y = g.y + r * g.p; int kal = 0;
        for (int a = 0; a <= 12; a++) {
            double t = 0.2 + a * 0.05; int v = 0;
            for (int k = -1; k <= 1; k++) v |= al(X + dc * g.p * t + dr * k, Y + dr * g.p * t + dc * k);
            if (v == 0) return false;
        }
        for (int a = 0; a <= 45; a++) {
            double k = -0.45 + a * 0.02;
            kal += al(X + dc * g.p / 2 + dr * k * g.p, Y + dr * g.p / 2 + dc * k * g.p);
        }
        return kal < 24;
    }

    private double alan(int r, int c) {
        double x = g.x + c * g.p, y = g.y + r * g.p; int q = (int) Math.round(g.p * 0.42), s = 0;
        for (int i = -q; i <= q; i++) for (int j = -q; j <= q; j++) s += al(x + i, y + j);
        return s;
    }

    private Sonuc oku(Izgara iz) {
        g = iz; Sonuc s = new Sonuc(); s.izgara = iz;
        final int C = (int) Math.ceil(W / g.p) + 1, R = (int) Math.ceil(H / g.p) + 1;
        Map<Integer, List<Integer>> kom = new LinkedHashMap<>();
        for (int r = 0; r < R; r++) for (int c = 0; c < C; c++) for (int t = 0; t < 2; t++) {
            int dr = t, dc = 1 - t;
            if (r + dr >= R || c + dc >= C || !bagli(r, c, dr, dc)) continue;
            int a = r * C + c, b = (r + dr) * C + c + dc;
            kom.computeIfAbsent(a, k -> new ArrayList<>()).add(b);
            kom.computeIfAbsent(b, k -> new ArrayList<>()).add(a);
        }
        Set<Integer> gor = new HashSet<>();
        for (int bas : kom.keySet()) {
            if (!gor.add(bas)) continue;
            ArrayDeque<Integer> yig = new ArrayDeque<>(); yig.push(bas);
            List<Integer> uc = new ArrayList<>(); boolean dal = false;
            while (!yig.isEmpty()) {
                int n = yig.pop(); List<Integer> k = kom.get(n);
                if (k.size() == 1) uc.add(n);
                if (k.size() > 2) dal = true;
                for (int q : k) if (gor.add(q)) yig.push(q);
            }
            if (uc.size() != 2 || dal) { s.atlanan++; continue; }
            int u = uc.get(0), v = uc.get(1);
            double a = alan(u / C, u % C), b = alan(v / C, v % C);
            if (Math.max(a, b) < 1.2 * Math.min(a, b)) { s.atlanan++; continue; }
            List<int[]> yol = new ArrayList<>(); int onceki = -1, simdi = a > b ? v : u;
            while (simdi >= 0) {
                yol.add(new int[]{simdi / C, simdi % C}); int sonra = -1;
                for (int k : kom.get(simdi)) if (k != onceki) sonra = k;
                onceki = simdi; simdi = sonra;
            }
            Ok o = new Ok(); o.yol = yol.toArray(new int[0][]); s.oklar.add(o);
        }
        return s;
    }

    /** Önü boş olanı çıkar, tekrarla. Çözüm varsa hep bulur; yakın oklar art arda gelir. */
    static List<Integer> sirala(List<Ok> oklar, int[] son) {
        Map<Long, Integer> yer = new HashMap<>(); int R = 0, C = 0, n = oklar.size();
        for (int i = 0; i < n; i++) for (int[] p : oklar.get(i).yol) {
            yer.put((long) p[0] << 32 | p[1], i); R = Math.max(R, p[0]); C = Math.max(C, p[1]);
        }
        List<Set<Integer>> on = new ArrayList<>();
        for (Ok o : oklar) {
            Set<Integer> s = new HashSet<>(); int[] d = o.yon(), b = o.bas();
            for (int r = b[0] + d[0], c = b[1] + d[1]; r >= 0 && c >= 0 && r <= R && c <= C; r += d[0], c += d[1]) {
                Integer k = yer.get((long) r << 32 | c); if (k != null) s.add(k);
            }
            on.add(s);
        }
        List<Integer> sira = new ArrayList<>(); Set<Integer> cik = new HashSet<>();
        for (;;) {
            int iyi = -1, u = Integer.MAX_VALUE;
            for (int i = 0; i < n; i++) {
                if (cik.contains(i) || !cik.containsAll(on.get(i))) continue;
                int[] b = oklar.get(i).bas(); int k = Math.abs(b[0] - son[0]) + Math.abs(b[1] - son[1]);
                if (k < u) { u = k; iyi = i; }
            }
            if (iyi < 0) return sira;
            cik.add(iyi); sira.add(iyi); son = oklar.get(iyi).bas();
        }
    }
}
