// ===== Bahis defteri, CLV, limitler, Kelly =====
let defter = [];
const defterKaydet = () => depo.koy('defter', defter);
const bahisKar = b => b.sonuc === 'kazandi' ? b.tutar * (b.oran - 1) : b.sonuc === 'kaybetti' ? -b.tutar : 0;
const sonuclandi = b => b.sonuc === 'kazandi' || b.sonuc === 'kaybetti' || b.sonuc === 'iade';

function guncelKasa() { return (num('dKasa') || 0) + defter.filter(sonuclandi).reduce((s, b) => s + bahisKar(b), 0); }
function haftaBasi(d) { const t = new Date(d + 'T00:00:00'); const g = (t.getDay() + 6) % 7; t.setDate(t.getDate() - g); return t.toISOString().slice(0, 10); }
// Dönemdeki risk: kesinleşmiş net kayıp + bekleyen bahislerin tutarı
function donemRisk(filtre) {
  const b = defter.filter(filtre);
  const kayip = -b.filter(sonuclandi).reduce((s, x) => s + bahisKar(x), 0);
  const bekleyen = b.filter(x => x.sonuc === 'bekliyor').reduce((s, x) => s + x.tutar, 0);
  return { kayip, bekleyen, risk: kayip + bekleyen };
}
function limitDurumu(yeniTutar = 0, tarih = bugunStr()) {
  const gun = donemRisk(b => b.tarih === tarih), hb = haftaBasi(tarih);
  const hafta = donemRisk(b => b.tarih >= hb && b.tarih <= tarih);
  const gL = num('dGunLimit'), hL = num('dHaftaLimit'), mxY = num('dMaxYuzde'), kasa = guncelKasa();
  const uyari = [];
  if (gL && gun.risk + yeniTutar > gL) uyari.push(`Günlük limitin ${tl(gL)}. Bugün risk altındaki toplam ${tl(gun.risk + yeniTutar)} olacak.`);
  if (hL && hafta.risk + yeniTutar > hL) uyari.push(`Haftalık limitin ${tl(hL)}. Bu hafta risk altındaki toplam ${tl(hafta.risk + yeniTutar)} olacak.`);
  if (mxY && kasa > 0 && yeniTutar > kasa * mxY / 100) uyari.push(`Bu bahis kasanın ${yuzde(yeniTutar / kasa)} kadarı. Kendi kuralın en fazla %${mxY}.`);
  return { gun, hafta, gL, hL, uyari };
}

