// Yan Yana — iki kişilik gerçek zamanlı yakınlık uygulaması
const $ = s => document.querySelector(s);
const LS = window.localStorage;

/* ---------------- Arka uç (Firebase veya demo) ---------------- */
async function makeBackend() {
  const cfg = window.FIREBASE_CONFIG;
  if (cfg && cfg.databaseURL) {
    const V = '10.12.2';
    const { initializeApp } = await import(`https://www.gstatic.com/firebasejs/${V}/firebase-app.js`);
    const D = await import(`https://www.gstatic.com/firebasejs/${V}/firebase-database.js`);
    const db = D.getDatabase(initializeApp(cfg));
    const r = p => D.ref(db, p);
    return {
      demo: false,
      set: (p, v) => D.set(r(p), v),
      update: (p, v) => D.update(r(p), v),
      remove: p => D.remove(r(p)),
      push: (p, v) => D.push(r(p), v),
      onValue: (p, cb) => D.onValue(r(p), s => cb(s.val())),
      onChildAdded: (p, n, cb) => D.onChildAdded(D.query(r(p), D.limitToLast(n)), s => cb(s.key, s.val())),
      onDisconnect: (p, v) => D.onDisconnect(r(p)).update(v),
      onConnected: cb => D.onValue(r('.info/connected'), s => cb(!!s.val())),
      serverTime: D.serverTimestamp(),
    };
  }
  // Demo: localStorage + BroadcastChannel (aynı tarayıcıdaki sekmeler)
  const KEY = 'yanyana-demo-db', bc = new BroadcastChannel('yanyana-demo');
  const read = () => JSON.parse(LS.getItem(KEY) || '{}');
  const parts = p => p.split('/').filter(Boolean);
  const get = (t, p) => parts(p).reduce((o, k) => (o == null ? undefined : o[k]), t);
  const write = (p, v) => {
    const t = read(), ks = parts(p); let o = t;
    ks.slice(0, -1).forEach(k => { o = o[k] = (o[k] && typeof o[k] === 'object') ? o[k] : {}; });
    if (v === null) delete o[ks.at(-1)]; else o[ks.at(-1)] = v;
    LS.setItem(KEY, JSON.stringify(t)); bc.postMessage(1); fire();
  };
  const subs = [];
  const fire = () => { const t = read(); subs.forEach(s => s(t)); };
  bc.onmessage = fire; addEventListener('storage', e => e.key === KEY && fire());
  let n = 0;
  return {
    demo: true,
    set: async (p, v) => write(p, v),
    update: async (p, v) => Object.entries(v).forEach(([k, x]) => write(p + '/' + k, x)),
    remove: async p => write(p, null),
    push: async (p, v) => write(p + '/' + Date.now().toString(36) + (n++).toString(36) + Math.random().toString(36).slice(2, 5), v),
    onValue: (p, cb) => {
      let last; const s = t => { const v = get(t, p) ?? null, j = JSON.stringify(v); if (j !== last) { last = j; cb(v); } };
      subs.push(s); s(read());
    },
    onChildAdded: (p, lim, cb) => {
      const seen = new Set(); let first = true;
      const s = t => {
        const obj = get(t, p) || {}; let ks = Object.keys(obj).sort();
        if (first) { ks = ks.slice(-lim); first = false; }
        ks.forEach(k => { if (!seen.has(k)) { seen.add(k); cb(k, obj[k]); } });
      };
      subs.push(s); s(read());
    },
    onDisconnect: (p, v) => addEventListener('pagehide', () => Object.entries(v).forEach(([k, x]) => write(p + '/' + k, x === 'TS' ? Date.now() : x))),
    onConnected: cb => cb(true),
    serverTime: 'TS',
  };
}

