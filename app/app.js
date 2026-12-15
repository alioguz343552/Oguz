import { createBackend } from './backend.js';

const $ = (s, r = document) => r.querySelector(s);
const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const be = createBackend();
const store = be.demo ? sessionStorage : localStorage;
const app = $('#app');

const MOODS = [
  ['😊', 'Mutlu'], ['🥰', 'Seni özledim'], ['😴', 'Yorgun'], ['😔', 'Biraz hüzünlü'],
  ['💼', 'Çok yoğunum'], ['🎉', 'Heyecanlı'], ['🤒', 'Hasta'], ['🫂', 'Sarılmaya ihtiyacım var'],
];
const QUESTIONS = [
  'Bugün seni en çok ne gülümsetti?', 'Benimle ilgili en sevdiğin anı hangisi?',
  'Bir sonraki buluşmamızda ilk ne yapmak istersin?', 'Bugün beni hangi anda düşündün?',
  'Birlikte gitmek istediğin bir yer neresi?', 'Seni en iyi anladığımı hissettiğin an hangisiydi?',
  'Bu hafta sana nasıl destek olabilirim?', 'Beni ilk gördüğünde ne düşünmüştün?',
  'Birlikte izlemek istediğin bir film ya da dizi?', 'Benim hangi alışkanlığımı özlüyorsun?',
  'Beş yıl sonra bizi nerede görüyorsun?', 'Sana kendini sevilmiş hissettiren küçük şey nedir?',
  'Birlikte pişirmek istediğin bir yemek?', 'İş yerinde birlikteyken en sevdiğin anımız?',
  'Bugün seni ne yordu, ne iyi geldi?', 'Bana söylemek isteyip de söyleyemediğin bir şey var mı?',
  'Hayalindeki birlikte bir pazar günü nasıl geçer?', 'Sana en son ne zaman gurur duydum sence?',
  'Bizim şarkımız hangisi olmalı?', 'Uzaktayken bana en çok ne hissettiriyor yakın olduğumuzu?',
  'Çocukken en sevdiğin oyun neydi?', 'Bu ay birlikte başarmak istediğin bir şey?',
  'Seni en çok ne sakinleştirir?', 'Bana bir lakap taksan ne olurdu?',
  'Birlikte öğrenmek istediğin bir şey?', 'Bugün kendine iyi davrandın mı? Nasıl?',
  'En sevdiğin halimle beni nasıl tarif edersin?', 'Bir sürpriz yapsam ne olmasını isterdin?',
  'Birlikte geçirdiğimiz en komik an?', 'Yarın için seni heyecanlandıran bir şey?',
];

const S = { code: store.getItem('yd-code'), couple: null, msgs: [], answers: {}, tab: 'home', seenTouch: null, knownMsgs: null, hugOn: false };
let unsubs = [];

const dayKey = (d = new Date()) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
const dayIndex = k => Math.floor(Date.parse(k + 'T12:00:00Z') / 864e5);
const partnerId = () => (S.couple?.members || []).find(x => x !== be.uid);
const nameOf = uid => S.couple?.names?.[uid] || '';
const pres = uid => S.couple?.presence?.[uid] || {};
const initial = n => esc((n || '?').trim().charAt(0).toLocaleUpperCase('tr'));
const P = (k) => `presence.${be.uid}.${k}`;
const setMine = obj => be.updateCouple(S.code, Object.fromEntries(Object.entries(obj).map(([k, v]) => [P(k), v]))).catch(console.error);

function ago(ts) {
  if (!ts) return 'henüz görülmedi';
  const s = (Date.now() - ts) / 1000;
  if (s < 70) return 'şu an burada';
  if (s < 3600) return `${Math.floor(s / 60)} dk önce buradaydı`;
  if (s < 86400) return `${Math.floor(s / 3600)} sa önce buradaydı`;
  return `${Math.floor(s / 86400)} gün önce buradaydı`;
}
const timeStr = ts => new Date(ts).toLocaleTimeString('tr-TR', { hour: '2-digit', minute: '2-digit' });

