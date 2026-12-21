// ===== Hızlı maç simülasyonu, oran araçları, kupon, uzun vade =====
let sonMac = null;
function macSim() {
  const evAt = num('evAt'), evYe = num('evYe'), depAt = num('depAt'), depYe = num('depYe');
  if ([evAt, evYe, depAt, depYe].some(v => v === null || v < 0)) { toast('Gol ortalamalarını doldur'); return; }
  const lEv = Math.max(0.05, (evAt + depYe) / 2), lDep = Math.max(0.05, (depAt + evYe) / 2);
  const M = 10; let p1 = 0, pX = 0, p2 = 0, pU = 0, pKG = 0, p15 = 0, p35 = 0; const skor = [];
  for (let i = 0; i <= M; i++) for (let j = 0; j <= M; j++) {
    const q = poisson(lEv, i) * poisson(lDep, j); skor.push({ i, j, q });
    if (i > j) p1 += q; else if (i === j) pX += q; else p2 += q;
    if (i + j >= 2) p15 += q; if (i + j >= 3) pU += q; if (i + j >= 4) p35 += q;
    if (i > 0 && j > 0) pKG += q;
  }
  const top = p1 + pX + p2; [p1, pX, p2, pU, pKG, p15, p35] = [p1, pX, p2, pU, pKG, p15, p35].map(x => x / top);
  const N = 10000; let s1 = 0, sX = 0, s2 = 0, sGol = 0, maxFark = 0, maxSkor = '';
  for (let n = 0; n < N; n++) {
    const a = poissonOrnek(lEv), b = poissonOrnek(lDep);
    if (a > b) s1++; else if (a === b) sX++; else s2++;
    sGol += a + b; if (Math.abs(a - b) > maxFark) { maxFark = Math.abs(a - b); maxSkor = a + '-' + b; }
  }
  const evAd = $('evAd').value || 'Ev Sahibi', depAd = $('depAd').value || 'Deplasman';
  const pazarlar = [
    { ad: '1 (' + evAd + ')', p: p1, o: num('o1') }, { ad: 'X (Beraberlik)', p: pX, o: num('oX') }, { ad: '2 (' + depAd + ')', p: p2, o: num('o2') },
    { ad: '1.5 Üst', p: p15 }, { ad: '2.5 Üst', p: pU, o: num('oU') }, { ad: '2.5 Alt', p: 1 - pU, o: num('oA') },
    { ad: '3.5 Üst', p: p35 }, { ad: 'KG Var', p: pKG, o: num('oKG') }, { ad: 'KG Yok', p: 1 - pKG },
  ];
  sonMac = { ad: evAd + ' - ' + depAd, pazarlar };
  $('macBaslik').textContent = evAd + ' - ' + depAd;
  $('macBeklenen').innerHTML = `Beklenen gol: <b>${esc(evAd)} ${sayi(lEv)}</b> · <b>${esc(depAd)} ${sayi(lDep)}</b>`;
  let h = '<tr><th>Bahis</th><th class="n">İhtimal</th><th class="n">Adil oran</th><th class="n">Durum</th></tr>';
  pazarlar.forEach((m, k) => {
    h += `<tr><td>${esc(m.ad)}<div class="bar"><i style="width:${(m.p * 100).toFixed(1)}%"></i></div></td><td class="n">${yuzde(m.p)}</td><td class="n">${sayi(1 / m.p)}</td>
      <td class="n">${m.o ? degerEtiketi(m.p, m.o) + '<br>' : ''}<button class="sm mini" onclick="macKupona(${k})">+Kupon</button> <button class="sm mini" onclick="macDeftere(${k})">+Defter</button></td></tr>`;
  });
  $('macTablo').innerHTML = h;
  skor.sort((a, b) => b.q - a.q);
  $('skorlar').innerHTML = skor.slice(0, 6).map(s => `<div><b>${s.i} - ${s.j}</b><small>${yuzde(s.q / top)}</small></div>`).join('');
  $('simOzet').innerHTML = `10.000 maçın <b>${s1.toLocaleString('tr-TR')}</b> tanesini ${esc(evAd)}, <b>${s2.toLocaleString('tr-TR')}</b> tanesini ${esc(depAd)} kazandı, <b>${sX.toLocaleString('tr-TR')}</b> tanesi berabere bitti. Maç başına ortalama <b>${sayi(sGol / N)}</b> gol atıldı. En sıra dışı sonuç: <b>${maxSkor}</b>.<br><br>Yani en olası sonuç bile her zaman gelmez. %${Math.round(p1 * 100)} ihtimal, 10 maçın yaklaşık ${10 - Math.round(p1 * 10)} tanesinde tutmayacağı anlamına gelir.`;
  $('macSonuc').classList.remove('hide'); alanKaydet();
  setTimeout(() => $('macSonuc').scrollIntoView({ behavior: 'smooth' }), 50);
}
function macKupona(k) {
  const m = sonMac.pazarlar[k];
  kupon.push({ ad: sonMac.ad + ' · ' + m.ad, oran: m.o || +(1 / m.p).toFixed(2), tahmin: +(m.p * 100).toFixed(1) });
  bacakCiz(); kuponKaydet(); toast('Kupona eklendi (' + kupon.length + ' maç)');
}
function macDeftere(k) {
  const m = sonMac.pazarlar[k];
  defterFormDoldur({ mac: sonMac.ad, secim: m.ad.replace(/ \(.*\)$/, ''), oran: m.o || '', ihtimal: +(m.p * 100).toFixed(1) });
}
function toplamdan(p) {
  const mac = num(p + 'Mac'), at = num(p + 'AtT'), ye = num(p + 'YeT'), out = $(p + 'Sonuc');
  if (mac === null || at === null || ye === null) { out.className = 'tsonuc'; out.textContent = 'Üç kutuyu doldurunca ortalamalar yukarıya otomatik yazılır.'; return; }
  if (mac <= 0 || at < 0 || ye < 0) { out.className = 'tsonuc bad'; out.textContent = 'Maç sayısı 0\'dan büyük, goller 0 veya daha fazla olmalı.'; return; }
  const oAt = at / mac, oYe = ye / mac;
  $(p + 'At').value = oAt.toFixed(2); $(p + 'Ye').value = oYe.toFixed(2);
  [p + 'At', p + 'Ye'].forEach(id => { $(id).classList.add('flash'); setTimeout(() => $(id).classList.remove('flash'), 700); });
  out.className = 'tsonuc ok';
  out.innerHTML = `✓ Attığı: ${at} ÷ ${mac} = <b>${sayi(oAt)}</b> · Yediği: ${ye} ÷ ${mac} = <b>${sayi(oYe)}</b>` + (mac < 5 ? '<br><span style="color:var(--mid)">⚠ 5 maçtan az veri, sonuç yanıltıcı olabilir.</span>' : '');
  alanKaydet();
}

