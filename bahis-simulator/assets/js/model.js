// ===== Pro Model: veri, Dixon-Coles modeli, fikstür, geçmiş sezon testi =====
const LIGLER = [
  ['T1', 'Türkiye Süper Lig'], ['E0', 'İngiltere Premier Lig'], ['E1', 'İngiltere Championship'],
  ['SP1', 'İspanya La Liga'], ['I1', 'İtalya Serie A'], ['D1', 'Almanya Bundesliga'],
  ['F1', 'Fransa Ligue 1'], ['N1', 'Hollanda Eredivisie'], ['P1', 'Portekiz Liga'],
  ['B1', 'Belçika Pro Lig'], ['SC0', 'İskoçya Premiership'], ['G1', 'Yunanistan Süper Lig'],
];
const VERI_ADRES = 'https://www.football-data.co.uk/mmz4281/';
const FIKSTUR_ADRES = 'https://www.football-data.co.uk/fixtures.csv';
const GUN = 86400000;

// Sezon kodları: 2026-27 sezonu → "2627"
function sezonKodlari(adet) {
  const d = new Date(), y = d.getMonth() >= 6 ? d.getFullYear() : d.getFullYear() - 1, k = [];
  for (let i = 0; i < adet; i++) { const a = y - i; k.push(String(a % 100).padStart(2, '0') + String((a + 1) % 100).padStart(2, '0')); }
  return k;
}
const sezonAdi = k => '20' + k.slice(0, 2) + '-' + k.slice(2);

// ---------- CSV okuma ----------
function csvOku(metin) {
  metin = metin.replace(/^\uFEFF/, '').replace(/^ï»¿/, '');
  const satirlar = metin.split(/\r?\n/).filter(s => s.trim());
  if (satirlar.length < 2) return [];
  const bas = satirlar[0].split(',').map(s => s.trim());
  return satirlar.slice(1).map(s => { const p = s.split(','), o = {}; bas.forEach((b, i) => o[b] = (p[i] || '').trim()); return o; });
}
function tarihOku(s) {
  const m = /^(\d{1,2})\/(\d{1,2})\/(\d{2,4})$/.exec(s || '');
  if (!m) return null;
  let y = +m[3]; if (y < 100) y += 2000;
  return Date.UTC(y, +m[2] - 1, +m[1]);
}
// Satırdaki ilk dolu oran üçlüsünü bul
function oranBul(r, adaylar) {
  for (const c of adaylar) { const v = c.map(k => parseFloat(r[k])); if (v.every(x => x > 1)) return v.map(x => +x.toFixed(3)); }
  return null;
}
const K = {
  ps: [['PSH','PSD','PSA']], avg: [['AvgH','AvgD','AvgA'], ['BbAvH','BbAvD','BbAvA']], max: [['MaxH','MaxD','MaxA'], ['BbMxH','BbMxD','BbMxA']],
  b365: [['B365H','B365D','B365A']],
  kap: [['PSCH','PSCD','PSCA'], ['AvgCH','AvgCD','AvgCA'], ['B365CH','B365CD','B365CA']],
  ouPs: [['P>2.5','P<2.5']], ouAvg: [['Avg>2.5','Avg<2.5'], ['BbAv>2.5','BbAv<2.5']], ouMax: [['Max>2.5','Max<2.5'], ['BbMx>2.5','BbMx<2.5']],
  ouB365: [['B365>2.5','B365<2.5']],
  ouKap: [['PC>2.5','PC<2.5'], ['AvgC>2.5','AvgC<2.5'], ['B365C>2.5','B365C<2.5']],
};
function satirOranlari(r) {
  const o = {};
  for (const k in K) { const v = oranBul(r, K[k]); if (v) o[k] = v; }
  return o;
}
function sonucCsvDonustur(metin, sezon, lig) {
  return csvOku(metin).filter(r => (!lig || !r.Div || r.Div === lig) && r.HomeTeam && r.FTHG !== '' && r.FTAG !== '').map(r => {
    const t = tarihOku(r.Date), hg = parseInt(r.FTHG), ag = parseInt(r.FTAG);
    if (t == null || isNaN(hg) || isNaN(ag)) return null;
    return { s: sezon, t, h: r.HomeTeam, a: r.AwayTeam, hg, ag, o: satirOranlari(r) };
  }).filter(Boolean);
}

// ---------- Veri durumu ----------
let VERI = null;      // { lig, maclar:[...], sezonlar:[...], zaman }
let MODEL = null;     // son kurulan model
let FIKSTUR = [];