function kellyOneri() {
  const o = num('fOran'), p = (num('fIht') || 0) / 100, e = $('fOneri');
  if (!o || o <= 1 || !p) { e.innerHTML = 'İhtimalini yazarsan sana önerilen tutarı hesaplarım.'; e.className = 'tsonuc'; return; }
  const b = o - 1, f = (b * p - (1 - p)) / b, kasa = guncelKasa(), kesir = num('dKelly') || 0.25, mxY = num('dMaxYuzde') || 100;
  if (f <= 0) { e.className = 'tsonuc bad'; e.innerHTML = `Beklenen getiri ${sayi((p * o - 1) * 100, 1)}%. Önerilen tutar: <b>0 TL</b> (bu bahis uzun vadede kaybettirir).`; return; }
  const oneri = Math.min(f * kesir, mxY / 100) * kasa;
  e.className = 'tsonuc ok';
  e.innerHTML = `Beklenen getiri +${sayi((p * o - 1) * 100, 1)}%. Önerilen tutar: <b>${tl(oneri)}</b> (kasanın ${yuzde(oneri / Math.max(kasa, 1))}). <a href="#" onclick="$('fTutar').value=${Math.max(1, Math.round(oneri))};limitGoster();return false">Kullan</a>`;
}
function limitGoster() {
  const t = num('fTutar') || 0, L = limitDurumu(t, $('fTarih').value || bugunStr());
  $('fLimit').innerHTML = L.uyari.length ? `<div class="msg bad">⛔ ${L.uyari.join('<br>')}<br><b>Bugün burada durmanı öneririm.</b></div>` : '';
}
function defterFormDoldur(d) {
  sekme('s-defter');
  $('fTarih').value = bugunStr(); $('fMac').value = d.mac || ''; $('fSecim').value = d.secim || '';
  $('fOran').value = d.oran || ''; $('fIht').value = d.ihtimal ?? ''; if (d.tutar) $('fTutar').value = d.tutar;
  kellyOneri(); limitGoster();
  setTimeout(() => $('fKart').scrollIntoView({ behavior: 'smooth' }), 80);
  if (!d.oran) toast('Sitenin oranını yazmayı unutma');
}
function bahisEkle() {
  const b = { id: Date.now(), tarih: $('fTarih').value || bugunStr(), mac: $('fMac').value.trim(), secim: $('fSecim').value.trim(),
    oran: num('fOran'), tutar: num('fTutar'), ihtimal: num('fIht'), kapanis: null, sonuc: 'bekliyor' };
  if (!b.mac || !b.oran || b.oran <= 1 || !b.tutar || b.tutar <= 0) { toast('Maç, oran ve tutarı doldur'); return; }
  const L = limitDurumu(b.tutar, b.tarih);
  if (L.uyari.length && !confirm('Limitini aşıyorsun:\n\n' + L.uyari.join('\n') + '\n\nYine de kaydedilsin mi?')) return;
  defter.push(b); defterKaydet();
  ['fMac', 'fSecim', 'fOran', 'fIht'].forEach(id => $(id).value = '');
  kellyOneri(); limitGoster(); defterCiz(); toast('Bahis deftere yazıldı');
}
function bahisGuncelle(id, alan, deger) {
  const b = defter.find(x => x.id === id); if (!b) return;
  if (alan === 'kapanis') { const v = parseFloat(String(deger).replace(',', '.')); b.kapanis = v > 1 ? v : null; }
  else b[alan] = deger;
  defterKaydet(); defterCiz();
}
function bahisSil(id) { if (!confirm('Bu bahis silinsin mi?')) return; defter = defter.filter(x => x.id !== id); defterKaydet(); defterCiz(); }