// ---------- Oran araçları ----------
function oranHesap() {
  const o = [num('r1'), num('rX'), num('r2')];
  if (o.some(v => !v || v <= 1)) { toast('Üç oranı da 1\'den büyük gir'); return; }
  const im = o.map(x => 1 / x), top = im.reduce((a, b) => a + b, 0), marj = top - 1;
  let h = `<div class="big">
    <div class="stat"><b class="${marj > 0.08 ? 'neg' : ''}">${yuzde(marj)}</b><small>Sitenin payı (marj)</small></div>
    <div class="stat"><b>${tl(100 / top)}</b><small>100 TL'nin uzun vadede ortalama geri dönüşü</small></div></div>
    <table><tr><th>Sonuç</th><th class="n">Oran</th><th class="n">Görünen</th><th class="n">Gerçek</th><th class="n">Adil oran</th></tr>`;
  o.forEach((x, i) => { const g = im[i] / top; h += `<tr><td><b>${['1', 'X', '2'][i]}</b></td><td class="n">${sayi(x)}</td><td class="n">${yuzde(im[i])}</td><td class="n">${yuzde(g)}</td><td class="n">${sayi(1 / g)}</td></tr>`; });
  h += `</table><p class="hint" style="margin-top:10px">Üç ihtimalin toplamı %100 olmalıydı ama oranlardan <b>${yuzde(top)}</b> çıkıyor. Aradaki ${yuzde(marj)} sitenin kazancı.</p>`;
  $('oranSonuc').innerHTML = h; $('oranSonuc').classList.remove('hide'); alanKaydet();
}
function tekCevir() {
  const o = num('tekOran'), m = (num('tekMarj') || 0) / 100;
  if (!o || o <= 1) { $('tekSonuc').textContent = 'Oran 1\'den büyük olmalı.'; return; }
  const g = 1 / o, gercek = g / (1 + m);
  $('tekSonuc').innerHTML = `<b>${sayi(o)}</b> oranı, görünürde <b>${yuzde(g)}</b> ihtimal demek. Site payı çıkınca gerçek ihtimal yaklaşık <b>${yuzde(gercek)}</b>. Yani bu bahis 10 denemede yaklaşık <b>${sayi(gercek * 10, 1)}</b> kez tutar.`;
}

