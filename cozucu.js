// Ekran görüntüsünden okları okur ve çıkış sırasını bulur. DOM kullanmaz.
const YON = [[0, 1], [1, 0], [0, -1], [-1, 0]]; // sağ, aşağı, sol, yukarı (satır, sütun)

// Arka plandan belirgin farklı pikseller = 1
function maskele(d, W, H) {
  const say = new Map();
  for (let y = 0; y < H; y += 7) for (let x = 0; x < W; x += 7) {
    const i = (y * W + x) * 4, k = (d[i] >> 4) << 8 | (d[i + 1] >> 4) << 4 | d[i + 2] >> 4;
    const s = say.get(k) || [0, 0, 0, 0];
    s[0]++; s[1] += d[i]; s[2] += d[i + 1]; s[3] += d[i + 2]; say.set(k, s);
  }
  const s = [...say.values()].sort((a, b) => b[0] - a[0])[0];
  const bg = [s[1] / s[0], s[2] / s[0], s[3] / s[0]];
  const m = new Uint8Array(W * H);
  for (let i = 0, j = 0; i < m.length; i++, j += 4)
    m[i] = Math.abs(d[j] - bg[0]) + Math.abs(d[j + 1] - bg[1]) + Math.abs(d[j + 2] - bg[2]) > 80 ? 1 : 0;
  return m;
}

// İnce çizgilerin merkezlerinden ızgaranın adımını ve başlangıcını bulur
function izgaraBul(m, W, H, y0, y1) {
  const kalin = Math.max(4, W * 0.014), hx = new Float64Array(2 * W), hy = new Float64Array(2 * H);
  for (let y = y0; y < y1; y++) for (let x = 0, b = -1; x <= W; x++) {
    const v = x < W && m[y * W + x];
    if (v && b < 0) b = x;
    if (!v && b >= 0) { if (x - b <= kalin && x - b > 1) hx[b + x - 1]++; b = -1; }
  }
  for (let x = 0; x < W; x++) for (let y = y0, b = -1; y <= y1; y++) {
    const v = y < y1 && m[y * W + x];
    if (v && b < 0) b = y;
    if (!v && b >= 0) { if (y - b <= kalin && y - b > 1) hy[b + y - 1]++; b = -1; }
  }
  const faz = (h, p) => {
    let a = 0, b = 0, n = 0;
    for (let i = 0; i < h.length; i++) if (h[i]) {
      const t = Math.PI * i / p; a += h[i] * Math.cos(t); b += h[i] * Math.sin(t); n += h[i];
    }
    return { guc: n ? Math.hypot(a, b) / n : 0, bas: Math.atan2(b, a) / (2 * Math.PI) * p };
  };
  const aday = []; let enIyi = 0;
  for (let p = W * 0.012; p < W * 0.2; p *= 1.0007) {
    const g = faz(hx, p).guc + faz(hy, p).guc; aday.push([p, g]); enIyi = Math.max(enIyi, g);
  }
  // Adımın bölenleri de iyi oturur; bu yüzden güçlü adayların en büyüğünün tepesi alınır
  let i = aday.length - 1; while (i > 0 && aday[i][1] < enIyi * 0.88) i--;
  while (i > 0 && aday[i - 1][1] > aday[i][1]) i--;
  const p = aday[i][0];
  return { p, x: faz(hx, p).bas, y: faz(hy, p).bas, guc: enIyi / 2 };
}