function veriYukleKayit() {
  const lig = $('pLig').value;
  VERI = depo.al('veri_' + lig, null);
  MODEL = null;
  veriDurumYaz();
  if (VERI && VERI.maclar.length) modelKur();
  else { $('pModelAlan').classList.add('hide'); }
}
function veriKaydet() { if (VERI) depo.koy('veri_' + VERI.lig, VERI); }
function veriDurumYaz() {
  const e = $('pDurum');
  if (!VERI || !VERI.maclar.length) { e.className = 'msg mid'; e.innerHTML = 'Bu lig için henüz veri yok. <b>İnternetten indir</b> butonuna bas ya da CSV dosyası yükle.'; return; }
  const son = Math.max(...VERI.maclar.map(m => m.t));
  const sz = [...new Set(VERI.maclar.map(m => m.s))].sort().map(s => sezonAdi(s) + ' (' + VERI.maclar.filter(m => m.s === s).length + ')');
  e.className = 'msg ok';
  e.innerHTML = `✓ <b>${VERI.maclar.length.toLocaleString('tr-TR')} maç</b> yüklü · son maç ${new Date(son).toLocaleDateString('tr-TR', {timeZone:'UTC'})}<br><small>${sz.join(' · ')}</small>`;
}
function maclariBirlestir(yeni) {
  const anahtar = m => m.t + '|' + m.h + '|' + m.a, harita = new Map();
  (VERI ? VERI.maclar : []).forEach(m => harita.set(anahtar(m), m));
  yeni.forEach(m => harita.set(anahtar(m), m));
  return [...harita.values()].sort((a, b) => a.t - b.t);
}

async function veriIndir() {
  const lig = $('pLig').value, kodlar = sezonKodlari(4), btn = $('pIndirBtn');
  btn.disabled = true; let eklenen = 0, hatalar = [];
  if (!VERI || VERI.lig !== lig) VERI = { lig, maclar: [] };
  for (const k of kodlar) {
    btn.textContent = sezonAdi(k) + ' indiriliyor…';
    try {
      const m = sonucCsvDonustur(await indir(VERI_ADRES + k + '/' + lig + '.csv'), k, lig);
      if (m.length) { VERI.maclar = maclariBirlestir(m); eklenen += m.length; }
    } catch (e) { hatalar.push(sezonAdi(k) + ': ' + e.message); }
  }
  btn.disabled = false; btn.textContent = '⬇ İnternetten indir';
  VERI.zaman = Date.now();
  if (eklenen) { veriKaydet(); toast(eklenen + ' maç indirildi'); modelKur(); }
  veriDurumYaz();
  if (!eklenen) {
    $('pDurum').className = 'msg bad';
    $('pDurum').innerHTML = 'İndirilemedi. İnternet bağlantını kontrol et. Olmazsa football-data.co.uk sitesinden lig dosyasını (ör. T1.csv) telefona indirip <b>Dosyadan yükle</b> ile seç.<br><small>' + esc(hatalar.join(' · ')) + '</small>';
  }
  fiksturIndir(true);
}

function dosyadanYukle(input) {
  const dosyalar = [...input.files]; if (!dosyalar.length) return;
  const lig = $('pLig').value;
  if (!VERI || VERI.lig !== lig) VERI = { lig, maclar: [] };
  let kalan = dosyalar.length, eklenen = 0;
  dosyalar.forEach(f => {
    const r = new FileReader();
    r.onload = () => {
      const satirlar = csvOku(r.result);
      // Sezonu tarihten bul (Temmuz sonrası yeni sezon)
      const m = sonucCsvDonustur(r.result, null, null).filter(x => { const d = satirlar.find(s => s.HomeTeam === x.h); return !d || !d.Div || d.Div === lig; });
      m.forEach(x => { const d = new Date(x.t), y = d.getUTCMonth() >= 6 ? d.getUTCFullYear() : d.getUTCFullYear() - 1; x.s = String(y % 100).padStart(2, '0') + String((y + 1) % 100).padStart(2, '0'); });
      if (m.length) { VERI.maclar = maclariBirlestir(m); eklenen += m.length; }
      if (--kalan === 0) {
        input.value = '';
        if (eklenen) { veriKaydet(); toast(eklenen + ' maç yüklendi'); modelKur(); } else toast('Dosyada maç bulunamadı');
        veriDurumYaz();
      }
    };
    r.readAsText(f, 'ISO-8859-1');
  });
}
function veriSil() { if (!VERI) return; localStorage.removeItem('veri_' + VERI.lig); VERI = null; MODEL = null; veriDurumYaz(); $('pModelAlan').classList.add('hide'); toast('Veri silindi'); }