function toast(msg) {
  const t = $('#toast');
  t.textContent = msg; t.classList.add('show');
  clearTimeout(toast.t); toast.t = setTimeout(() => t.classList.remove('show'), 3200);
}
function burst(n = 14, big = true) {
  for (let i = 0; i < n; i++) {
    const h = document.createElement('span');
    h.className = 'float-heart';
    h.textContent = ['💗', '💖', '❤️', '💕'][i % 4];
    h.style.left = (10 + Math.random() * 80) + 'vw';
    h.style.fontSize = (big ? 22 + Math.random() * 26 : 16 + Math.random() * 10) + 'px';
    h.style.animationDelay = (Math.random() * 0.5) + 's';
    document.body.appendChild(h);
    setTimeout(() => h.remove(), 3000);
  }
}
const vibrate = p => { try { navigator.vibrate?.(p); } catch {} };
async function notify(title, body) {
  if (!document.hidden || !('Notification' in window) || Notification.permission !== 'granted') return;
  const r = await navigator.serviceWorker?.getRegistration();
  r?.showNotification(title, { body, icon: 'icons/icon-192.png', tag: 'yanimda-' + Date.now() });
}

/* ---------------- Açılış ---------------- */
async function boot() {
  app.innerHTML = '<div class="center"><div class="logo beat">♥</div></div>';
  try { await be.init(); }
  catch (e) {
    console.error(e);
    app.innerHTML = `<div class="center"><p class="err">Bağlantı kurulamadı. Firebase ayarlarını ve "Anonim giriş"in açık olduğunu kontrol edin.<br><small>${esc(e.message)}</small></p></div>`;
    return;
  }
  if (S.code) startMain(); else renderOnboard();
}

function renderOnboard() {
  app.innerHTML = `
  <div class="onboard">
    <div class="logo beat">♥</div>
    <h1>Yanımda</h1>
    <p class="lead">Uzakta olsanız da, her an birlikte.</p>
    <label class="field"><span>Adın</span><input id="ob-name" maxlength="24" placeholder="Adını yaz" autocomplete="given-name"></label>
    <button id="ob-create" class="btn primary">Yeni bağ oluştur</button>
    <div class="or"><span>ya da sevgilinin kodu ile</span></div>
    <div class="row"><input id="ob-code" placeholder="KOD" maxlength="8" autocapitalize="characters" autocomplete="off"><button id="ob-join" class="btn">Katıl</button></div>
    <p class="err" id="ob-err"></p>
    ${be.demo ? '<p class="demo-note">Demo modu: Firebase ayarlanmadı. Denemek için bu sayfayı ikinci bir sekmede açın.</p>' : ''}
  </div>`;
  const nm = $('#ob-name'), err = $('#ob-err');
  nm.value = store.getItem('yd-name') || '';
  const getName = () => { const v = nm.value.trim(); if (!v) { err.textContent = 'Önce adını yaz 🙂'; nm.focus(); } return v; };
  $('#ob-create').onclick = async () => {
    const n = getName(); if (!n) return;
    try { S.code = await be.createCouple(n); store.setItem('yd-code', S.code); store.setItem('yd-name', n); startMain(); }
    catch (e) { err.textContent = e.message; }
  };
  $('#ob-join').onclick = async () => {
    const n = getName(); if (!n) return;
    const c = $('#ob-code').value.trim().toUpperCase();
    if (c.length < 6) { err.textContent = 'Kodu tam yaz.'; return; }
    try { await be.joinCouple(c, n); S.code = c; store.setItem('yd-code', c); store.setItem('yd-name', n); startMain(); }
    catch (e) { err.textContent = e.message; }
  };
}