function oklariOku(d, W, H) {
  const m = maskele(d, W, H), tel = H / W > 1.6;
  const y0 = tel ? Math.round(H * 0.16) : 0, y1 = tel ? Math.round(H * 0.95) : H;
  const g = izgaraBul(m, W, H, y0, y1), p = g.p;
  const al = (x, y) => { x = Math.round(x); y = Math.round(y); return x >= 0 && y >= y0 && x < W && y < y1 ? m[y * W + x] : 0; };
  const C = Math.ceil(W / p) + 1, R = Math.ceil(H / p) + 1;
  const X = c => g.x + c * p, Y = r => g.y + r * p, no = (r, c) => r * C + c;
  // Komşu iki nokta arasında kesintisiz ve ince çizgi var mı?
  const bagli = (r, c, dr, dc) => {
    let dolu = 0, n = 0, kal = 0;
    for (let t = 0.2; t <= 0.801; t += 0.05, n++) {
      let v = 0;
      for (let k = -1; k <= 1; k++) v |= al(X(c) + dc * p * t + dr * k, Y(r) + dr * p * t + dc * k);
      dolu += v;
    }
    if (dolu < n) return false;
    for (let k = -0.45; k <= 0.45; k += 0.02) kal += al(X(c) + dc * p / 2 + dr * k * p, Y(r) + dr * p / 2 + dc * k * p);
    return kal < 24;
  };
  const kom = new Map(), ekle = (a, b) => (kom.get(a) || kom.set(a, []).get(a)).push(b);
  for (let r = 0; r < R; r++) for (let c = 0; c < C; c++) {
    if (c + 1 < C && bagli(r, c, 0, 1)) { ekle(no(r, c), no(r, c + 1)); ekle(no(r, c + 1), no(r, c)); }
    if (r + 1 < R && bagli(r, c, 1, 0)) { ekle(no(r, c), no(r + 1, c)); ekle(no(r + 1, c), no(r, c)); }
  }
  const alan = n => { // uçtaki boya miktarı: ok başı, düz uçtan çok daha dolu
    const x = X(n % C), y = Y(Math.floor(n / C)), q = Math.round(p * 0.42); let s = 0;
    for (let i = -q; i <= q; i++) for (let j = -q; j <= q; j++) s += al(x + i, y + j);
    return s / (p * p);
  };
  const gor = new Set(), oklar = []; let atlanan = 0;
  for (const bas of kom.keys()) {
    if (gor.has(bas)) continue;
    const parca = [], yig = [bas]; gor.add(bas);
    while (yig.length) { const n = yig.pop(); parca.push(n); for (const k of kom.get(n)) if (!gor.has(k)) { gor.add(k); yig.push(k); } }
    const uc = parca.filter(n => kom.get(n).length === 1);
    if (uc.length !== 2 || parca.some(n => kom.get(n).length > 2)) { atlanan++; continue; }
    const a = alan(uc[0]), b = alan(uc[1]);
    if (Math.max(a, b) < 1.2 * Math.min(a, b)) { atlanan++; continue; }
    const yol = [a > b ? uc[1] : uc[0]]; let onceki = -1;
    for (;;) { const s = yol[yol.length - 1], k = kom.get(s).find(n => n !== onceki); if (k === undefined) break; onceki = s; yol.push(k); }
    oklar.push({ yol: yol.map(n => [Math.floor(n / C), n % C]), oran: Math.max(a, b) / Math.min(a, b) }); // kuyruk -> baş
  }
  return { oklar, izgara: g, atlanan };
}

const yonu = o => { const [a, b] = o.yol.slice(-2); return [b[0] - a[0], b[1] - a[1]]; };

// Her okun önünü kesen oklar. Kendi gövdesine bakmak "kendi" olarak işaretlenir.
function engeller(oklar) {
  const yer = new Map(); let R = 0, C = 0;
  oklar.forEach((o, i) => o.yol.forEach(([r, c]) => { yer.set(r + ',' + c, i); R = Math.max(R, r); C = Math.max(C, c); }));
  return oklar.map((o, i) => {
    const [dr, dc] = yonu(o), s = new Set(); let [r, c] = o.yol[o.yol.length - 1], kendi = false;
    for (r += dr, c += dc; r >= 0 && c >= 0 && r <= R && c <= C; r += dr, c += dc) {
      const k = yer.get(r + ',' + c); if (k === undefined) continue; if (k === i) kendi = true; else s.add(k);
    }
    return { onunde: [...s], kendi };
  });
}

// Çıkan ok kimseyi engellemez, o yüzden "çıkabileni çıkar" yöntemi çözüm varsa hep bulur.
function coz(oklar) {
  const e = engeller(oklar), cikti = new Set(), dalga = [];
  for (;;) {
    const s = oklar.map((_, i) => i).filter(i => !cikti.has(i) && !e[i].kendi && e[i].onunde.every(k => cikti.has(k)));
    if (!s.length) break;
    s.forEach(i => cikti.add(i)); dalga.push(s);
  }
  return { dalga, sira: dalga.flat(), kalan: oklar.map((_, i) => i).filter(i => !cikti.has(i)), engel: e };
}

// Seçilen oku çıkarmak için gereken en kısa sıra
function kurtar(hedef, engel) {
  const sira = [], durum = new Map();
  const gez = i => {
    if (durum.get(i) === 2) return true;
    if (durum.get(i) === 1 || engel[i].kendi) return false;
    durum.set(i, 1);
    for (const k of engel[i].onunde) if (!gez(k)) return false;
    durum.set(i, 2); sira.push(i); return true;
  };
  return gez(hedef) ? sira : null;
}
if (typeof module !== 'undefined') module.exports = { oklariOku, engeller, coz, kurtar, yonu };