// ---------- Dixon-Coles modeli ----------
// log(λ_ev)  = μ + ev_avantajı + hücum_ev − savunma_dep
// log(λ_dep) = μ + hücum_dep − savunma_ev
// Eski maçların ağırlığı her gün exp(−ξ) ile azalır. Düşük skorlar için ρ düzeltmesi.
function dcTau(x, y, l, m, r) {
  if (x === 0 && y === 0) return 1 - l * m * r;
  if (x === 0 && y === 1) return 1 + l * r;
  if (x === 1 && y === 0) return 1 + m * r;
  if (x === 1 && y === 1) return 1 - r;
  return 1;
}
function modelKurHesap(maclar, refT, sec = {}) {
  const xi = sec.xi ?? 0.0019, reg = sec.reg ?? 3, onceki = sec.onceki;
  const veri = [];
  for (const m of maclar) {
    if (m.t >= refT) continue;
    const gun = (refT - m.t) / GUN; if (gun > 1100) continue;
    veri.push({ m, w: Math.exp(-xi * gun) });
  }
  const takimlar = [...new Set(veri.flatMap(v => [v.m.h, v.m.a]))].sort();
  const ix = {}; takimlar.forEach((t, i) => ix[t] = i);
  const n = takimlar.length, att = new Float64Array(n), def = new Float64Array(n);
  let mu = 0.1, ev = 0.25;
  if (onceki) { mu = onceki.mu; ev = onceki.ev; takimlar.forEach((t, i) => { if (onceki.att[t] != null) { att[i] = onceki.att[t]; def[i] = onceki.def[t]; } }); }
  const V = veri.map(v => ({ h: ix[v.m.h], a: ix[v.m.a], x: v.m.hg, y: v.m.ag, w: v.w }));
  const tekrar = sec.tekrar ?? (onceki ? 12 : 60);
  const g = new Float64Array(n), h = new Float64Array(n);
  // Blok blok Newton adımları: önce genel seviye, sonra hücum, sonra savunma.
  for (let it = 0; it < tekrar; it++) {
    // 1) μ ve ev avantajı
    let gMu = 0, hMu = 0, gEv = 0, hEv = 0;
    for (const v of V) {
      const l = Math.exp(mu + ev + att[v.h] - def[v.a]), m = Math.exp(mu + att[v.a] - def[v.h]);
      gMu += v.w * (v.x - l + v.y - m); hMu += v.w * (l + m); gEv += v.w * (v.x - l); hEv += v.w * l;
    }
    mu += gMu / (hMu + 1e-9);
    let gE2 = 0, hE2 = 0;
    for (const v of V) { const l = Math.exp(mu + ev + att[v.h] - def[v.a]); gE2 += v.w * (v.x - l); hE2 += v.w * l; }
    ev += (gE2 - 1 * (ev - 0.25)) / (hE2 + 1);
    // 2) hücum gücü
    g.fill(0); h.fill(0);
    for (const v of V) {
      const l = Math.exp(mu + ev + att[v.h] - def[v.a]), m = Math.exp(mu + att[v.a] - def[v.h]);
      g[v.h] += v.w * (v.x - l); h[v.h] += v.w * l; g[v.a] += v.w * (v.y - m); h[v.a] += v.w * m;
    }
    for (let i = 0; i < n; i++) att[i] += (g[i] - reg * att[i]) / (h[i] + reg);
    // 3) savunma gücü
    g.fill(0); h.fill(0);
    for (const v of V) {
      const l = Math.exp(mu + ev + att[v.h] - def[v.a]), m = Math.exp(mu + att[v.a] - def[v.h]);
      g[v.a] -= v.w * (v.x - l); h[v.a] += v.w * l; g[v.h] -= v.w * (v.y - m); h[v.h] += v.w * m;
    }
    for (let i = 0; i < n; i++) def[i] += (g[i] - reg * def[i]) / (h[i] + reg);
    // Ortalamaları sıfıra çek (λ değişmez)
    let ma = 0, md = 0;
    for (let i = 0; i < n; i++) { ma += att[i]; md += def[i]; }
    ma /= n || 1; md /= n || 1;
    for (let i = 0; i < n; i++) { att[i] -= ma; def[i] -= md; }
    mu += ma - md;
  }
  // ρ için tarama
  let rho = 0, enIyi = -Infinity;
  for (let r = -0.25; r <= 0.151; r += 0.01) {
    let s = 0, gecersiz = false;
    for (const v of V) {
      if (v.x > 1 || v.y > 1) continue;
      const l = Math.exp(mu + ev + att[v.h] - def[v.a]), m = Math.exp(mu + att[v.a] - def[v.h]);
      const t = dcTau(v.x, v.y, l, m, r); if (t <= 0) { gecersiz = true; break; }
      s += v.w * Math.log(t);
    }
    if (!gecersiz && s > enIyi) { enIyi = s; rho = r; }
  }
  const A = {}, D = {}, sayac = {};
  takimlar.forEach((t, i) => { A[t] = att[i]; D[t] = def[i]; sayac[t] = 0; });
  veri.forEach(v => { if (refT - v.m.t < 400 * GUN) { sayac[v.m.h]++; sayac[v.m.a]++; } });
  return { mu, ev, att: A, def: D, rho, takimlar, sayac, macSayisi: V.length, refT };
}
function modelTahmin(M, ev, dep) {
  const l = Math.exp(M.mu + M.ev + (M.att[ev] || 0) - (M.def[dep] || 0));
  const m = Math.exp(M.mu + (M.att[dep] || 0) - (M.def[ev] || 0));
  const N = 10, mat = []; let top = 0;
  for (let i = 0; i <= N; i++) { mat.push([]); for (let j = 0; j <= N; j++) { const q = Math.max(0, dcTau(i, j, l, m, M.rho) * poisson(l, i) * poisson(m, j)); mat[i].push(q); top += q; } }
  let p1 = 0, pX = 0, p2 = 0, u15 = 0, u25 = 0, u35 = 0, kg = 0; const skor = [];
  for (let i = 0; i <= N; i++) for (let j = 0; j <= N; j++) {
    const q = mat[i][j] / top; skor.push({ i, j, q });
    if (i > j) p1 += q; else if (i === j) pX += q; else p2 += q;
    if (i + j >= 2) u15 += q; if (i + j >= 3) u25 += q; if (i + j >= 4) u35 += q;
    if (i > 0 && j > 0) kg += q;
  }
  skor.sort((a, b) => b.q - a.q);
  return { l, m, p1, pX, p2, u15, u25, u35, kg, skor };
}