let defterFiltre = 'hepsi';
function defterCiz() {
  // Kasa ve limit durumu
  const kasa = guncelKasa(), bas = num('dKasa') || 0, L = limitDurumu(0);
  const cubuk = (deger, limit) => limit ? `<div class="bar"><i style="width:${Math.min(100, deger / limit * 100)}%;background:${deger >= limit ? 'var(--bad)' : deger > limit * 0.7 ? 'var(--mid)' : 'var(--ok)'}"></i></div>` : '';
  $('dDurum').innerHTML = `<div class="big">
    <div class="stat"><b class="${kasa >= bas ? 'pos' : 'neg'}">${tl(kasa)}</b><small>Güncel kasa (başlangıç ${tl(bas)})</small></div>
    <div class="stat"><b>${tl(defter.filter(b => b.sonuc === 'bekliyor').reduce((s, b) => s + b.tutar, 0))}</b><small>Sonuç bekleyen bahisler</small></div>
    <div class="stat"><b>${tl(L.gun.risk)}</b><small>Bugünkü risk${L.gL ? ' / ' + tl(L.gL) : ''}</small>${cubuk(L.gun.risk, L.gL)}</div>
    <div class="stat"><b>${tl(L.hafta.risk)}</b><small>Bu haftaki risk${L.hL ? ' / ' + tl(L.hL) : ''}</small>${cubuk(L.hafta.risk, L.hL)}</div></div>
    ${(L.gL && L.gun.risk >= L.gL) || (L.hL && L.hafta.risk >= L.hL) ? '<div class="msg bad">⛔ Limitine ulaştın. Kendi koyduğun kurala uy ve bugün yeni bahis yapma.</div>' : ''}`;
  // İstatistikler
  const s = defter.filter(b => b.sonuc === 'kazandi' || b.sonuc === 'kaybetti');
  const yat = s.reduce((a, b) => a + b.tutar, 0), net = s.reduce((a, b) => a + bahisKar(b), 0), kaz = s.filter(b => b.sonuc === 'kazandi').length;
  const clvli = defter.filter(b => b.kapanis), clv = clvli.length ? clvli.reduce((a, b) => a + (b.oran / b.kapanis - 1), 0) / clvli.length : null;
  const ihtli = s.filter(b => b.ihtimal), bekIsabet = ihtli.length ? ihtli.reduce((a, b) => a + b.ihtimal / 100, 0) : null;
  let h = '';
  if (!s.length) h = '<p class="hint">Sonuçlanmış bahis olunca istatistiklerin burada görünür.</p>';
  else {
    h = `<div class="big">
      <div class="stat"><b class="${net >= 0 ? 'pos' : 'neg'}">${net >= 0 ? '+' : ''}${tl(net)}</b><small>Net kâr / zarar</small></div>
      <div class="stat"><b class="${net >= 0 ? 'pos' : 'neg'}">${isaretli(net / yat * 100, x => sayi(x, 1))}%</b><small>Getiri (ROI) · ${tl(yat)} yatırıldı</small></div>
      <div class="stat"><b>${yuzde(kaz / s.length, 0)}</b><small>İsabet · ${kaz}/${s.length} bahis${bekIsabet != null ? ` (beklenen ${yuzde(bekIsabet / ihtli.length, 0)})` : ''}</small></div>
      <div class="stat"><b>${sayi(s.reduce((a, b) => a + b.oran, 0) / s.length)}</b><small>Ortalama oran</small></div>
      <div class="stat"><b class="${clv > 0 ? 'pos' : clv < 0 ? 'neg' : ''}">${clv == null ? '—' : isaretli(clv * 100, x => sayi(x, 1)) + '%'}</b><small>Ortalama CLV · ${clvli.length ? yuzde(clvli.filter(b => b.oran > b.kapanis).length / clvli.length, 0) + ' kapanışı yendi' : 'kapanış oranı gir'}</small></div>
      <div class="stat"><b>${s.length}</b><small>Sonuçlanan bahis</small></div></div>
      <canvas id="dGrafik" width="700" height="360"></canvas>
      <div class="msg ${net >= 0 ? 'mid' : 'bad'}">${sansMetni(sansTesti(s.map(b => ({ tutar: b.tutar, oran: b.oran, kar: bahisKar(b) }))))}</div>
      ${clv != null ? `<p class="hint" style="margin-top:8px"><b>CLV nedir?</b> Aldığın oran maç başlarken (kapanışta) düşmüşse doğru tarafa oynamışsındır. Kârdan çok daha az bahisle beceriyi gösterir. Uzun vadede pozitif CLV olmadan kâr etmek neredeyse imkânsızdır.</p>` : ''}`;
  }
  $('dIstat').innerHTML = h;
  if (s.length) {
    const sirali = [...s].sort((a, b) => a.tarih.localeCompare(b.tarih) || a.id - b.id); let t = 0;
    cizgiGrafik($('dGrafik'), [{ veri: [0, ...sirali.map(b => t += bahisKar(b))], renk: '#F5B841', kalin: 4 }], { taban: 0, xEtiket: 'Bahis sayısı →' });
  }
  // Liste
  const liste = [...defter].filter(b => defterFiltre === 'hepsi' || (defterFiltre === 'bekliyor' ? b.sonuc === 'bekliyor' : b.sonuc !== 'bekliyor'))
    .sort((a, b) => b.tarih.localeCompare(a.tarih) || b.id - a.id);
  document.querySelectorAll('.filtre button').forEach(x => x.classList.toggle('on', x.dataset.f === defterFiltre));
  $('dListe').innerHTML = liste.length ? liste.map(b => {
    const k = bahisKar(b), dur = { bekliyor: '<span class="tag t-mid">Bekliyor</span>', kazandi: '<span class="tag t-ok">Kazandı</span>', kaybetti: '<span class="tag t-bad">Kaybetti</span>', iade: '<span class="tag">İade</span>' }[b.sonuc];
    return `<div class="bahis"><div class="bbas"><div><b>${esc(b.mac)}</b><small>${esc(b.secim)} · ${b.tarih.split('-').reverse().join('.')}</small></div>${dur}</div>
      <div class="bsat"><span>Oran <b>${sayi(b.oran)}</b></span><span>Tutar <b>${tl(b.tutar)}</b></span>${b.ihtimal ? `<span>İhtimal <b>%${sayi(b.ihtimal, 0)}</b></span>` : ''}${b.sonuc !== 'bekliyor' ? `<span class="${k >= 0 ? 'pos' : 'neg'}"><b>${k >= 0 ? '+' : ''}${tl(k)}</b></span>` : ''}</div>
      <div class="bislem"><label>Kapanış oranı</label><input type="number" step="0.01" inputmode="decimal" value="${b.kapanis ?? ''}" placeholder="maç başlarken" onchange="bahisGuncelle(${b.id},'kapanis',this.value)">
      ${b.kapanis ? `<span class="tag ${b.oran > b.kapanis ? 't-ok' : 't-bad'}">CLV ${isaretli((b.oran / b.kapanis - 1) * 100, x => sayi(x, 1))}%</span>` : ''}</div>
      <div class="bbtn"><button class="sm ${b.sonuc === 'kazandi' ? 'on' : ''}" onclick="bahisGuncelle(${b.id},'sonuc','kazandi')">✓ Kazandı</button><button class="sm ${b.sonuc === 'kaybetti' ? 'on' : ''}" onclick="bahisGuncelle(${b.id},'sonuc','kaybetti')">✗ Kaybetti</button><button class="sm ${b.sonuc === 'iade' ? 'on' : ''}" onclick="bahisGuncelle(${b.id},'sonuc','iade')">İade</button><button class="sm" onclick="bahisGuncelle(${b.id},'sonuc','bekliyor')">↺</button><button class="sm sil" onclick="bahisSil(${b.id})">🗑</button></div></div>`;
  }).join('') : '<p class="hint">Henüz bahis yok.</p>';
}
function defterFiltrele(f) { defterFiltre = f; defterCiz(); }
function yedekPaylas() { paylas(JSON.stringify({ uygulama: 'BahisSimulatoru', surum: 2, defter, alanlar: depo.al('alanlar', {}) })); }
function yedekYukle() {
  try {
    const d = JSON.parse($('yedekMetin').value);
    if (!Array.isArray(d.defter)) throw 0;
    if (!confirm(d.defter.length + ' bahis yüklenecek, mevcut defterin yerine geçecek. Devam?')) return;
    defter = d.defter; defterKaydet();
    if (d.alanlar) { depo.koy('alanlar', d.alanlar); alanlariYukle(); }
    $('yedekMetin').value = ''; defterCiz(); toast('Yedek yüklendi');
  } catch (e) { toast('Yedek metni okunamadı'); }
}