/* ---------------- Ana ekran ---------------- */
function startMain() {
  app.innerHTML = `
  <header class="top">
    <div class="pair"><span class="av" id="av-me"></span><span class="link" id="link">♥</span><span class="av them" id="av-them"></span></div>
    <div class="names" id="names"></div>
  </header>
  <main>
    <section class="tab" data-tab="home">
      <div id="wait"></div>
      <div class="card partner" id="partner-card"></div>
      <div class="heart-wrap">
        <button id="heart" class="heart" aria-label="Dokun">♥</button>
        <p class="hint">Dokun: seni düşündüğünü hissetsin<br>Basılı tut: uzaktan sarıl</p>
        <p class="stats" id="touch-stats"></p>
      </div>
      <div class="card">
        <h3>Şu an nasılsın?</h3>
        <div class="moods" id="moods">${MOODS.map(([e, l]) => `<button data-mood="${e} ${l}" title="${l}">${e}</button>`).join('')}</div>
        <form class="row" id="status-form"><input id="status-in" maxlength="60" placeholder="Ne yapıyorsun? (örn. kahve molası ☕)"><button class="btn small">Paylaş</button></form>
      </div>
      <div class="grid2" id="counters"></div>
    </section>

    <section class="tab notes" data-tab="notes">
      <div class="msgs" id="msgs"></div>
      <div class="typing" id="typing"></div>
      <form class="composer" id="note-form">
        <label class="icon-btn" title="Fotoğraf gönder">📷<input type="file" accept="image/*" id="photo-in" hidden></label>
        <input id="note-in" placeholder="Bir not bırak…" maxlength="1000" autocomplete="off">
        <button class="btn primary small">Gönder</button>
      </form>
    </section>

    <section class="tab" data-tab="q">
      <div class="card q">
        <div class="eyebrow">Günün sorusu</div>
        <h2 id="q-text"></h2>
        <div id="q-mine"></div>
        <div id="q-partner"></div>
      </div>
      <h3 class="sec">Önceki günler</h3>
      <div id="q-hist"></div>
    </section>

    <section class="tab" data-tab="set">
      <div class="card form">
        <label class="field"><span>Adın</span><input id="set-name" maxlength="24"></label>
        <label class="field"><span>Birlikteliğimizin başladığı gün</span><input type="date" id="set-start"></label>
        <label class="field"><span>Bir sonraki buluşmamız</span><input type="datetime-local" id="set-meet"></label>
        <button class="btn primary" id="set-save">Kaydet</button>
      </div>
      <div class="card">
        <h3>Bağ kodunuz</h3>
        <div class="code" id="set-code"></div>
        <button class="btn" id="set-share">Kodu paylaş</button>
      </div>
      <div class="card">
        <h3>Bildirimler</h3>
        <p class="muted">Uygulama arka plandayken dokunuşlar ve notlar için bildirim izni ver.</p>
        <button class="btn" id="set-notif">Bildirimlere izin ver</button>
      </div>
      <div class="card">
        <h3>Ana ekrana ekle</h3>
        <p class="muted"><b>iPhone:</b> Safari'de Paylaş ⬆️ → "Ana Ekrana Ekle".<br><b>Android:</b> Chrome menüsü ⋮ → "Uygulamayı yükle".</p>
      </div>
      <button class="btn ghost" id="set-leave">Bu cihazda oturumu kapat</button>
      ${be.demo ? '<p class="demo-note">Demo modu aktif — veriler sadece bu tarayıcıda.</p>' : ''}
    </section>
  </main>
  <nav class="tabs">
    <button data-go="home"><b>♥</b><span>Biz</span></button>
    <button data-go="notes"><b>✉</b><span>Notlar</span><i id="badge"></i></button>
    <button data-go="q"><b>?</b><span>Soru</span></button>
    <button data-go="set"><b>⚙</b><span>Ayarlar</span></button>
  </nav>
  <div class="hug-overlay" id="hug"><div><div class="hug-emoji">🫂</div><p id="hug-text"></p></div></div>`;

  document.querySelectorAll('[data-go]').forEach(b => b.onclick = () => go(b.dataset.go));
  go(S.tab);
  bindHome(); bindNotes(); bindSettings();

  unsubs.forEach(u => u()); unsubs = [
    be.subscribeCouple(S.code, onCouple),
    be.subscribeMessages(S.code, onMsgs),
    be.subscribeAnswers(S.code, a => { S.answers = a || {}; renderQ(); }),
  ];
  heartbeat();
  setInterval(heartbeat, 45000);
  setInterval(tick, 1000);
  document.addEventListener('visibilitychange', () => { if (!document.hidden) heartbeat(); else setMine({ lastSeen: Date.now(), holding: false }); });
}