// ---------- Kupon ----------
let kupon = [];
const kuponKaydet = () => depo.koy('kupon', kupon);
function bacakCiz() {
  $('bacaklar').innerHTML = kupon.map((b, i) => `<div class="leg">
    <div><label>${i + 1}. maç</label><input value="${esc(b.ad)}" placeholder="Maç / bahis" oninput="kupon[${i}].ad=this.value;kuponKaydet()"></div>
    <div><label>Oran</label><input type="number" step="0.01" inputmode="decimal" value="${b.oran ?? ''}" oninput="kupon[${i}].oran=parseFloat(this.value.replace(',','.'));kuponKaydet()"></div>
    <div><label>Tahminin %</label><input type="number" step="0.1" inputmode="decimal" value="${b.tahmin ?? ''}" placeholder="otomatik" oninput="kupon[${i}].tahmin=this.value===''?null:parseFloat(this.value.replace(',','.'));kuponKaydet()"></div>
    <button class="x" onclick="kupon.splice(${i},1);bacakCiz();kuponKaydet()">×</button></div>`).join('')
    || '<p class="hint">Kupon boş. "+ Maç ekle" ile başla.</p>';
}
function bacakEkle() { kupon.push({ ad: '', oran: 1.80, tahmin: null }); bacakCiz(); kuponKaydet(); }
function kuponTemizle() { kupon = []; bacakCiz(); $('kuponSonuc').classList.add('hide'); kuponKaydet(); }
let sonKupon = null;
function kuponHesap() {
  const gecerli = kupon.filter(b => b.oran > 1);
  if (!gecerli.length) { toast('En az bir maç ve oran gir'); return; }
  const m = (num('kMarj') || 0) / 100, tutar = num('kTutar') || 0;
  let oran = 1, p = 1, satir = '';
  gecerli.forEach((b, i) => {
    const pi = (b.tahmin != null && !isNaN(b.tahmin)) ? b.tahmin / 100 : (1 / b.oran) / (1 + m);
    oran *= b.oran; p *= pi;
    satir += `<tr><td>${esc(b.ad || (i + 1) + '. maç')}</td><td class="n">${sayi(b.oran)}</td><td class="n">${yuzde(pi)}</td><td class="n">${degerEtiketi(pi, b.oran)}</td></tr>`;
  });
  const ev = p * oran - 1, birIn = Math.round(1 / p);
  sonKupon = { oran, p, ad: gecerli.length + "'li kupon" };
  const sinif = ev > 0.03 ? 'ok' : (ev > -0.03 ? 'mid' : 'bad');
  const yorum = ev > 0.03 ? 'Tahminlerin doğruysa bu kupon uzun vadede kâr ettirir. Ama tahmin ihtimallerini kendin girdiysen, onların gerçekçi olduğundan emin ol.'
    : ev > -0.03 ? 'Bu kupon uzun vadede aşağı yukarı başa baş.'
    : `Bu kupon uzun vadede <b>kaybettirir</b>. Her ${tl(100)} için ortalama ${tl(-ev * 100)} kaybedersin.`;
  $('kuponSonuc').innerHTML = `<h2>Kupon sonucu</h2><div class="big">
    <div class="stat"><b>${sayi(oran)}</b><small>Toplam oran</small></div>
    <div class="stat"><b>${yuzde(p, p < 0.01 ? 2 : 1)}</b><small>Tutma ihtimali</small></div>
    <div class="stat"><b>${tl(tutar * oran)}</b><small>Tutarsa alacağın</small></div>
    <div class="stat"><b class="${ev >= 0 ? 'pos' : 'neg'}">${ev >= 0 ? '+' : ''}${tl(tutar * ev)}</b><small>Ortalama sonuç (bahis başına)</small></div></div>
    <div class="msg ${sinif}">Bu kupon yaklaşık <b>${birIn.toLocaleString('tr-TR')} kuponda bir</b> tutar. ${yorum}</div>
    <h3>Maç maç</h3><table><tr><th>Maç</th><th class="n">Oran</th><th class="n">İhtimal</th><th class="n">Durum</th></tr>${satir}</table>
    <p class="hint" style="margin-top:10px">Kupona eklediğin her maç tutma ihtimalini düşürür ve sitenin payını katlar.</p>
    <div style="display:flex;gap:8px"><button class="go" onclick="kupondanAl();sekme('s-kasa')">Uzun vadede simüle et</button>
    <button class="go ikinci" onclick="defterFormDoldur({mac:sonKupon.ad,secim:'Kombine',oran:+sonKupon.oran.toFixed(2),ihtimal:+(sonKupon.p*100).toFixed(2),tutar:num('kTutar')})">Deftere yaz</button></div>`;
  $('kuponSonuc').classList.remove('hide'); alanKaydet();
  setTimeout(() => $('kuponSonuc').scrollIntoView({ behavior: 'smooth' }), 50);
}
function kupondanAl() {
  if (!sonKupon) { toast('Önce Kupon bölümünde analiz yap'); return; }
  $('vOran').value = sonKupon.oran.toFixed(2); $('vIht').value = (sonKupon.p * 100).toFixed(2);
  if (num('kTutar')) $('vTutar').value = num('kTutar');
  toast('Kupon bilgileri alındı');
}