// ---------- Çoklu Kelly (aynı anda birden fazla bahis) ----------
let cokluBahis = [];
const cokluKaydet = () => depo.koy('coklu', cokluBahis);
function cokluCiz() {
  $('cListe').innerHTML = cokluBahis.map((b, i) => `<div class="leg">
    <div><label>${i + 1}. bahis</label><input value="${esc(b.ad)}" oninput="cokluBahis[${i}].ad=this.value;cokluKaydet()"></div>
    <div><label>Oran</label><input type="number" step="0.01" inputmode="decimal" value="${b.oran ?? ''}" oninput="cokluBahis[${i}].oran=parseFloat(this.value.replace(',','.'));cokluKaydet()"></div>
    <div><label>İhtimal %</label><input type="number" step="0.1" inputmode="decimal" value="${b.p ?? ''}" oninput="cokluBahis[${i}].p=parseFloat(this.value.replace(',','.'));cokluKaydet()"></div>
    <button class="x" onclick="cokluBahis.splice(${i},1);cokluCiz();cokluKaydet()">×</button></div>`).join('') || '<p class="hint">Bahis ekle.</p>';
}
function cokluEkle() { if (cokluBahis.length >= 10) { toast('En fazla 10 bahis'); return; } cokluBahis.push({ ad: '', oran: 2.1, p: 50 }); cokluCiz(); cokluKaydet(); }
// Beklenen log-kasa büyümesini en çoklayan oranlar (tüm kazan/kaybet kombinasyonları)
function cokluKellyHesap(bahisler, tavan) {
  const n = bahisler.length, f = new Float64Array(n), aktif = bahisler.map(b => b.p * b.o > 1);
  const K = 1 << n, olas = new Float64Array(K);
  for (let s = 0; s < K; s++) { let q = 1; for (let i = 0; i < n; i++) q *= (s >> i & 1) ? bahisler[i].p : 1 - bahisler[i].p; olas[s] = q; }
  aktif.forEach((a, i) => { if (a) f[i] = 0.01; });
  let lr = 0.05;
  for (let it = 0; it < 4000; it++) {
    const g = new Float64Array(n);
    for (let s = 0; s < K; s++) {
      let w = 1; for (let i = 0; i < n; i++) w += f[i] * ((s >> i & 1) ? bahisler[i].o - 1 : -1);
      if (w <= 1e-9) { w = 1e-9; }
      for (let i = 0; i < n; i++) g[i] += olas[s] * ((s >> i & 1) ? bahisler[i].o - 1 : -1) / w;
    }
    let top = 0;
    for (let i = 0; i < n; i++) { if (!aktif[i]) continue; f[i] = Math.max(0, f[i] + lr * g[i]); top += f[i]; }
    if (top > tavan) for (let i = 0; i < n; i++) f[i] *= tavan / top;
    if (it % 1000 === 999) lr *= 0.5;
  }
  return [...f];
}
function cokluHesap() {
  const b = cokluBahis.filter(x => x.oran > 1 && x.p > 0 && x.p < 100).map(x => ({ ad: x.ad, o: x.oran, p: x.p / 100 }));
  if (!b.length) { toast('Oran ve ihtimal gir'); return; }
  const kasa = num('cKasa') || guncelKasa(), kesir = num('dKelly') || 0.25;
  const f = cokluKellyHesap(b, 0.95), tek = b.map(x => Math.max(0, ((x.o - 1) * x.p - (1 - x.p)) / (x.o - 1)));
  let top = 0;
  let h = '<table><tr><th>Bahis</th><th class="n">Getiri</th><th class="n">Tek başına</th><th class="n">Önerilen</th></tr>' + b.map((x, i) => {
    const t = f[i] * kesir * kasa; top += t;
    return `<tr><td>${esc(x.ad || (i + 1) + '. bahis')}</td><td class="n ${x.p * x.o > 1 ? 'pos' : 'neg'}">${isaretli((x.p * x.o - 1) * 100, v => sayi(v, 1))}%</td><td class="n">${tl(tek[i] * kesir * kasa)}</td><td class="n"><b>${tl(t)}</b></td></tr>`;
  }).join('') + `<tr><td><b>Toplam</b></td><td></td><td class="n">${tl(tek.reduce((a, x) => a + x, 0) * kesir * kasa)}</td><td class="n"><b>${tl(top)}</b></td></tr></table>`;
  h += `<p class="hint" style="margin-top:8px">Kasa ${tl(kasa)}, ${sayi(kesir, 2)} Kelly. Aynı anda oynanan bahisler birlikte kaybedilebileceği için, her birini ayrı hesaplamak ("tek başına") toplamda fazla risk aldırır. "Önerilen" sütunu bunu düzeltir. Getirisi negatif bahislere <b>0 TL</b> önerilir.</p>`;
  $('cSonuc').innerHTML = h; $('cSonuc').classList.remove('hide');
}