function go(tab) {
  S.tab = tab;
  document.querySelectorAll('.tab').forEach(t => t.classList.toggle('active', t.dataset.tab === tab));
  document.querySelectorAll('[data-go]').forEach(b => b.classList.toggle('active', b.dataset.go === tab));
  if (tab === 'notes') { markRead(); requestAnimationFrame(() => { const m = $('#msgs'); m.scrollTop = m.scrollHeight; }); }
}

function heartbeat() { if (S.couple && !document.hidden) setMine({ lastSeen: Date.now() }); }

function onCouple(c) {
  if (!c) { toast('Bağ bulunamadı.'); return; }
  const first = !S.couple;
  S.couple = c;
  const pid = partnerId();
  if (first) { heartbeat(); fillSettings(); }
  // Partner dokunuşu
  const pt = pres(pid).touchAt || 0;
  if (S.seenTouch === null) S.seenTouch = pt;
  else if (pt > S.seenTouch) {
    S.seenTouch = pt;
    burst(16); vibrate([80, 60, 80]);
    $('#link')?.classList.add('pop'); setTimeout(() => $('#link')?.classList.remove('pop'), 900);
    toast(`💗 ${nameOf(pid)} seni düşünüyor`);
    notify('💗 Seni düşünüyor', `${nameOf(pid)} sana dokundu`);
  }
  renderHome();
}

/* ---------------- Biz ---------------- */
function holdingActive(uid) { const p = pres(uid); return p.holding && Date.now() - (p.holdingAt || 0) < 8000; }

function renderHome() {
  const c = S.couple; if (!c) return;
  const pid = partnerId(), me = nameOf(be.uid), them = nameOf(pid);
  $('#av-me').innerHTML = initial(me);
  $('#av-them').innerHTML = pid ? initial(them) : '?';
  $('#names').textContent = pid ? `${me} & ${them}` : me;
  $('#wait').innerHTML = pid ? '' : `
    <div class="card invite">
      <h3>Sevgilini davet et 💌</h3>
      <p class="muted">Bu kodu ona gönder. Uygulamayı açıp "Katıl" desin.</p>
      <div class="code">${esc(S.code)}</div>
      <button class="btn primary" id="inv-share">Kodu gönder</button>
    </div>`;
  if (!pid) $('#inv-share').onclick = shareCode;
  renderLive();
}