// ---------- Arayüz: model ----------
function modelKur() {
  if (!VERI || VERI.maclar.length < 60) { $('pModelAlan').classList.add('hide'); return; }
  const son = Math.max(...VERI.maclar.map(m => m.t));
  MODEL = modelKurHesap(VERI.maclar, son + GUN, { xi: (num('pXi') ?? 1.9) / 1000 });
  $('pModelAlan').classList.remove('hide');
  // Takım seçimleri: son 400 günde oynayan takımlar
  const aktif = MODEL.takimlar.filter(t => MODEL.sayac[t] > 0).sort((a, b) => a.localeCompare(b, 'tr'));
  ['pEv', 'pDep'].forEach((id, k) => {
    const e = $(id), eski = e.value || depo.al('alanlar', {})[id];
    e.innerHTML = aktif.map(t => `<option>${esc(t)}</option>`).join('');
    e.value = aktif.includes(eski) ? eski : aktif[k] || aktif[0];
  });
  // Güç tablosu
  const sira = aktif.map(t => ({ t, a: MODEL.att[t], d: MODEL.def[t] })).sort((x, y) => (y.a + y.d) - (x.a + x.d));
  $('pGuc').innerHTML = '<tr><th>#</th><th>Takım</th><th class="n">Hücum</th><th class="n">Savunma</th><th class="n">Güç</th></tr>' +
    sira.map((s, i) => `<tr><td>${i + 1}</td><td>${esc(s.t)}</td><td class="n">${sayi(Math.exp(s.a))}×</td><td class="n">${sayi(Math.exp(-s.d))}×</td><td class="n"><b class="${s.a + s.d >= 0 ? 'pos' : 'neg'}">${isaretli((s.a + s.d) * 100, x => sayi(x, 0))}</b></td></tr>`).join('');
  $('pParam').innerHTML = `Lig ortalaması: deplasman takımı maç başı <b>${sayi(Math.exp(MODEL.mu))}</b> gol · Ev avantajı: <b>${sayi(Math.exp(MODEL.ev))}×</b> gol · Düşük skor düzeltmesi ρ = <b>${sayi(MODEL.rho)}</b> · Modelde ağırlıklı <b>${MODEL.macSayisi}</b> maç.`;
  // Test edilecek sezon seçimi
  const sz = [...new Set(VERI.maclar.map(m => m.s))].sort().reverse();
  const sEl = $('bSezon'), eskiS = sEl.value;
  sEl.innerHTML = sz.slice(0, -1).map(s => `<option value="${s}">${sezonAdi(s)}</option>`).join('') || '<option value="">Önce en az 2 sezon yükle</option>';
  if ([...sEl.options].some(o => o.value === eskiS)) sEl.value = eskiS;
  if ($('pTahminSonuc').dataset.acik) pTahmin();
  fiksturCiz();
}