/* ---------------- Yardımcılar ---------------- */
const uid = LS.getItem('yy-uid') || (() => { const u = 'u' + crypto.getRandomValues(new Uint32Array(2)).join(''); LS.setItem('yy-uid', u); return u; })();
const fmtTime = (ts, opt = { hour: '2-digit', minute: '2-digit' }) => new Date(ts).toLocaleTimeString('tr-TR', opt);
const esc = s => String(s).replace(/[&<>"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));
const ago = ts => {
  if (!ts) return '';
  const m = Math.round((Date.now() - ts) / 60000);
  if (m < 1) return 'az önce'; if (m < 60) return m + ' dk önce';
  const h = Math.round(m / 60); if (h < 24) return h + ' saat önce';
  return Math.round(h / 24) + ' gün önce';
};
const todayStart = () => { const d = new Date(); d.setHours(0, 0, 0, 0); return d.getTime(); };
const buzz = p => navigator.vibrate && navigator.vibrate(p);

/* ---------------- Uygulama ---------------- */
let B, base, me = {}, partner = null, partnerId = null, settings = {}, pulsesToday = 0;
const startedAt = Date.now();

async function boot() {
  if ('serviceWorker' in navigator) navigator.serviceWorker.register('sw.js').catch(() => {});
  B = await makeBackend();
  const name = LS.getItem('yy-name'), code = LS.getItem('yy-code');
  if (!name || !code) return showSetup();
  start(name, code);
}

function showSetup() {
  $('#setup').hidden = false; $('#app').hidden = true;
  $('#demoNote').hidden = !B.demo;
  $('#inName').value = LS.getItem('yy-name') || '';
  $('#btnJoin').onclick = () => {
    const n = $('#inName').value.trim(), c = $('#inCode').value.trim().toLowerCase().replace(/[.#$\[\]\/\s]+/g, '-');
    if (!n || c.length < 4) return alert('Adını ve en az 4 karakterlik ortak kodu gir.');
    LS.setItem('yy-name', n); LS.setItem('yy-code', c); location.reload();
  };
}

function start(name, code) {
  $('#setup').hidden = true; $('#app').hidden = false;
  base = 'couples/' + code;
  $('#codeShow').textContent = code;
  const meP = `${base}/members/${uid}`;
  const tz = Intl.DateTimeFormat().resolvedOptions().timeZone;

  // Varlık (online / son görülme)
  const setOnline = on => B.update(meP, { name, tz, online: on, holding: false, lastSeen: Date.now() });
  B.onConnected(c => { if (c) { B.onDisconnect(meP, { online: false, holding: false, lastSeen: B.serverTime }); setOnline(!document.hidden); } });
  document.addEventListener('visibilitychange', () => setOnline(!document.hidden));
  addEventListener('pagehide', () => setOnline(false));

  B.onValue(`${base}/members`, ms => {
    ms = ms || {};
    me = ms[uid] || { name };
    partnerId = Object.keys(ms).filter(k => k !== uid).sort((a, b) => (ms[b].lastSeen || 0) - (ms[a].lastSeen || 0))[0] || null;
    partner = partnerId ? ms[partnerId] : null;
    renderPeople();
  });

  B.onValue(`${base}/settings`, s => { settings = s || {}; renderDates(); });
  setupHeart(meP);
  setupMoods(meP);
  setupChat(name);
  setupNotes(name);
  setupTabs();
  setInterval(() => { renderPeople(); renderDates(); }, 30000);
  $('#btnLeave').onclick = () => { if (confirm('Bu cihazdan çıkılsın mı?')) { setOnline(false); LS.removeItem('yy-code'); location.reload(); } };
}

function renderPeople() {
  const pm = $('#pMe'), py = $('#pYou');
  pm.querySelector('.initial').textContent = (me.name || '?')[0].toUpperCase();
  pm.querySelector('.pname').textContent = me.name || '';
  pm.querySelector('.pmood').textContent = me.mood || '';
  pm.classList.add('online');
  document.querySelectorAll('.mood').forEach(b => b.classList.toggle('sel', b.dataset.m === me.mood));

  const st = $('#partnerStatus');
  if (!partner) { st.textContent = 'Sevgilinin aynı kodla bağlanması bekleniyor 💌'; return; }
  py.querySelector('.initial').textContent = (partner.name || '?')[0].toUpperCase();
  py.querySelector('.pname').textContent = partner.name;
  py.querySelector('.pmood').textContent = partner.mood || '';
  py.classList.toggle('online', !!partner.online);
  $('#linkLine').classList.toggle('on', !!partner.online);
  st.textContent = partner.online ? `${partner.name} şu an burada, seninle 💞` : `${partner.name} ${ago(partner.lastSeen)} buradaydı`;
  $('#partnerTime').textContent = partner.tz ? new Date().toLocaleTimeString('tr-TR', { hour: '2-digit', minute: '2-digit', timeZone: partner.tz }) : '--:--';
  updateTogether();
}

/* ---- Kalp: dokun = düşünüyorum, basılı tut = el ele ---- */
let holding = false, holdTimer = null, longPress = false;
function setupHeart(meP) {
  const h = $('#heart');
  const down = e => {
    e.preventDefault(); h.classList.add('pressed'); longPress = false;
    holdTimer = setTimeout(() => { longPress = true; holding = true; B.update(meP, { holding: true }); buzz(20); updateTogether(); }, 350);
  };
  const up = () => {
    h.classList.remove('pressed'); clearTimeout(holdTimer);
    if (holding) { holding = false; B.update(meP, { holding: false }); updateTogether(); }
    else if (!longPress) sendPulse();
  };
  h.addEventListener('pointerdown', down);
  h.addEventListener('pointerup', up);
  h.addEventListener('pointercancel', up);
  h.addEventListener('contextmenu', e => e.preventDefault());

  B.onChildAdded(`${base}/pulses`, 50, (k, p) => {
    if (p.from !== uid && p.at >= todayStart()) { pulsesToday++; $('#pulsesIn').textContent = pulsesToday; }
    if (p.from !== uid && p.at > startedAt - 5000) showPulse(p.name);
  });
}
function sendPulse() {
  B.push(`${base}/pulses`, { from: uid, name: me.name, at: Date.now() });
  buzz(30);
  floatHearts(3);
}
function showPulse(name) {
  const o = $('#overlay');
  $('#overlayText').textContent = `${name || 'Sevgilin'} şu an seni düşünüyor`;
  o.hidden = true; void o.offsetWidth; o.hidden = false;
  buzz([60, 80, 60]);
  clearTimeout(showPulse.t); showPulse.t = setTimeout(() => (o.hidden = true), 2600);
}
function floatHearts(n) {
  const r = $('#heart').getBoundingClientRect();
  for (let i = 0; i < n; i++) {
    const s = document.createElement('div');
    s.className = 'float'; s.textContent = ['💗', '💕', '❤️', '💖'][i % 4];
    s.style.left = r.left + r.width / 2 - 14 + (Math.random() * 80 - 40) + 'px';
    s.style.top = r.top + 20 + 'px'; s.style.animationDelay = i * 0.15 + 's';
    document.body.appendChild(s); setTimeout(() => s.remove(), 2600);
  }
}
let wasTogether = false;
function updateTogether() {
  const ph = !!(partner && partner.online && partner.holding);
  const together = holding && ph;
  $('#heart').classList.toggle('together', together);
  $('#ringMine').classList.toggle('on', holding && !together);
  $('#ringPartner').classList.toggle('on', ph);
  const hint = $('#heartHint');
  if (together) hint.innerHTML = `<b>Şu an el elesiniz 🤝</b><br>${esc(partner.name)} da kalbi tutuyor`;
  else if (ph) hint.innerHTML = `<b>${esc(partner.name)} kalbi tutuyor…</b><br>Sen de basılı tut, el ele olun`;
  else if (holding) hint.innerHTML = `Tutuyorsun… ${partner ? esc(partner.name) + ' da tuttuğunda hissedeceksin' : ''}`;
  else hint.innerHTML = 'Dokun: "seni düşünüyorum" gönder<br>Basılı tut: ikiniz aynı anda tutarsanız el ele olursunuz';
  if (together && !wasTogether) { buzz([100, 50, 100]); floatHearts(6); }
  wasTogether = together;
}

/* ---- Ruh hali ---- */
function setupMoods(meP) {
  document.querySelectorAll('.mood[data-m]').forEach(b => b.onclick = () => B.update(meP, { mood: me.mood === b.dataset.m ? '' : b.dataset.m }));
  $('#moodText').onclick = () => {
    const t = prompt('Şu an ne yapıyorsun / nasılsın?', me.mood || '');
    if (t !== null) B.update(meP, { mood: t.slice(0, 60) });
  };
}

/* ---- Tarihler ---- */
function renderDates() {
  if (document.activeElement !== $('#inStart')) $('#inStart').value = settings.start || '';
  if (document.activeElement !== $('#inMeet')) $('#inMeet').value = settings.meet || '';
  if (settings.start) {
    const d = Math.floor((todayStart() - new Date(settings.start + 'T00:00').getTime()) / 864e5);
    $('#daysTogether').textContent = d >= 0 ? d + ' gün' : '–';
  } else $('#daysTogether').textContent = '–';
  if (settings.meet) {
    const ms = new Date(settings.meet).getTime() - Date.now();
    if (ms <= 0) $('#countdown').textContent = 'Bugün! 🎉';
    else {
      const d = Math.floor(ms / 864e5), h = Math.floor(ms % 864e5 / 36e5), m = Math.floor(ms % 36e5 / 6e4);
      $('#countdown').textContent = d ? `${d}g ${h}s` : `${h}s ${m}dk`;
    }
  } else $('#countdown').textContent = '–';
}
$('#inStart').onchange = e => B.update(`${base}/settings`, { start: e.target.value });
$('#inMeet').onchange = e => B.update(`${base}/settings`, { meet: e.target.value });

/* ---- Sohbet ---- */
let lastDay = '', activeTab = 'home';
function setupChat(name) {
  const box = $('#messages');
  B.onChildAdded(`${base}/messages`, 300, (k, m) => {
    const day = new Date(m.at).toLocaleDateString('tr-TR', { day: 'numeric', month: 'long', weekday: 'long' });
    if (day !== lastDay) { lastDay = day; box.insertAdjacentHTML('beforeend', `<div class="day">${day}</div>`); }
    box.insertAdjacentHTML('beforeend', `<div class="msg ${m.from === uid ? 'me' : 'you'}">${esc(m.text)}<time>${fmtTime(m.at)}</time></div>`);
    box.scrollTop = box.scrollHeight;
    if (m.from !== uid && m.at > startedAt && activeTab !== 'chat') { $('#unread').hidden = false; buzz(40); }
  });
  let typingT;
  $('#chatIn').addEventListener('input', () => {
    B.set(`${base}/typing/${uid}`, Date.now());
    clearTimeout(typingT); typingT = setTimeout(() => B.set(`${base}/typing/${uid}`, null), 3000);
  });
  B.onValue(`${base}/typing`, t => {
    const other = t && Object.entries(t).find(([k, v]) => k !== uid && Date.now() - v < 5000);
    $('#typing').hidden = !other;
    if (other && partner) $('#typing').textContent = `${partner.name} yazıyor…`;
  });
  $('#chatForm').onsubmit = e => {
    e.preventDefault();
    const t = $('#chatIn').value.trim(); if (!t) return;
    B.push(`${base}/messages`, { from: uid, name, text: t.slice(0, 2000), at: Date.now() });
    B.set(`${base}/typing/${uid}`, null);
    $('#chatIn').value = '';
  };
}

/* ---- Ortak notlar ---- */
function setupNotes(name) {
  B.onValue(`${base}/notes`, ns => {
    const ul = $('#notes'); ul.innerHTML = '';
    Object.entries(ns || {}).sort((a, b) => a[1].at - b[1].at).forEach(([k, n]) => {
      const li = document.createElement('li'); li.className = n.done ? 'done' : '';
      li.innerHTML = `<button data-a="t">${n.done ? '✅' : '⬜️'}</button><span>${esc(n.text)}<br><small class="who">${esc(n.name)}</small></span><button data-a="d">🗑️</button>`;
      li.querySelector('[data-a=t]').onclick = () => B.update(`${base}/notes/${k}`, { done: !n.done });
      li.querySelector('[data-a=d]').onclick = () => confirm('Silinsin mi?') && B.remove(`${base}/notes/${k}`);
      ul.appendChild(li);
    });
  });
  $('#noteForm').onsubmit = e => {
    e.preventDefault();
    const t = $('#noteIn').value.trim(); if (!t) return;
    B.push(`${base}/notes`, { text: t.slice(0, 200), name, done: false, at: Date.now() });
    $('#noteIn').value = '';
  };
}

/* ---- Sekmeler ---- */
function setupTabs() {
  document.querySelectorAll('.tabs button').forEach(b => b.onclick = () => {
    activeTab = b.dataset.tab;
    document.querySelectorAll('.tabs button').forEach(x => x.classList.toggle('active', x === b));
    document.querySelectorAll('.tab').forEach(t => t.classList.toggle('active', t.id === 'tab-' + activeTab));
    if (activeTab === 'chat') { $('#unread').hidden = true; const m = $('#messages'); m.scrollTop = m.scrollHeight; }
  });
}

boot();