// ---------- Uzun vade ----------
function vadeSim() {
  const kasa = num('vKasa'), tutar = num('vTutar'), oran = num('vOran'), p = (num('vIht') || 0) / 100, n = Math.min(2000, Math.round(num('vSayi') || 0));
  if (!kasa || !tutar || !oran || oran <= 1 || p <= 0 || p >= 1 || n < 1) { toast('Tüm alanları doğru doldur'); return; }
  const S = 1000, sonlar = [], yollar = [], ornek = 40, adim = Math.max(1, Math.ceil(n / 150));
  const anlik = Array.from({ length: Math.floor(n / adim) + 1 }, () => []);
  let batan = 0, karda = 0, topYatir = 0;
  for (let s = 0; s < S; s++) {
    let k = kasa, yatir = 0; const yol = [k]; anlik[0].push(k);
    for (let i = 1; i <= n; i++) {
      if (k >= tutar) { k -= tutar; yatir += tutar; if (Math.random() < p) k += tutar * oran; }
      if (i % adim === 0) { anlik[i / adim].push(k); if (s < ornek) yol.push(k); }
    }
    if (k < tutar) batan++; if (k > kasa) karda++;
    topYatir += yatir; sonlar.push(k); if (s < ornek) yollar.push(yol);
  }
  const ortanca = anlik.map(a => { a.sort((x, y) => x - y); return a[Math.floor(a.length / 2)]; });
  sonlar.sort((a, b) => a - b);
  const ort = sonlar.reduce((a, b) => a + b, 0) / S, med = sonlar[Math.floor(S / 2)], ev = p * oran - 1;
  $('vadeStat').innerHTML = `
    <div class="stat"><b class="${karda / S >= 0.5 ? 'pos' : 'neg'}">${yuzde(karda / S, 0)}</b><small>Kârla bitirme ihtimali</small></div>
    <div class="stat"><b class="${batan / S > 0.1 ? 'neg' : ''}">${yuzde(batan / S, 0)}</b><small>Kasayı bitirme (batma) ihtimali</small></div>
    <div class="stat"><b>${tl(med)}</b><small>Tipik son kasa (ortanca)</small></div>
    <div class="stat"><b class="${ort >= kasa ? 'pos' : 'neg'}">${ort >= kasa ? '+' : ''}${tl(ort - kasa)}</b><small>Ortalama kâr / zarar</small></div>
    <div class="stat"><b>${tl(topYatir / S)}</b><small>Ortalama toplam yatırılan</small></div>
    <div class="stat"><b>${tl(sonlar[Math.floor(S * 0.95)])}</b><small>En şanslı %5'in kasası</small></div>`;
  cizgiGrafik($('grafik'), [
    ...yollar.map(y => ({ veri: y, renk: y[y.length - 1] > kasa ? 'rgba(61,220,132,.35)' : 'rgba(255,107,107,.28)', kalin: 1.5 })),
    { veri: ortanca, renk: '#F5B841', kalin: 4 }], { taban: kasa, sifirdan: true, xEtiket: 'Bahis sayısı →' });
  const b = oran - 1, f = (b * p - (1 - p)) / b;
  let kh = '<h2>Bu bahis için kasa önerisi</h2>';
  if (f <= 0) kh += `<div class="msg bad">Beklenen getiri <b>${sayi(ev * 100, 1)}%</b>. Matematiksel olarak doğru miktar <b>0 TL</b>: bu bahis uzun vadede kaybettirir.</div>`;
  else {
    const kesir = num('dKelly') || 0.25;
    kh += `<div class="msg ok">Beklenen getiri <b>+${sayi(ev * 100, 1)}%</b>. Kelly'ye göre kasanın en fazla <b>${yuzde(f)}</b> kadarı. Tahmin hatası payıyla önerilen (${sayi(kesir, 2)} Kelly): <b>${tl(kasa * f * kesir)}</b>.</div>`;
    if (tutar > kasa * f) kh += `<div class="msg bad">Şu an bahis başına ${tl(tutar)} yatırıyorsun. Bu, tam Kelly'den bile fazla ve batma riskini çok artırır.</div>`;
  }
  $('kellyKart').innerHTML = kh;
  $('vadeSonuc').classList.remove('hide'); alanKaydet();
  setTimeout(() => $('vadeSonuc').scrollIntoView({ behavior: 'smooth' }), 50);
}