function karmaIhtimal(pModel, oranlar) {
  const w = Math.min(100, Math.max(0, num('pAgirlik') ?? 50)) / 100;
  const piy = payCikar(oranlar);
  if (!piy) return { p: pModel, piy: null };
  return { p: pModel.map((x, i) => w * x + (1 - w) * piy[i]), piy };
}

let SON_PRO = null;
function pTahmin() {
  if (!MODEL) return;
  const ev = $('pEv').value, dep = $('pDep').value;
  if (ev === dep) { toast('İki farklı takım seç'); return; }
  const T = modelTahmin(MODEL, ev, dep);
  const o1x2 = [num('pO1'), num('pOX'), num('pO2')], ou = [num('pOU'), num('pOA')];
  const k1 = karmaIhtimal([T.p1, T.pX, T.p2], o1x2.every(Boolean) ? o1x2 : null);
  const k2 = karmaIhtimal([T.u25, 1 - T.u25], ou.every(Boolean) ? ou : null);
  const satirlar = [
    { ad: '1 (' + ev + ')', mod: T.p1, piy: k1.piy && k1.piy[0], p: k1.p[0], o: o1x2[0] },
    { ad: 'X (Beraberlik)', mod: T.pX, piy: k1.piy && k1.piy[1], p: k1.p[1], o: o1x2[1] },
    { ad: '2 (' + dep + ')', mod: T.p2, piy: k1.piy && k1.piy[2], p: k1.p[2], o: o1x2[2] },
    { ad: '2.5 Üst', mod: T.u25, piy: k2.piy && k2.piy[0], p: k2.p[0], o: ou[0] },
    { ad: '2.5 Alt', mod: 1 - T.u25, piy: k2.piy && k2.piy[1], p: k2.p[1], o: ou[1] },
    { ad: '1.5 Üst', mod: T.u15, p: T.u15 }, { ad: '3.5 Üst', mod: T.u35, p: T.u35 },
    { ad: 'KG Var', mod: T.kg, p: T.kg }, { ad: 'KG Yok', mod: 1 - T.kg, p: 1 - T.kg },
  ];
  SON_PRO = { mac: ev + ' - ' + dep, satirlar };
  const piyVar = satirlar.some(s => s.piy != null);
  let h = `<p class="hint">Beklenen gol: <b>${esc(ev)} ${sayi(T.l)}</b> · <b>${esc(dep)} ${sayi(T.m)}</b>${piyVar ? ` · Son ihtimal = model %${num('pAgirlik') ?? 50} + piyasa %${100 - (num('pAgirlik') ?? 50)}` : ''}</p>
    <table><tr><th>Bahis</th><th class="n">Model</th>${piyVar ? '<th class="n">Piyasa</th>' : ''}<th class="n">Adil oran</th><th class="n">Durum</th></tr>`;
  satirlar.forEach((s, k) => {
    h += `<tr><td>${esc(s.ad)}<div class="bar"><i style="width:${(s.p * 100).toFixed(1)}%"></i></div></td><td class="n">${yuzde(s.mod)}</td>${piyVar ? `<td class="n">${s.piy != null ? yuzde(s.piy) : '—'}</td>` : ''}<td class="n">${sayi(1 / s.p)}</td>
      <td class="n">${s.o ? degerEtiketi(s.p, s.o) + '<br>' : ''}<button class="sm mini" onclick="proKupona(${k})">+Kupon</button> <button class="sm mini" onclick="proDeftere(${k})">+Defter</button></td></tr>`;
  });
  h += '</table><h3>En olası skorlar</h3><div class="scores">' + T.skor.slice(0, 6).map(s => `<div><b>${s.i} - ${s.j}</b><small>${yuzde(s.q)}</small></div>`).join('') + '</div>';
  if (MODEL.sayac[ev] < 8 || MODEL.sayac[dep] < 8) h += '<div class="msg mid">⚠ Takımlardan birinin son 1 yılda az maçı var (yeni çıkmış olabilir). Tahmin daha belirsiz.</div>';
  $('pTahminSonuc').innerHTML = h; $('pTahminSonuc').dataset.acik = 1; $('pTahminKart').classList.remove('hide');
  setTimeout(() => $('pTahminKart').scrollIntoView({ behavior: 'smooth' }), 50);
}
function proKupona(k) {
  const s = SON_PRO.satirlar[k];
  kupon.push({ ad: SON_PRO.mac + ' · ' + s.ad, oran: s.o || +(1 / s.p).toFixed(2), tahmin: +(s.p * 100).toFixed(1) });
  bacakCiz(); kuponKaydet(); toast('Kupona eklendi (' + kupon.length + ' maç)');
}
function proDeftere(k) {
  const s = SON_PRO.satirlar[k];
  defterFormDoldur({ mac: SON_PRO.mac, secim: s.ad.replace(/ \(.*\)$/, ''), oran: s.o || '', ihtimal: +(s.p * 100).toFixed(1) });
}

