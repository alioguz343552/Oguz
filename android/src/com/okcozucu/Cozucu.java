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
    /** Yeşil boru. Sayılı ağızdan giren ok öbür uçtan çıkar; sayı kadar ok geçince boru kalkar. */
    public static final class Boru {
        public int[][] yol; // sayılı ağızdan çıkışa {satır, sütun}
        public int sayi = 1;
        public boolean okundu; // sayı güvenle okundu mu
    }
    public static final class Sonuc {
        public List<Boru> borular = new ArrayList<>();
        int puan() { return 2 * oklar.size() - atlanan; }
        public List<Ok> oklar = new ArrayList<>();
        public List<Integer> sira = new ArrayList<>();
        public Izgara izgara;
        /** Tanınmayan şekillerin noktaları; yolu kapatır sayılır */
        public Set<Long> engel = new HashSet<>();
        public int atlanan, zemin; // zemin: arka plan rengi
    }

    private final byte[] m, ham, yesil; // m: borular silinmiş hali
    private final int[] px;
    private final int W, H, y0, y1;
    private double[][] hx, hy; // {yer, ağırlık}
    private int zemin;
    private Izgara g;

    private Cozucu(int[] px, int W, int H) {
        this.W = W; this.H = H;
        boolean tel = (double) H / W > 1.6;
        y0 = tel ? (int) Math.round(H * 0.16) : 0;
        y1 = tel ? (int) Math.round(H * 0.95) : H;
        this.px = px;
        m = maskele(px);
        yesil = new byte[W * H];
        for (int y = y0; y < y1; y++) for (int x = 0; x < W; x++) if (yesilMi(px[y * W + x])) yesil[y * W + x] = 1;
        ham = m.clone();
    }

    /** px: ARGB pikseller. onceki: az ok kaldığında kullanılacak son ızgara (null olabilir). */
    public static Sonuc coz(int[] px, int W, int H, Izgara onceki) {
        Cozucu c = new Cozucu(px, W, H);
        c.sayimYap();
        Sonuc s = null;
        if (onceki != null) { // tahta yerinden oynamadıysa eski ızgara tutar, arama gerekmez
            s = c.oku(c.oturt(onceki.p));
            if (s.izgara.guc < 0.9 || s.oklar.size() < 8 || s.atlanan > 2) {
                // Az ok kalınca ızgara ölçülemez; eskisini olduğu gibi de dene, en çok ok okuyanı al
                for (Sonuc y : new Sonuc[]{c.oku(onceki), c.oku(c.izgaraBul())}) if (y.puan() > s.puan() || y.puan() == s.puan() && y.izgara.guc > s.izgara.guc) s = y;
            }
        } else s = c.oku(c.izgaraBul());
        s.zemin = c.zemin;
        s.sira = sirala(s);
        return s;
    }

    private static boolean yesilMi(int q) {
        int r = q >> 16 & 255, g = q >> 8 & 255, b = q & 255;
        return g > 70 && g > r + 20 && g > b + 15;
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
        zemin = R << 16 | G << 8 | B;
        byte[] o = new byte[W * H];
        for (int i = 0; i < o.length; i++) if (farkli(d[i], zemin)) o[i] = 1;
        return o;
    }

    static boolean farkli(int q, int z) {
        return Math.abs((q >> 16 & 255) - (z >> 16 & 255)) + Math.abs((q >> 8 & 255) - (z >> 8 & 255)) + Math.abs((q & 255) - (z & 255)) > 80;
    }

    private static double[][] sik(double[] h) {
        int n = 0; for (double v : h) if (v != 0) n++;
        double[][] s = new double[2][n]; n = 0;
        for (int i = 0; i < h.length; i++) if (h[i] != 0) { s[0][n] = i; s[1][n++] = h[i]; }
        return s;
    }

    private void sayimYap() {
        double kalin = Math.max(4, W * 0.014);
        double[] ax = new double[2 * W], ay = new double[2 * H];
        for (int y = y0; y < y1; y++) for (int x = 0, b = -1; x <= W; x++) {
            boolean v = x < W && m[y * W + x] != 0;
            if (v && b < 0) b = x;
            if (!v && b >= 0) { if (x - b <= kalin && x - b > 1) ax[b + x - 1]++; b = -1; }
        }
        for (int x = 0; x < W; x++) for (int y = y0, b = -1; y <= y1; y++) {
            boolean v = y < y1 && m[y * W + x] != 0;
            if (v && b < 0) b = y;
            if (!v && b >= 0) { if (y - b <= kalin && y - b > 1) ay[b + y - 1]++; b = -1; }
        }
        hx = sik(ax); hy = sik(ay);
    }

    private static double[] faz(double[][] h, double p) {
        double a = 0, b = 0, n = 0;
        for (int i = 0; i < h[0].length; i++) {
            double t = Math.PI * h[0][i] / p, w = h[1][i]; a += w * Math.cos(t); b += w * Math.sin(t); n += w;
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
        for (double p = W * 0.012; p < W * 0.2; p *= 1.0025) {
            double q = faz(hx, p)[0] + faz(hy, p)[0]; aday.add(new double[]{p, q}); enIyi = Math.max(enIyi, q);
        }
        int i = aday.size() - 1;
        while (i > 0 && aday.get(i)[1] < enIyi * 0.88) i--;
        while (i > 0 && aday.get(i - 1)[1] > aday.get(i)[1]) i--;
        Izgara e = izgara(aday.get(i)[0]); // kaba tepenin çevresinde ince arama
        for (double adim = 0.00125; adim > 0.00001; adim /= 2) for (int k = -1; k <= 1; k += 2) {
            Izgara y = izgara(e.p * (1 + k * adim)); if (y.guc > e.guc) e = y;
        }
        return e;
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

    /** Yalnızca gerçek boruların yeşilini siler; ince yeşil oklar yerinde kalır. */
    private void boruSil(List<Boru> l) {
        System.arraycopy(ham, 0, m, 0, m.length);
        int q = (int) Math.ceil(g.p * 0.62);
        for (Boru b : l) for (int[] n : b.yol) {
            int cx = (int) Math.round(g.x + n[1] * g.p), cy = (int) Math.round(g.y + n[0] * g.p);
            for (int y = Math.max(2, cy - q); y <= Math.min(H - 3, cy + q); y++) for (int x = Math.max(2, cx - q); x <= Math.min(W - 3, cx + q); x++) {
                if (yesil[y * W + x] == 0) continue;
                for (int j = -2; j <= 2; j++) for (int i = -2; i <= 2; i++) m[(y + j) * W + x + i] = 0;
            }
        }
    }

    /** Okların kapladığı alanın içinde, ok da boru da olmayan dolu noktalar */
    private void engelBul(Sonuc s, int C) {
        int r0 = 1 << 20, r1 = -1, c0 = 1 << 20, c1 = -1; Set<Long> bilinen = new HashSet<>();
        for (Ok o : s.oklar) for (int[] p : o.yol) {
            r0 = Math.min(r0, p[0]); r1 = Math.max(r1, p[0]); c0 = Math.min(c0, p[1]); c1 = Math.max(c1, p[1]); bilinen.add((long) p[0] << 32 | p[1]);
        }
        for (Boru b : s.borular) for (int[] p : b.yol) bilinen.add((long) p[0] << 32 | p[1]);
        for (int r = r0; r <= r1; r++) for (int c = c0; c <= c1; c++) {
            long n = (long) r << 32 | c;
            if (!bilinen.contains(n) && alan(r, c) > g.p * g.p * 0.1) s.engel.add(n);
        }
    }

    private Sonuc oku(Izgara iz) {
        g = iz; Sonuc s = new Sonuc(); s.izgara = iz; s.borular = borulariOku(); boruSil(s.borular);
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
        engelBul(s, C);
        return s;
    }

    private int yes(double dx, double dy) {
        int x = (int) Math.floor(dx + 0.5), y = (int) Math.floor(dy + 0.5);
        return x >= 0 && y >= y0 && x < W && y < y1 ? yesil[y * W + x] : 0;
    }

    /** İki nokta arasında kalın yeşil gövde var mı? */
    private boolean boruBagli(int r, int c, int dr, int dc) {
        for (double t = 0.35; t < 0.7; t += 0.1) {
            int n = 0;
            for (int a = -5; a <= 5; a++) {
                double k = a * 0.05;
                n += yes(g.x + (c + dc * t + dr * k) * g.p, g.y + (r + dr * t + dc * k) * g.p);
            }
            if (n < 9) return false;
        }
        return true;
    }

    /** Sayının yazdığı koyu yeşil daire */
    private boolean agizMi(int r, int c) {
        int n = 0, koyu = 0, q = (int) Math.round(g.p * 0.25);
        int cx = (int) Math.round(g.x + c * g.p), cy = (int) Math.round(g.y + r * g.p);
        for (int y = cy - q; y <= cy + q; y++) for (int x = cx - q; x <= cx + q; x++) {
            if (x < 0 || y < 0 || x >= W || y >= H || (x - cx) * (x - cx) + (y - cy) * (y - cy) > q * q) continue;
            int k = px[y * W + x]; n++; if (yesilMi(k) && (k >> 8 & 255) < 115 && (k >> 16 & 255) < 70) koyu++;
        }
        return n > 0 && koyu > n * 0.3;
    }

    private List<Boru> borulariOku() {
        int C = (int) Math.ceil(W / g.p) + 1, R = (int) Math.ceil(H / g.p) + 1;
        int[][] yon = {{0, 1}, {1, 0}, {0, -1}, {-1, 0}};
        boolean[][][] b = new boolean[R][C][4];
        for (int r = 0; r < R; r++) for (int c = 0; c < C; c++) for (int k = 0; k < 2; k++) {
            int e = r + yon[k][0], f = c + yon[k][1];
            if (e < R && f < C && boruBagli(r, c, yon[k][0], yon[k][1])) b[r][c][k] = b[e][f][k + 2] = true;
        }
        List<Boru> l = new ArrayList<>();
        for (int r = 0; r < R; r++) for (int c = 0; c < C; c++) {
            int say = 0, k = 0;
            for (int i = 0; i < 4; i++) if (b[r][c][i]) { say++; k = i; }
            if (say != 1 || !agizMi(r, c)) continue;
            List<int[]> yol = new ArrayList<>(); int e = r, f = c; yol.add(new int[]{e, f});
            while (yol.size() < 500) {
                e += yon[k][0]; f += yon[k][1]; yol.add(new int[]{e, f});
                if (b[e][f][k]) continue; // borular üst üste geçerse düz git
                int sol = (k + 3) % 4, sag = (k + 1) % 4;
                if (b[e][f][sol] == b[e][f][sag]) break;
                k = b[e][f][sol] ? sol : sag;
            }
            Boru x = new Boru(); x.yol = yol.toArray(new int[0][]);
            int s = sayiOku(r, c); x.okundu = s > 0; x.sayi = Math.max(1, s); l.add(x);
        }
        return l;
    }

    // 0-9 rakamlarının 8x12 örnekleri
    private static final String[] RAKAM = {
        "016996100899998049811893793004979910019899000099990000999910019879300497498118930899997000699600",
        "002799993799999999958999840079990000799900007999000079990000799900007999000079990000799900007999",
        "027997202999999289600796882004980000059600002992000199500029960002996000299700008999999999999999",
        "027997102999999169600795331005960000189300199940001789820000069844000399896007983999999303799720",
        "000199700006997000199970006959700297297007922970297029707930297099999999888889980000297000002970",
        "299999933999999349500000594000006957972079989992243007970000029944000299895007973999999102799710",
        "005997200799999239921696694000338925873099799992998106979940019979400199498006970899999200699720",
        "999999999999999900000797000019930000698000019930000598000009930000598000009930000598000009940000",
        "016886101999999159700795694005953970189204999940189889817950059799200299895005983998899303799730",
        "027996102999998079600894991004979910049979601899299997990378529833100496696129931999997002799500"};

    /** Ağızdaki beyaz sayıyı örneklerle karşılaştırır; okunamazsa 0 */
    private int sayiOku(int r, int c) {
        int cx = (int) Math.round(g.x + c * g.p), cy = (int) Math.round(g.y + r * g.p), q = (int) (g.p * 0.3), n = 2 * q + 1;
        double[][] v = new double[n][n]; boolean[] sut = new boolean[n + 1];
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            int X = cx - q + x, Y = cy - q + y; if (X < 0 || Y < 0 || X >= W || Y >= H) continue;
            if ((x - q) * (x - q) + (y - q) * (y - q) > q * q) continue;
            v[y][x] = Math.max(0, Math.min(1, ((px[Y * W + X] >> 16 & 255) - 60) / 170.0));
            if (v[y][x] > 0.4) sut[x] = true;
        }
        int sayi = 0;
        for (int x = 0, bas = -1; x <= n; x++) {
            if (sut[x] && bas < 0) bas = x;
            if (sut[x] || bas < 0) continue;
            int ust = n, alt = -1;
            for (int y = 0; y < n; y++) for (int i = bas; i < x; i++) if (v[y][i] > 0.4) { ust = Math.min(ust, y); alt = y; }
            double w = x - bas, h = alt - ust + 1; int iyi = 1; double enAz = 1e9;
            if (h < g.p * 0.2) { bas = -1; continue; }
            if (w / h > 0.56) for (int k = 0; k < 10; k++) { // dar olan her zaman 1'dir
                double fark = 0;
                for (int a = 0; a < 96; a++) {
                    double sx = bas + (a % 8 + 0.5) * w / 8 - 0.5, sy = ust + (a / 8 + 0.5) * h / 12 - 0.5;
                    int ix = Math.max(0, Math.min(n - 2, (int) Math.floor(sx))), iy = Math.max(0, Math.min(n - 2, (int) Math.floor(sy)));
                    double fx = Math.max(0, sx - ix), fy = Math.max(0, sy - iy);
                    double o = (v[iy][ix] * (1 - fx) + v[iy][ix + 1] * fx) * (1 - fy) + (v[iy + 1][ix] * (1 - fx) + v[iy + 1][ix + 1] * fx) * fy;
                    double z = o - (RAKAM[k].charAt(a) - '0') / 9.0; fark += z * z;
                }
                if (fark < enAz) { enAz = fark; iyi = k; }
            }
            sayi = sayi * 10 + iyi; bas = -1;
        }
        return sayi;
    }

    /** Tahtanın o anki durumu: çıkan oklar ve boruların kalan sayıları */
    private static final class Tahta {
        final List<Ok> oklar; final List<Boru> borular; final Map<Long, Integer> yer = new HashMap<>();
        final Map<Long, List<Integer>> govde = new HashMap<>(); final int[] kalan; final boolean[] cikti; int R, C;
        static long no(int r, int c) { return (long) r << 32 | c; }
        final Set<Long> engel;
        Tahta(Sonuc s) {
            List<Ok> o = s.oklar; List<Boru> b = s.borular; engel = s.engel; oklar = o; borular = b; kalan = new int[b.size()]; cikti = new boolean[o.size()];
            for (int i = 0; i < o.size(); i++) for (int[] p : o.get(i).yol) { yer.put(no(p[0], p[1]), i); sinir(p); }
            for (int i = 0; i < b.size(); i++) { kalan[i] = b.get(i).sayi;
                for (int[] p : b.get(i).yol) { govde.computeIfAbsent(no(p[0], p[1]), k -> new ArrayList<>()).add(i); sinir(p); } }
        }
        private void sinir(int[] p) { R = Math.max(R, p[0]); C = Math.max(C, p[1]); }
        /** null = yol kapalı, yoksa geçtiği borular. iz verilirse geçilen noktalar eklenir. */
        List<Integer> yolu(int i, List<int[]> iz) {
            int[] d = oklar.get(i).yon(), b = oklar.get(i).bas(); int r = b[0] + d[0], c = b[1] + d[1];
            List<Integer> gecti = new ArrayList<>();
            while (r >= 0 && c >= 0 && r <= R && c <= C) {
                if (engel.contains(no(r, c))) return null;
                Integer k = yer.get(no(r, c)); if (k != null && k != i && !cikti[k]) return null;
                List<Integer> g = govde.get(no(r, c)); int giren = -1; boolean engel = false;
                if (g != null) for (int x : g) if (kalan[x] > 0) {
                    int[][] y = borular.get(x).yol;
                    if (y[0][0] == r && y[0][1] == c && y[1][0] - r == d[0] && y[1][1] - c == d[1] && !gecti.contains(x)) giren = x;
                    else engel = true;
                }
                if (engel) return null;
                if (iz != null) iz.add(new int[]{r, c});
                if (giren >= 0) {
                    gecti.add(giren); int[][] y = borular.get(giren).yol; if (iz != null) iz.addAll(Arrays.asList(y)); int[] s = y[y.length - 1], o = y[y.length - 2];
                    d = new int[]{s[0] - o[0], s[1] - o[1]}; r = s[0]; c = s[1];
                }
                r += d[0]; c += d[1];
            }
            if (iz != null) iz.add(new int[]{r + d[0] * 60, c + d[1] * 60});
            return gecti;
        }
        void cikar(int i, List<Integer> gecti) { cikti[i] = true; for (int x : gecti) kalan[x]--; }
    }

    /** Sıradaki n. ok (önündekiler çıktıktan sonra) başından ekranın dışına kadar hangi yolu izler */
    static List<int[]> cikisYolu(Sonuc s, int n) {
        Tahta t = new Tahta(s);
        for (int k = 0; k < n; k++) { int o = s.sira.get(k); t.cikar(o, t.yolu(o, null)); }
        int i = s.sira.get(n); List<int[]> iz = new ArrayList<>(); iz.add(s.oklar.get(i).bas());
        t.yolu(i, iz); return iz;
    }

    /**
     * Önü boş olanı çıkar, tekrarla; yakın oklar art arda gelir. Borular yüzünden sıra önemli
     * olabilir: takılırsa başka sıralar dener, en çok ok çıkaranı döndürür.
     */
    static List<Integer> sirala(Sonuc s) {
        List<Ok> oklar = s.oklar; List<Boru> borular = s.borular;
        List<Integer> iyi = dene(s, null);
        Random z = new Random(1); long son = System.nanoTime() + 700_000_000L;
        for (int k = 0; k < 200 && !borular.isEmpty() && iyi.size() < oklar.size() && System.nanoTime() < son; k++) {
            List<Integer> l = dene(s, z); if (l.size() > iyi.size()) iyi = l;
        }
        return iyi;
    }

    private static List<Integer> dene(Sonuc s, Random z) {
        List<Ok> oklar = s.oklar; Tahta t = new Tahta(s); List<Integer> sira = new ArrayList<>(); int[] son = {0, 0};
        for (;;) {
            int iyi = -1, u = Integer.MAX_VALUE; List<Integer> yol = null;
            for (int i = 0; i < oklar.size(); i++) {
                if (t.cikti[i]) continue;
                int[] b = oklar.get(i).bas();
                int k = z != null ? z.nextInt(1 << 20) : Math.abs(b[0] - son[0]) + Math.abs(b[1] - son[1]);
                if (k >= u) continue;
                List<Integer> y = t.yolu(i, null); if (y != null) { u = k; iyi = i; yol = y; }
            }
            if (iyi < 0) return sira;
            t.cikar(iyi, yol); sira.add(iyi); son = oklar.get(iyi).bas();
        }
    }
}
