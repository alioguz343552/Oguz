// ===== Ortak yardımcılar =====
const $ = id => document.getElementById(id);
const num = id => { const e = $(id); if (!e) return null; const v = parseFloat(String(e.value).replace(',', '.')); return isNaN(v) ? null : v; };
const yuzde = (p, d = 1) => (p * 100).toFixed(d).replace('.', ',') + '%';
const sayi = (x, d = 2) => (x == null || isNaN(x)) ? '—' : x.toFixed(d).replace('.', ',');
const tl = x => Math.round(x).toLocaleString('tr-TR') + ' TL';
const isaretli = (x, f) => (x >= 0 ? '+' : '') + f(x);
const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const bugunStr = () => { const d = new Date(); return d.getFullYear() + '-' + String(d.getMonth()+1).padStart(2,'0') + '-' + String(d.getDate()).padStart(2,'0'); };

function toast(t) { const e = $('toast'); e.textContent = t; e.classList.add('on'); clearTimeout(e._t); e._t = setTimeout(() => e.classList.remove('on'), 1800); }

function sekme(id) {
  document.querySelectorAll('.sec').forEach(s => s.classList.toggle('on', s.id === id));
  document.querySelectorAll('nav button').forEach(b => b.classList.toggle('on', b.dataset.s === id));
  window.scrollTo(0, 0);
  if (window.sekmeAcildi) window.sekmeAcildi(id);
}
window.geriTusu = () => { if (!$('s-mac').classList.contains('on')) { sekme('s-mac'); return true; } return false; };

// ---- Kalıcı kayıt: data-k özelliği olan tüm kutular otomatik saklanır ----
const depo = {
  al(k, vars) { try { const v = localStorage.getItem(k); return v == null ? vars : JSON.parse(v); } catch (e) { return vars; } },
  koy(k, v) { try { localStorage.setItem(k, JSON.stringify(v)); return true; } catch (e) { toast('Hafıza dolu, kaydedilemedi'); return false; } },
};
function alanlariYukle() {
  const d = depo.al('alanlar', {});
  document.querySelectorAll('[data-k]').forEach(e => { if (d[e.id] != null) e.value = d[e.id]; });
}
function alanKaydet() {
  const d = {};
  document.querySelectorAll('[data-k]').forEach(e => d[e.id] = e.value);
  depo.koy('alanlar', d);
}
document.addEventListener('change', e => { if (e.target.dataset && e.target.dataset.k !== undefined) alanKaydet(); });

// ---- Değer etiketi: beklenen getiri = ihtimal × oran − 1 ----
function degerEtiketi(p, oran) {
  if (!oran || oran <= 1) return '<span class="tag" style="color:var(--dim)">—</span>';
  const ev = p * oran - 1;
  if (ev > 0.03) return `<span class="tag t-ok">Değerli +${sayi(ev*100,0)}%</span>`;
  if (ev > -0.03) return `<span class="tag t-mid">Nötr</span>`;
  return `<span class="tag t-bad">Değersiz ${sayi(ev*100,0)}%</span>`;
}

// ---- Olasılık yardımcıları ----
function poisson(l, k) { let r = Math.exp(-l); for (let i = 1; i <= k; i++) r *= l / i; return r; }
function poissonOrnek(l) { const L = Math.exp(-l); let k = 0, p = 1; do { k++; p *= Math.random(); } while (p > L); return k - 1; }
// Oranlardan sitenin payını çıkar (orantılı yöntem)
function payCikar(oranlar) {
  if (!oranlar || oranlar.some(o => !o || o <= 1)) return null;
  const im = oranlar.map(o => 1 / o), t = im.reduce((a, b) => a + b, 0);
  return im.map(x => x / t);
}
// Standart normal dağılım (şans testi için)
function normalCDF(z) {
  const t = 1 / (1 + 0.2316419 * Math.abs(z));
  const d = 0.3989423 * Math.exp(-z * z / 2);
  const p = d * t * (0.3193815 + t * (-0.3565638 + t * (1.781478 + t * (-1.821256 + t * 1.330274))));
  return z > 0 ? 1 - p : p;
}
// bahisler: [{tutar, oran, kar}] → kâr/zararın sadece şansla açıklanma ihtimali
function sansTesti(bahisler) {
  let kar = 0, v = 0;
  bahisler.forEach(b => { kar += b.kar; v += b.tutar * b.tutar * (b.oran - 1); });
  if (v <= 0) return null;
  const z = kar / Math.sqrt(v);
  return { z, p: 1 - normalCDF(Math.abs(z)), kar };
}
function sansMetni(t) {
  if (!t) return '';
  const p = t.p < 0.001 ? '%0,1\'den az' : '%' + sayi(t.p * 100, 1);
  if (t.kar >= 0) return `Bu kâr, adil oranlarda sadece şansla <b>${p}</b> ihtimalle gelirdi. ` + (t.p < 0.05 ? 'Bu, gerçek bir avantaja işaret ediyor olabilir (ama daha çok bahisle teyit et).' : 'Yani kâr <b>şans eseri olabilir</b>, beceri olduğunu söylemek için daha çok bahis lazım.');
  return `Bu zarar, adil oranlarda sadece şanssızlıkla <b>${p}</b> ihtimalle gelirdi. ` + (t.p < 0.05 ? 'Yöntem büyük ihtimalle gerçekten kaybettiriyor.' : 'Kısa vadede şanssızlık da olabilir.');
}