// ---------- Fikstür ----------
async function fiksturIndir(sessiz) {
  const btn = $('fBtn'); btn.disabled = true; btn.textContent = 'İndiriliyor…';
  try {
    const r = csvOku(await indir(FIKSTUR_ADRES));
    FIKSTUR = r.filter(x => x.HomeTeam).map(x => ({ lig: x.Div, t: tarihOku(x.Date), saat: x.Time, h: x.HomeTeam, a: x.AwayTeam, o: satirOranlari(x) }));
    depo.koy('fikstur', { zaman: Date.now(), maclar: FIKSTUR });
    if (!sessiz) toast('Fikstür güncellendi');
  } catch (e) { if (!sessiz) toast('Fikstür indirilemedi: ' + e.message); }
  btn.disabled = false; btn.textContent = '⬇ Yaklaşan maçları indir';
  fiksturCiz();
}
function fiksturCiz() {
  const e = $('fListe'), lig = $('pLig').value;
  const liste = FIKSTUR.filter(f => f.lig === lig && f.t && f.t >= Date.now() - 2 * GUN);
  if (!liste.length) { e.innerHTML = '<p class="hint">Bu lig için yaklaşan maç yok. Butona basarak indir (sezon arasında boş olabilir).</p>'; return; }
  e.innerHTML = liste.slice(0, 40).map((f, i) => {
    const o = f.o.avg || f.o.b365 || f.o.ps, en = f.o.max || o;
    let sat = '';
    if (MODEL && MODEL.att[f.h] != null && MODEL.att[f.a] != null) {
      const T = modelTahmin(MODEL, f.h, f.a), k = karmaIhtimal([T.p1, T.pX, T.p2], o);
      sat = ['1', 'X', '2'].map((ad, j) => `<div class="fo"><small>${ad}</small><b>${yuzde(k.p[j], 0)}</b>${en ? `<span>${sayi(en[j])}</span>${degerEtiketi(k.p[j], en[j])}` : ''}</div>`).join('');
    } else sat = '<p class="hint">Takım modelde yok (yeni çıkmış olabilir).</p>';
    return `<div class="fmac"><div class="fbas"><b>${esc(f.h)} - ${esc(f.a)}</b><small>${new Date(f.t).toLocaleDateString('tr-TR', {timeZone:'UTC', day:'numeric', month:'short'})} ${esc(f.saat || '')}</small></div>
      <div class="fsat">${sat}</div><button class="sm mini" onclick="fiksturAnaliz(${FIKSTUR.indexOf(f)})">Detaylı analiz →</button></div>`;
  }).join('') + '<p class="hint" style="margin-top:8px">Oranlar sitelerin <b>en yüksek</b> oranı, yüzdeler modelin (piyasa ile harmanlanmış) ihtimali.</p>';
}
function fiksturAnaliz(i) {
  const f = FIKSTUR[i]; if (!f) return;
  if (![...$('pEv').options].some(o => o.value === f.h) || ![...$('pDep').options].some(o => o.value === f.a)) { toast('Takım modelde yok'); return; }
  $('pEv').value = f.h; $('pDep').value = f.a;
  const o = f.o.max || f.o.avg || f.o.b365, ou = f.o.ouMax || f.o.ouAvg || f.o.ouB365;
  ['pO1', 'pOX', 'pO2'].forEach((id, j) => $(id).value = o ? o[j] : '');
  ['pOU', 'pOA'].forEach((id, j) => $(id).value = ou ? ou[j] : '');
  pTahmin();
}