function renderLive() {
  const c = S.couple; if (!c) return;
  const pid = partnerId(), them = nameOf(pid), p = pres(pid), mine = pres(be.uid);
  const online = p.lastSeen && Date.now() - p.lastSeen < 70000;
  $('#av-them').classList.toggle('online', !!online);
  $('#partner-card').style.display = pid ? '' : 'none';
  if (pid) $('#partner-card').innerHTML = `
    <div class="p-head"><span class="dot ${online ? 'on' : ''}"></span><b>${esc(them)}</b><span class="muted">${ago(p.lastSeen)}</span></div>
    <div class="p-mood">${p.mood ? esc(p.mood) : '<span class="muted">Henüz bir ruh hali paylaşmadı</span>'}</div>
    ${p.status ? `<div class="p-status">“${esc(p.status)}”<small> · ${timeStr(p.statusAt)}</small></div>` : ''}`;
  const t = dayKey();
  const myT = mine.touchDay === t ? mine.touchToday || 0 : 0, thT = p.touchDay === t ? p.touchToday || 0 : 0;
  $('#touch-stats').textContent = pid ? `Bugün sen ${myT} kez, ${them} ${thT} kez dokundu` : '';
  document.querySelectorAll('#moods button').forEach(b => b.classList.toggle('sel', b.dataset.mood === mine.mood));

  // Sayaçlar
  let html = '';
  if (c.startDate) {
    const d = Math.floor((Date.now() - new Date(c.startDate + 'T00:00:00')) / 864e5);
    html += `<div class="card stat"><div class="big">${Math.max(0, d)}</div><div class="muted">gündür birlikte</div></div>`;
  } else html += `<div class="card stat empty" data-go2="set"><div class="big">＋</div><div class="muted">Başlangıç gününüzü ekleyin</div></div>`;
  if (c.meetAt && c.meetAt > Date.now()) {
    const s = Math.floor((c.meetAt - Date.now()) / 1000);
    const dd = Math.floor(s / 86400), hh = Math.floor(s % 86400 / 3600), mm = Math.floor(s % 3600 / 60), ss = s % 60;
    html += `<div class="card stat"><div class="big cd">${dd ? dd + '<small>g</small> ' : ''}${hh}<small>s</small> ${mm}<small>dk</small>${dd ? '' : ' ' + ss + '<small>sn</small>'}</div><div class="muted">buluşmamıza kaldı</div></div>`;
  } else if (c.meetAt && Date.now() - c.meetAt < 864e5) {
    html += `<div class="card stat"><div class="big">🥳</div><div class="muted">Bugün buluşma günü!</div></div>`;
  } else html += `<div class="card stat empty" data-go2="set"><div class="big">📅</div><div class="muted">Bir sonraki buluşmayı planlayın</div></div>`;
  const cnt = $('#counters');
  if (cnt.innerHTML !== html) { cnt.innerHTML = html; cnt.querySelectorAll('[data-go2]').forEach(e => e.onclick = () => go('set')); }

  // Uzaktan sarılma
  const both = pid && holdingActive(be.uid) && holdingActive(pid);
  const hug = $('#hug');
  if (both && !S.hugOn) { S.hugOn = true; vibrate([60, 100, 60]); }
  if (!both) S.hugOn = false;
  hug.classList.toggle('on', !!both);
  $('#hug-text').textContent = both ? `${them} ile şu an sarılıyorsunuz` : '';
  $('#heart').classList.toggle('waiting', !!(holdingActive(be.uid) && !both));
  $('#heart').classList.toggle('partner-holding', !!(pid && holdingActive(pid) && !holdingActive(be.uid)));
}

function tick() {
  renderLive();
  if (S.hugOn && Date.now() % 2000 < 1000) vibrate([50, 120, 50]);
  const p = pres(partnerId());
  $('#typing').textContent = p.typingAt && Date.now() - p.typingAt < 5000 ? `${nameOf(partnerId())} yazıyor…` : '';
}

function bindHome() {
  const heart = $('#heart');
  let down = false, timer = null, holding = false, iv = null;
  const stopHold = () => { if (holding) { holding = false; clearInterval(iv); setMine({ holding: false }); } };
  heart.addEventListener('contextmenu', e => e.preventDefault());
  heart.addEventListener('pointerdown', e => {
    e.preventDefault(); down = true; heart.classList.add('pressed');
    timer = setTimeout(() => {
      timer = null; holding = true; vibrate(20);
      const push = () => setMine({ holding: true, holdingAt: Date.now() });
      push(); iv = setInterval(push, 2500);
      if (!holdingActive(partnerId())) toast('Sarılmak için o da kalbe basılı tutmalı 🫂');
    }, 450);
  });
  const end = tap => {
    if (!down) return; down = false; heart.classList.remove('pressed');
    if (timer) { clearTimeout(timer); timer = null; if (tap) sendTouch(); }
    stopHold();
  };
  heart.addEventListener('pointerup', () => end(true));
  heart.addEventListener('pointercancel', () => end(false));
  heart.addEventListener('pointerleave', () => end(false));

  $('#moods').onclick = e => {
    const b = e.target.closest('[data-mood]'); if (!b) return;
    setMine({ mood: b.dataset.mood, moodAt: Date.now() }); toast('Ruh halin paylaşıldı');
  };
  $('#status-form').onsubmit = e => {
    e.preventDefault(); const v = $('#status-in').value.trim(); if (!v) return;
    setMine({ status: v, statusAt: Date.now() }); $('#status-in').value = ''; toast('Paylaşıldı ✨');
  };
}

function sendTouch() {
  if (!partnerId()) { toast('Önce sevgilin katılmalı 💌'); return; }
  const m = pres(be.uid), t = dayKey();
  const n = m.touchDay === t ? (m.touchToday || 0) + 1 : 1;
  setMine({ touchAt: Date.now(), touchDay: t, touchToday: n });
  burst(6, false); vibrate(25);
}