// ---- Çizgi grafik ----
// seriler: [{veri:[...], renk, kalin}], secenek: {taban, xEtiket}
function cizgiGrafik(canvas, seriler, secenek = {}) {
  const g = canvas.getContext('2d'), W = canvas.width, H = canvas.height, pl = 70, pr = 12, pt = 14, pb = 30;
  g.clearRect(0, 0, W, H);
  let mn = Infinity, mx = -Infinity, n = 1;
  seriler.forEach(s => { n = Math.max(n, s.veri.length - 1); s.veri.forEach(v => { if (v < mn) mn = v; if (v > mx) mx = v; }); });
  if (secenek.taban != null) { mn = Math.min(mn, secenek.taban); mx = Math.max(mx, secenek.taban); }
  if (secenek.sifirdan) mn = Math.min(0, mn);
  if (mx - mn < 1e-9) { mx += 1; mn -= 1; }
  const pad = (mx - mn) * 0.06; mx += pad; if (!secenek.sifirdan) mn -= pad;
  const X = i => pl + (W - pl - pr) * i / n, Y = v => pt + (H - pt - pb) * (1 - (v - mn) / (mx - mn));
  g.font = '20px system-ui'; g.fillStyle = '#9BB8AD'; g.strokeStyle = '#1c4038'; g.lineWidth = 1;
  for (let k = 0; k <= 4; k++) {
    const v = mn + (mx - mn) * k / 4, y = Y(v);
    g.beginPath(); g.moveTo(pl, y); g.lineTo(W - pr, y); g.stroke();
    const a = Math.abs(v) >= 10000 ? Math.round(v / 1000) + 'b' : (Math.abs(v) >= 100 ? Math.round(v) : sayi(v, 1));
    g.fillText(a, 4, y + 6);
  }
  if (secenek.xEtiket) g.fillText(secenek.xEtiket, W - 20 - g.measureText(secenek.xEtiket).width, H - 6);
  if (secenek.taban != null) {
    g.setLineDash([8, 6]); g.strokeStyle = '#EAF4EF'; g.lineWidth = 1.5;
    g.beginPath(); g.moveTo(pl, Y(secenek.taban)); g.lineTo(W - pr, Y(secenek.taban)); g.stroke(); g.setLineDash([]);
  }
  seriler.forEach(s => {
    g.strokeStyle = s.renk; g.lineWidth = s.kalin || 2; g.beginPath();
    s.veri.forEach((v, i) => i ? g.lineTo(X(i), Y(v)) : g.moveTo(X(i), Y(v))); g.stroke();
  });
}

// ---- İnternetten metin indirme (Android köprüsü ya da tarayıcı) ----
const _bekleyen = {};
let _sayac = 0;
window.indirSonuc = (id, ok, metin) => { const f = _bekleyen[id]; delete _bekleyen[id]; if (f) f(ok, metin); };
function indir(adres) {
  return new Promise((coz, red) => {
    if (window.Android && window.Android.indir) {
      const id = 'i' + (++_sayac);
      _bekleyen[id] = (ok, m) => ok ? coz(m) : red(new Error(m));
      window.Android.indir(adres, id);
    } else {
      fetch(adres).then(r => { if (!r.ok) throw new Error('HTTP ' + r.status); return r.text(); }).then(coz, red);
    }
  });
}
function paylas(metin) {
  if (window.Android && window.Android.paylas) window.Android.paylas(metin);
  else if (navigator.clipboard) { navigator.clipboard.writeText(metin); toast('Panoya kopyalandı'); }
}