// ---------- Geçmiş sezon testi ----------
function geriTest() {
  if (!VERI) return;
  const sezon = $('bSezon').value; if (!sezon) { toast('Önce en az 2 sezon yükle'); return; }
  const esik = (num('bEsik') ?? 5) / 100, w = Math.min(100, Math.max(0, num('pAgirlik') ?? 50)) / 100, kaynak = $('bKaynak').value;
  const pazar1x2 = $('b1x2').checked, pazarOU = $('bOU').checked, maxOran = num('bMaxOran') ?? 6;
  const xi = (num('pXi') ?? 1.9) / 1000;
  const btn = $('bBtn'); btn.disabled = true; btn.textContent = 'Hesaplanıyor…';
  setTimeout(() => {
    const t0 = performance.now();
    const maclar = VERI.maclar, test = maclar.filter(m => m.s === sezon);
    const gunler = [...new Set(test.map(m => m.t))].sort((a, b) => a - b);
    let M = null; const bahisler = [], ll = { mod: 0, kar: 0, ac: 0, kap: 0, n: 0 };
    let degerlendirilen = 0, evOrt = { n: 0, kar: 0 }, evMax = { n: 0, kar: 0 };
    const kaynakAdi = { ps: 'ps', avg: 'avg', max: 'max' }[kaynak];
    for (const g of gunler) {
      const egitim = maclar.filter(m => m.t < g);
      if (egitim.length < 150) continue;
      M = modelKurHesap(maclar, g, { xi, onceki: M });
      for (const m of test.filter(x => x.t === g)) {
        if ((M.sayac[m.h] || 0) < 5 || (M.sayac[m.a] || 0) < 5) continue;
        const T = modelTahmin(M, m.h, m.a);
        degerlendirilen++;
        const sonuc = m.hg > m.ag ? 0 : m.hg === m.ag ? 1 : 2;
        const acik = m.o[kaynakAdi] || m.o.avg, kap = m.o.kap, pAc = payCikar(acik), pKap = payCikar(kap);
        const pm = [T.p1, T.pX, T.p2];
        // Tahmin kalitesi (log kaybı: düşük = iyi)
        if (pAc && pKap) {
          const karma = pm.map((x, i) => w * x + (1 - w) * pAc[i]);
          ll.mod -= Math.log(pm[sonuc]); ll.kar -= Math.log(karma[sonuc]); ll.ac -= Math.log(pAc[sonuc]); ll.kap -= Math.log(pKap[sonuc]); ll.n++;
        }
        // Oran karşılaştırma örneği: her maçta ev sahibine oynamak
        if (m.o.avg) { evOrt.n++; evOrt.kar += sonuc === 0 ? m.o.avg[0] - 1 : -1; }
        if (m.o.max) { evMax.n++; evMax.kar += sonuc === 0 ? m.o.max[0] - 1 : -1; }
        const pazarlar = [];
        if (pazar1x2 && acik) pazarlar.push({ ad: ['1', 'X', '2'], pm, o: acik, kap, sonuc });
        const ouA = m.o['ou' + kaynakAdi[0].toUpperCase() + kaynakAdi.slice(1)] || m.o.ouAvg;
        if (pazarOU && ouA) pazarlar.push({ ad: ['2.5 Üst', '2.5 Alt'], pm: [T.u25, 1 - T.u25], o: ouA, kap: m.o.ouKap, sonuc: m.hg + m.ag >= 3 ? 0 : 1 });
        for (const pz of pazarlar) {
          const piy = payCikar(pz.o), pk = payCikar(pz.kap);
          pz.pm.forEach((x, i) => {
            const p = piy ? w * x + (1 - w) * piy[i] : x, o = pz.o[i];
            if (o > maxOran || p * o - 1 < esik) return;
            const kar = pz.sonuc === i ? o - 1 : -1;
            bahisler.push({ t: m.t, mac: m.h + ' - ' + m.a, secim: pz.ad[i], oran: o, p, kar, tutar: 1, clv: pk ? o * pk[i] - 1 : null });
          });
        }
      }
    }
    btn.disabled = false; btn.textContent = 'Sezonu test et';
    geriTestYaz({ sezon, bahisler, ll, degerlendirilen, evOrt, evMax, sure: performance.now() - t0, esik, w });
  }, 30);
}
function geriTestYaz(r) {
  const b = r.bahisler, n = b.length, kar = b.reduce((s, x) => s + x.kar, 0), kazanan = b.filter(x => x.kar > 0).length;
  const clvli = b.filter(x => x.clv != null), clv = clvli.length ? clvli.reduce((s, x) => s + x.clv, 0) / clvli.length : null;
  const yenen = clvli.filter(x => x.clv > 0).length;
  const st = sansTesti(b), ll = r.ll, f = x => ll.n ? sayi(x / ll.n, 4) : '—';
  const enIyiLL = Math.min(ll.mod, ll.kar, ll.kap);
  let h = `<h2>${sezonAdi(r.sezon)} sonucu</h2><p class="hint">${r.degerlendirilen} maç değerlendirildi. Her maç, sadece o tarihten <b>önceki</b> verilerle tahmin edildi (geleceği bilmeden). Bahis başına 1 birim yatırıldığı varsayıldı.</p>`;
  if (!n) h += `<div class="msg mid">Bu ayarlarla hiç bahis çıkmadı. Değer eşiğini düşür ya da model ağırlığını artır.</div>`;
  else {
    h += `<div class="big">
      <div class="stat"><b>${n}</b><small>Bahis sayısı (${yuzde(kazanan / n, 0)} tuttu)</small></div>
      <div class="stat"><b class="${kar >= 0 ? 'pos' : 'neg'}">${isaretli(kar / n * 100, x => sayi(x, 1))}%</b><small>Getiri (ROI)</small></div>
      <div class="stat"><b class="${kar >= 0 ? 'pos' : 'neg'}">${isaretli(kar, x => sayi(x, 1))}</b><small>Net kâr (birim)</small></div>
      <div class="stat"><b class="${clv > 0 ? 'pos' : 'neg'}">${clv == null ? '—' : isaretli(clv * 100, x => sayi(x, 1)) + '%'}</b><small>Ortalama CLV · ${clvli.length ? yuzde(yenen / clvli.length, 0) : '—'} kapanışı yendi</small></div></div>
      <canvas id="bGrafik" width="700" height="380"></canvas>
      <div class="msg ${st && st.kar > 0 && st.p < 0.05 ? 'ok' : st && st.kar < 0 ? 'bad' : 'mid'}">${sansMetni(st)}</div>`;
  }
  h += `<h3>Tahmin kalitesi (1X2, log kaybı: düşük olan daha iyi)</h3>
    <table><tr><th>Tahminci</th><th class="n">Log kaybı</th></tr>
    <tr><td>Sadece model</td><td class="n">${f(ll.mod)}${ll.mod === enIyiLL ? ' 🏆' : ''}</td></tr>
    <tr><td>Model + piyasa (%${Math.round(r.w * 100)} model)</td><td class="n">${f(ll.kar)}${ll.kar === enIyiLL ? ' 🏆' : ''}</td></tr>
    <tr><td>Piyasa (maç öncesi oran)</td><td class="n">${f(ll.ac)}</td></tr>
    <tr><td>Piyasa (kapanış oranı)</td><td class="n">${f(ll.kap)}${ll.kap === enIyiLL ? ' 🏆' : ''}</td></tr></table>`;
  const yorum = !ll.n ? '' : ll.kap <= Math.min(ll.mod, ll.kar)
    ? 'Kapanış oranları modelden daha iyi tahmin yaptı. Bu normaldir: piyasa, modelin bilmediği sakatlık, kadro ve haber bilgisini de içerir. Bu yüzden "değerli" bahisleri dikkatle değerlendir.'
    : 'Model bu sezon kapanış oranlarından daha iyi tahmin yapmış görünüyor. Bu nadir bir durum, başka sezonlarda da test et; tek sezon şans olabilir.';
  h += `<p class="hint" style="margin-top:8px">${yorum}</p>`;
  if (r.evOrt.n && r.evMax.n) h += `<h3>En iyi oranı seçmenin etkisi</h3><p class="hint">Her maçta körlemesine ev sahibine oynasaydın: piyasa <b>ortalama</b> oranıyla getirin <b class="${r.evOrt.kar >= 0 ? 'pos' : 'neg'}">${isaretli(r.evOrt.kar / r.evOrt.n * 100, x => sayi(x, 1))}%</b>, sitelerdeki <b>en yüksek</b> oranla <b class="${r.evMax.kar >= 0 ? 'pos' : 'neg'}">${isaretli(r.evMax.kar / r.evMax.n * 100, x => sayi(x, 1))}%</b> olurdu. Aynı bahis, sadece daha iyi oranla bu kadar fark eder.</p>`;
  if (n) h += `<h3>Son bahisler</h3><table><tr><th>Maç</th><th>Seçim</th><th class="n">Oran</th><th class="n">Sonuç</th></tr>` +
    b.slice(-12).reverse().map(x => `<tr><td><small>${new Date(x.t).toLocaleDateString('tr-TR', {timeZone:'UTC', day:'numeric', month:'short'})}</small> ${esc(x.mac)}</td><td>${esc(x.secim)}</td><td class="n">${sayi(x.oran)}</td><td class="n ${x.kar > 0 ? 'pos' : 'neg'}">${x.kar > 0 ? '✓' : '✗'}</td></tr>`).join('') + '</table>';
  $('bSonuc').innerHTML = h; $('bSonuc').classList.remove('hide');
  if (n) { let s = 0; const seri = [0, ...b.map(x => s += x.kar)]; cizgiGrafik($('bGrafik'), [{ veri: seri, renk: '#F5B841', kalin: 4 }], { taban: 0, xEtiket: 'Bahis sayısı →' }); }
  setTimeout(() => $('bSonuc').scrollIntoView({ behavior: 'smooth' }), 50);
}

function proBaslat() {
  $('pLig').innerHTML = LIGLER.map(([k, a]) => `<option value="${k}">${a}</option>`).join('');
  const d = depo.al('alanlar', {}); if (d.pLig) $('pLig').value = d.pLig;
  const f = depo.al('fikstur', null); if (f) FIKSTUR = f.maclar || [];
  veriYukleKayit();
}