/* ---------------- Notlar ---------------- */
function onMsgs(list) {
  S.msgs = list || [];
  const pid = partnerId();
  if (S.knownMsgs === null) S.knownMsgs = new Set(S.msgs.map(m => m.id));
  else for (const m of S.msgs) {
    if (S.knownMsgs.has(m.id)) continue;
    S.knownMsgs.add(m.id);
    if (m.from !== be.uid) {
      const body = m.img ? '📷 Fotoğraf' : m.text;
      if (S.tab !== 'notes') toast(`✉ ${nameOf(m.from) || nameOf(pid)}: ${body}`.slice(0, 90));
      vibrate(40); notify(`✉ ${nameOf(m.from)}`, body);
    }
  }
  renderMsgs();
  if (S.tab === 'notes' && !document.hidden) markRead();
  updateBadge();
}

function renderMsgs() {
  const box = $('#msgs'); if (!box) return;
  const atBottom = box.scrollHeight - box.scrollTop - box.clientHeight < 80;
  let lastDay = '';
  box.innerHTML = S.msgs.length ? S.msgs.map(m => {
    const d = new Date(m.createdAt).toLocaleDateString('tr-TR', { day: 'numeric', month: 'long', weekday: 'long' });
    const sep = d !== lastDay ? `<div class="day">${d}</div>` : ''; lastDay = d;
    return `${sep}<div class="msg ${m.from === be.uid ? 'me' : 'them'}">${m.img ? `<img src="${esc(m.img)}" alt="fotoğraf" loading="lazy">` : ''}${m.text ? `<p>${esc(m.text)}</p>` : ''}<time>${timeStr(m.createdAt)}</time></div>`;
  }).join('') : '<div class="empty-msgs">Henüz not yok.<br>Ona güzel bir şey yaz 💌</div>';
  if (atBottom || S.tab === 'notes') box.scrollTop = box.scrollHeight;
}

function markRead() { store.setItem('yd-read', String(Date.now())); updateBadge(); }
function updateBadge() {
  const r = +store.getItem('yd-read') || 0;
  const n = S.msgs.filter(m => m.from !== be.uid && m.createdAt > r).length;
  const b = $('#badge'); if (b) { b.textContent = n || ''; b.style.display = n ? '' : 'none'; }
}

function compress(file, max = 900, q = 0.72) {
  return new Promise((res, rej) => {
    const url = URL.createObjectURL(file), im = new Image();
    im.onload = () => {
      const s = Math.min(1, max / Math.max(im.width, im.height)), c = document.createElement('canvas');
      c.width = Math.round(im.width * s); c.height = Math.round(im.height * s);
      c.getContext('2d').drawImage(im, 0, 0, c.width, c.height);
      URL.revokeObjectURL(url); res(c.toDataURL('image/jpeg', q));
    };
    im.onerror = rej; im.src = url;
  });
}

function bindNotes() {
  const inp = $('#note-in');
  let lastTyping = 0;
  inp.addEventListener('input', () => { if (Date.now() - lastTyping > 3000) { lastTyping = Date.now(); setMine({ typingAt: lastTyping }); } });
  $('#note-form').onsubmit = async e => {
    e.preventDefault(); const t = inp.value.trim(); if (!t) return;
    inp.value = ''; setMine({ typingAt: 0 });
    await be.addMessage(S.code, { from: be.uid, text: t, createdAt: Date.now() }).catch(err => toast('Gönderilemedi: ' + err.message));
  };
  $('#photo-in').onchange = async e => {
    const f = e.target.files[0]; e.target.value = ''; if (!f) return;
    try { const img = await compress(f); await be.addMessage(S.code, { from: be.uid, img, text: '', createdAt: Date.now() }); }
    catch (err) { toast('Fotoğraf gönderilemedi'); console.error(err); }
  };
}

/* ---------------- Günün sorusu ---------------- */
function renderQ() {
  if (!$('#q-text')) return;
  const k = dayKey(), q = QUESTIONS[dayIndex(k) % QUESTIONS.length];
  const a = S.answers[k] || {}, pid = partnerId(), mine = a[be.uid], theirs = pid && a[pid];
  $('#q-text').textContent = q;
  const mineBox = $('#q-mine');
  if (mine) mineBox.innerHTML = `<div class="ans me"><small>Senin cevabın</small><p>${esc(mine)}</p></div>`;
  else if (!$('#q-in')) {
    mineBox.innerHTML = `<textarea id="q-in" rows="3" maxlength="500" placeholder="Cevabın…"></textarea><button id="q-btn" class="btn primary">Cevapla</button>`;
    $('#q-btn').onclick = () => { const v = $('#q-in').value.trim(); if (v) be.setAnswer(S.code, k, v).catch(e => toast(e.message)); };
  }
  $('#q-partner').innerHTML = !pid ? '' : theirs
    ? (mine ? `<div class="ans them"><small>${esc(nameOf(pid))}'in cevabı</small><p>${esc(theirs)}</p></div>`
            : `<div class="ans them locked"><small>${esc(nameOf(pid))} cevapladı 💌</small><p>Görmek için önce sen cevapla</p></div>`)
    : `<p class="muted center-t">${esc(nameOf(pid))} henüz cevaplamadı</p>`;
  const past = Object.keys(S.answers).filter(d => d < k).sort().reverse().slice(0, 14);
  $('#q-hist').innerHTML = past.length ? past.map(d => {
    const x = S.answers[d];
    return `<div class="card hist"><div class="eyebrow">${new Date(d + 'T12:00').toLocaleDateString('tr-TR', { day: 'numeric', month: 'long' })}</div><b>${esc(QUESTIONS[dayIndex(d) % QUESTIONS.length])}</b>
      <p><span class="who">${esc(nameOf(be.uid))}:</span> ${esc(x[be.uid] || '—')}</p><p><span class="who">${esc(nameOf(pid))}:</span> ${esc((pid && x[pid]) || '—')}</p></div>`;
  }).join('') : '<p class="muted center-t">Cevaplarınız burada birikecek.</p>';
}

/* ---------------- Ayarlar ---------------- */
function fillSettings() {
  const c = S.couple;
  $('#set-name').value = nameOf(be.uid);
  $('#set-start').value = c.startDate || '';
  if (c.meetAt) { const d = new Date(c.meetAt - new Date(c.meetAt).getTimezoneOffset() * 60000); $('#set-meet').value = d.toISOString().slice(0, 16); }
  $('#set-code').textContent = S.code;
}
async function shareCode() {
  const text = `Yanımda uygulamasında bana katıl 💞 Kodumuz: ${S.code}\n${location.href.split('#')[0]}`;
  if (navigator.share) { try { await navigator.share({ text }); } catch {} }
  else { await navigator.clipboard?.writeText(text); toast('Kopyalandı'); }
}
function bindSettings() {
  $('#set-save').onclick = async () => {
    const patch = {}, n = $('#set-name').value.trim();
    if (n) { patch[`names.${be.uid}`] = n; store.setItem('yd-name', n); }
    patch.startDate = $('#set-start').value || null;
    const m = $('#set-meet').value; patch.meetAt = m ? new Date(m).getTime() : null;
    await be.updateCouple(S.code, patch).then(() => toast('Kaydedildi 💾')).catch(e => toast(e.message));
  };
  $('#set-share').onclick = shareCode;
  $('#set-notif').onclick = async () => {
    if (!('Notification' in window)) { toast('Bu cihaz bildirimi desteklemiyor. iPhone’da önce Ana Ekrana ekleyin.'); return; }
    const r = await Notification.requestPermission();
    toast(r === 'granted' ? 'Bildirimler açık 🔔' : 'İzin verilmedi');
  };
  $('#set-leave').onclick = () => {
    if (!confirm('Bu cihazda oturum kapatılsın mı? Aynı kodla bu cihazdan tekrar katılabilirsin.')) return;
    store.removeItem('yd-code'); location.reload();
  };
}

navigator.serviceWorker?.register('sw.js').catch(console.error);
boot();
