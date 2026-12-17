"use strict";
const $ = (s, r = document) => r.querySelector(s);
const $$ = (s, r = document) => [...r.querySelectorAll(s)];
const esc = s => String(s ?? "").replace(/[&<>"']/g, c => ({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
const fmtDate = iso => iso ? new Date(iso).toLocaleString("tr-TR", {dateStyle:"short", timeStyle:"medium"}) : "—";
const STATUS = {queued:"Kuyrukta", running:"Çalışıyor", paused:"Beklemede", completed:"Tamamlandı",
  stopped:"Durduruldu", failed:"Hata", scheduled:"Zamanlandı"};
const SENT = {olumlu:"Olumlu", olumsuz:"Olumsuz", notr:"Nötr"};
const LEN = {kisa:"Kısa", orta:"Orta", uzun:"Uzun"};
let META = {}, BIZ = [], PROF = [], TASKS = new Map();

async function api(path, opt = {}) {
  const r = await fetch(path, {headers: {"Content-Type": "application/json"}, ...opt,
    body: opt.body ? JSON.stringify(opt.body) : undefined});
  if (r.status === 204) return null;
  const data = await r.json().catch(() => ({}));
  if (!r.ok) {
    const d = data.detail;
    throw new Error(Array.isArray(d) ? d.map(x => `${x.loc?.slice(-1)[0]}: ${x.msg}`).join(", ") : d || r.statusText);
  }
  return data;
}
function toast(msg, err) {
  const d = document.createElement("div"); d.textContent = msg; if (err) d.className = "e";
  $("#toast").appendChild(d); setTimeout(() => d.remove(), 3500);
}
const guard = fn => async (...a) => { try { await fn(...a); } catch (e) { toast(e.message, true); } };
const stars = n => "★".repeat(n) + `<i>${"★".repeat(5 - n)}</i>`;

// ---------------------------------------------------------------- navigasyon
const loaders = {};
function show(view) {
  $$("#nav a").forEach(a => a.classList.toggle("on", a.dataset.view === view));
  $$(".view").forEach(v => v.classList.toggle("on", v.id === "v-" + view));
  $("#title").textContent = $(`#nav a[data-view=${view}]`).textContent;
  if (location.hash.slice(1) !== view) history.replaceState(null, "", "#" + view);
  loaders[view]?.();
}
window.addEventListener("hashchange", () => { const v = location.hash.slice(1); if (v in loaders) show(v); });
$$("#nav a").forEach(a => a.onclick = () => show(a.dataset.view));

// ---------------------------------------------------------------- grafikler (bağımlılıksız SVG)
function barChart(el, labels, values, {colors, h = 190} = {}) {
  const w = 460, pad = 26, max = Math.max(1, ...values), bw = (w - pad * 2) / labels.length;
  const bars = values.map((v, i) => {
    const bh = (h - 44) * v / max, x = pad + i * bw + bw * .18, y = h - 24 - bh;
    const c = colors ? colors[i % colors.length] : "url(#g1)";
    return `<rect x="${x}" y="${y}" width="${bw * .64}" height="${bh}" rx="5" fill="${c}"><title>${esc(labels[i])}: ${v}</title></rect>
      <text x="${x + bw * .32}" y="${y - 6}" text-anchor="middle">${v}</text>
      <text x="${x + bw * .32}" y="${h - 8}" text-anchor="middle">${esc(labels[i])}</text>`;
  }).join("");
  el.innerHTML = `<svg viewBox="0 0 ${w} ${h}"><defs><linearGradient id="g1" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#e6c78a"/><stop offset="1" stop-color="#8a6d36"/></linearGradient></defs>
    <line x1="${pad}" x2="${w - pad}" y1="${h - 24}" y2="${h - 24}" stroke="#232a39"/>${bars}</svg>`;
}
function hbarChart(el, rows) {
  if (!rows.length) return el.innerHTML = `<div class="empty">Veri yok</div>`;
  const w = 460, rh = 24, h = rows.length * rh + 6, max = Math.max(1, ...rows.map(r => r.n)), lw = 150;
  el.innerHTML = `<svg viewBox="0 0 ${w} ${h}">${rows.map((r, i) => {
    const bw = (w - lw - 70) * r.n / max, y = i * rh + 4;
    return `<text x="0" y="${y + 14}">${esc(r.name.slice(0, 22))}</text>
      <rect x="${lw}" y="${y + 3}" width="${Math.max(2, bw)}" height="14" rx="4" fill="#c9a35c" opacity=".85"/>
      <text x="${lw + bw + 8}" y="${y + 14}">${r.n}${r.avg ? ` · ${r.avg}★` : ""}</text>`;
  }).join("")}</svg>`;
}
function areaChart(el, pts) {
  if (pts.length < 2) return el.innerHTML = `<div class="empty">Zaman serisi için yeterli veri yok</div>`;
  const w = 460, h = 190, pad = 26, max = Math.max(1, ...pts.map(p => p.n));
  const X = i => pad + i * (w - pad * 2) / (pts.length - 1), Y = v => h - 24 - (h - 44) * v / max;
  const line = pts.map((p, i) => `${i ? "L" : "M"}${X(i)},${Y(p.n)}`).join("");
  const lbl = i => new Date(pts[i].minute + ":00Z").toLocaleTimeString("tr-TR", {hour:"2-digit", minute:"2-digit"});
  el.innerHTML = `<svg viewBox="0 0 ${w} ${h}"><defs><linearGradient id="g2" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#c9a35c" stop-opacity=".45"/><stop offset="1" stop-color="#c9a35c" stop-opacity="0"/></linearGradient></defs>
    <path d="${line}L${X(pts.length - 1)},${h - 24}L${X(0)},${h - 24}Z" fill="url(#g2)"/>
    <path d="${line}" fill="none" stroke="#e6c78a" stroke-width="2"/>
    <text x="${pad}" y="${h - 6}">${lbl(0)}</text><text x="${w - pad}" y="${h - 6}" text-anchor="end">${lbl(pts.length - 1)}</text>
    <text x="${pad}" y="14">maks ${max}/dk</text></svg>`;
}
function stackChart(el, groups) {
  const w = 460, h = 190, colors = {olumlu:"#3fbf86", notr:"#8b93a7", olumsuz:"#e5566b", kisa:"#5b8def", orta:"#c9a35c", uzun:"#b48ef0"};
  let y = 18, out = "";
  for (const [title, obj, names] of groups) {
    const total = Object.values(obj).reduce((a, b) => a + b, 0) || 1; let x = 0;
    out += `<text x="0" y="${y}">${title}</text>`;
    for (const k of Object.keys(names)) {
      const v = obj[k] || 0, bw = (w) * v / total;
      if (v) out += `<rect x="${x}" y="${y + 8}" width="${bw}" height="22" fill="${colors[k]}"><title>${names[k]}: ${v}</title></rect>
        ${bw > 50 ? `<text x="${x + 8}" y="${y + 23}" style="fill:#0b0d12;font-weight:600">${names[k]} ${Math.round(v * 100 / total)}%</text>` : ""}`;
      x += bw;
    }
    y += 80;
  }
  el.innerHTML = `<svg viewBox="0 0 ${w} ${h}">${out}</svg>`;
}

// ---------------------------------------------------------------- genel bakış
loaders.dashboard = guard(async () => {
  const [s, tasks] = await Promise.all([api("/api/stats"), api("/api/tasks")]);
  const m = s.summary;
  const kpi = (l, v, g) => `<div class="kpi ${g ? "gold" : ""}"><small>${l}</small><b>${v ?? "—"}</b></div>`;
  $("#kpis").innerHTML = kpi("Toplam yorum", m.total, 1) + kpi("Ortalama puan", m.avg_rating ? m.avg_rating + "★" : "—") +
    kpi("Tekrar oranı", m.total ? (m.dups * 100 / m.total).toFixed(1) + "%" : "—") +
    kpi("Ort. benzerlik", m.avg_sim != null ? (m.avg_sim * 100).toFixed(0) + "%" : "—") +
    kpi("Ort. uzunluk", m.avg_len ? m.avg_len + " krk" : "—") +
    kpi("Aktif profil", `${m.active_profiles}/${m.profiles}`) + kpi("İşletme", m.businesses) + kpi("Görev", m.tasks);
  barChart($("#chRatings"), ["1★","2★","3★","4★","5★"], [1,2,3,4,5].map(i => s.ratings[i] || 0),
    {colors: ["#e5566b","#e98a5a","#8b93a7","#9ccf7a","#3fbf86"]});
  areaChart($("#chTimeline"), s.timeline.slice().reverse());
  hbarChart($("#chBusiness"), s.per_business);
  stackChart($("#chSent"), [["Duygu", s.sentiments, SENT], ["Uzunluk", s.lengths, LEN]]);
  tasks.forEach(t => TASKS.set(t.id, t));
  renderActive();
});
function renderActive() {
  const act = [...TASKS.values()].filter(t => ["running","paused","queued","scheduled"].includes(t.status));
  $("#activeTasks").innerHTML = act.length ? `<table class="tbl">${act.map(taskRow).join("")}</table>`
    : `<div class="empty">Çalışan görev yok</div>`;
}
function reviewCard(r) {
  return `<div class="rev ${r.is_duplicate ? "dup" : ""}"><header><span class="stars">${stars(r.rating)}</span>
    <b>${esc(r.business_name ?? "")}</b><span>${esc(r.profile_name ?? "")}</span>
    <span class="tag sim">Simülasyon</span><span class="tag">${SENT[r.sentiment] || r.sentiment}</span>
    <span class="tag">${LEN[r.length] || r.length}</span>
    ${r.max_similarity != null ? `<span class="tag ${r.is_duplicate ? "dup" : ""}">Benzerlik ${(r.max_similarity * 100).toFixed(0)}%</span>` : ""}
    ${r.attempts > 1 ? `<span class="tag">${r.attempts} deneme</span>` : ""}
    <span class="grow"></span>${r.created_at ? `<span>${fmtDate(r.created_at)}</span>` : ""}</header>${esc(r.text)}</div>`;
}

// ---------------------------------------------------------------- görevler
function taskRow(t) {
  const pct = Math.round((t.done + t.failed) * 100 / t.total);
  const btn = (a, l) => `<button class="btn xs ghost" data-act="${a}" data-id="${t.id}">${l}</button>`;
  const acts = [];
  if (["running","queued","scheduled"].includes(t.status)) acts.push(btn("pause", "Beklet"));
  if (t.status === "paused") acts.push(btn("resume", "Devam"));
  if (!["completed","stopped","failed"].includes(t.status)) acts.push(btn("stop", "Durdur"));
  else acts.push(btn("delete", "Sil"));
  return `<tr id="task-${t.id}"><td>#${t.id}</td><td><b>${esc(t.name)}</b><br><small class="muted">
    ${t.business_ids.length} işletme · ${t.profile_ids.length || "tüm"} profil · ${META.sentiments?.[t.sentiment] ?? t.sentiment}
    ${t.scheduled_at ? " · ⏱ " + fmtDate(t.scheduled_at) : ""}</small></td>
    <td><span class="badge s-${t.status}">${STATUS[t.status]}</span></td>
    <td><div class="prog ${t.status === "failed" ? "err" : ""}"><i style="width:${pct}%"></i></div>
    <small class="muted">${t.done}/${t.total}${t.failed ? ` · ${t.failed} hata` : ""}</small></td>
    <td class="act">${acts.join("")}</td></tr>`;
}
function renderTasks() {
  const list = [...TASKS.values()].sort((a, b) => b.id - a.id);
  $("#taskTbl").innerHTML = list.length ? `<tr><th>ID</th><th>Görev</th><th>Durum</th><th>İlerleme</th><th></th></tr>` +
    list.map(taskRow).join("") : `<tr><td class="empty">Henüz görev yok</td></tr>`;
}
loaders.tasks = guard(async () => {
  const [tasks] = await Promise.all([api("/api/tasks"), loadRefs()]);
  TASKS = new Map(tasks.map(t => [t.id, t]));
  renderTasks();
  const chip = (x, label) => `<span class="chip" data-id="${x.id}">${esc(label)}</span>`;
  $("#bizPick").innerHTML = BIZ.map(b => chip(b, `${b.name} · ${META.categories[b.category]}`)).join("");
  $("#profPick").innerHTML = PROF.filter(p => p.active).map(p => chip(p, p.name)).join("");
  $$("#bizPick .chip").slice(0, 1).forEach(c => c.classList.add("on"));
});
document.addEventListener("click", e => {
  const c = e.target.closest(".chip"); if (c) c.classList.toggle("on");
});
document.addEventListener("click", guard(async e => {
  const b = e.target.closest("button[data-act]"); if (!b) return;
  const id = +b.dataset.id, act = b.dataset.act;
  if (act === "delete") { await api(`/api/tasks/${id}`, {method: "DELETE"}); TASKS.delete(id); }
  else { const t = await api(`/api/tasks/${id}/${act}`, {method: "POST"}); TASKS.set(t.id, t); }
  renderTasks(); renderActive();
}));
$("#taskForm").onsubmit = guard(async e => {
  e.preventDefault();
  const f = new FormData(e.target);
  const body = {
    name: f.get("name"), total: +f.get("total"), sentiment: f.get("sentiment"), length: f.get("length"),
    interval_ms: +f.get("interval_ms"),
    business_ids: $$("#bizPick .chip.on").map(c => +c.dataset.id),
    profile_ids: $$("#profPick .chip.on").map(c => +c.dataset.id),
    scheduled_at: f.get("scheduled_at") ? new Date(f.get("scheduled_at")).toISOString() : null,
  };
  if (!body.business_ids.length) throw new Error("En az bir işletme seçin");
  const t = await api("/api/tasks", {method: "POST", body});
  TASKS.set(t.id, t); renderTasks();
  toast(`Görev #${t.id} ${t.status === "scheduled" ? "zamanlandı" : "kuyruğa alındı"}`);
});

// ---------------------------------------------------------------- profiller
async function loadRefs() {
  [BIZ, PROF] = await Promise.all([api("/api/businesses"), api("/api/profiles")]);
}
loaders.profiles = guard(async () => {
  PROF = await api("/api/profiles");
  $("#profTbl").innerHTML = `<tr><th>Ad</th><th>Kişilik</th><th>Eğilim</th><th>Uzunluk</th><th>Yorum</th><th>Ort.</th><th>Durum</th><th></th></tr>` +
    PROF.map(p => `<tr><td><b>${esc(p.name)}</b></td><td>${META.personas[p.persona]}</td><td>${p.bias > 0 ? "+" : ""}${p.bias}</td>
      <td>${LEN[p.verbosity]}</td><td>${p.review_count}</td><td>${p.avg_rating ?? "—"}</td>
      <td><span class="badge ${p.active ? "s-running" : "s-stopped"}">${p.active ? "Aktif" : "Pasif"}</span></td>
      <td class="act"><button class="btn xs ghost" data-p="hist" data-id="${p.id}">Geçmiş</button>
      <button class="btn xs ghost" data-p="edit" data-id="${p.id}">Düzenle</button>
      <button class="btn xs ghost danger" data-p="del" data-id="${p.id}">Sil</button></td></tr>`).join("");
});
$("#profTbl").onclick = guard(async e => {
  const b = e.target.closest("button[data-p]"); if (!b) return;
  const p = PROF.find(x => x.id === +b.dataset.id);
  if (b.dataset.p === "del") {
    if (!confirm(`${p.name} ve tüm yorum geçmişi silinsin mi?`)) return;
    await api(`/api/profiles/${p.id}`, {method: "DELETE"}); loaders.profiles();
  } else if (b.dataset.p === "edit") {
    const f = $("#profForm");
    f.id.value = p.id; f.name.value = p.name; f.persona.value = p.persona; f.bias.value = p.bias;
    f.verbosity.value = p.verbosity; f.active.checked = !!p.active;
    $("#profSubmit").textContent = "Güncelle"; $("#profCancel").hidden = false; f.name.focus();
  } else {
    const rs = await api(`/api/profiles/${p.id}/reviews`);
    $("#profHistory").hidden = false;
    $("#profHistTitle").textContent = `${p.name} — Yorum Geçmişi (${rs.length})`;
    $("#profHistList").innerHTML = rs.length ? rs.map(r => reviewCard({...r, profile_name: p.name})).join("") : `<div class="empty">Yorum yok</div>`;
    $("#profHistory").scrollIntoView({behavior: "smooth"});
  }
});
function resetProfForm() { const f = $("#profForm"); f.reset(); f.id.value = ""; $("#profSubmit").textContent = "Kaydet"; $("#profCancel").hidden = true; }
$("#profCancel").onclick = resetProfForm;
$("#profForm").onsubmit = guard(async e => {
  e.preventDefault(); const f = e.target;
  const body = {name: f.name.value, persona: f.persona.value, bias: +f.bias.value, verbosity: f.verbosity.value, active: f.active.checked};
  if (f.id.value) await api(`/api/profiles/${f.id.value}`, {method: "PUT", body});
  else await api("/api/profiles", {method: "POST", body});
  toast("Profil kaydedildi"); resetProfForm(); loaders.profiles();
});
$("#bulkBtn").onclick = guard(async () => {
  const r = await api("/api/profiles/bulk", {method: "POST", body: {count: +$("#bulkN").value}});
  toast(`${r.created} sentetik profil oluşturuldu`); loaders.profiles();
});

// ---------------------------------------------------------------- işletmeler
loaders.businesses = guard(async () => {
  BIZ = await api("/api/businesses");
  $("#bizTbl").innerHTML = `<tr><th>Ad</th><th>Kategori</th><th>Şehir</th><th>Yorum</th><th>Ort.</th><th>Tekrar</th><th></th></tr>` +
    BIZ.map(b => `<tr><td><b>${esc(b.name)}</b></td><td>${META.categories[b.category]}</td><td>${esc(b.city)}</td>
      <td>${b.review_count}</td><td>${b.avg_rating ?? "—"}</td><td>${b.duplicate_count || 0}</td>
      <td class="act"><button class="btn xs ghost danger" data-b="${b.id}">Sil</button></td></tr>`).join("");
});
$("#bizTbl").onclick = guard(async e => {
  const b = e.target.closest("button[data-b]"); if (!b || !confirm("İşletme ve yorumları silinsin mi?")) return;
  await api(`/api/businesses/${b.dataset.b}`, {method: "DELETE"}); loaders.businesses();
});
$("#bizForm").onsubmit = guard(async e => {
  e.preventDefault(); const f = e.target;
  await api("/api/businesses", {method: "POST", body: {name: f.name.value, category: f.category.value, city: f.city.value}});
  f.reset(); toast("İşletme eklendi"); loaders.businesses();
});

// ---------------------------------------------------------------- yorumlar
let revOffset = 0;
async function fetchReviews(append) {
  const p = new URLSearchParams({limit: 50, offset: append ? revOffset : 0});
  if ($("#fBiz").value) p.set("business_id", $("#fBiz").value);
  if ($("#fRating").value) p.set("rating", $("#fRating").value);
  if ($("#fDup").value) p.set("duplicate", $("#fDup").value);
  if ($("#fQ").value.trim()) p.set("q", $("#fQ").value.trim());
  const r = await api("/api/reviews?" + p);
  revOffset = (append ? revOffset : 0) + r.items.length;
  const html = r.items.map(reviewCard).join("");
  $("#revList").innerHTML = append ? $("#revList").innerHTML + html : (html || `<div class="empty">Yorum bulunamadı</div>`);
  $("#revCount").textContent = `${r.total} yorum`;
  $("#moreRev").hidden = revOffset >= r.total;
}
loaders.reviews = guard(async () => {
  BIZ = await api("/api/businesses");
  const cur = $("#fBiz").value;
  $("#fBiz").innerHTML = `<option value="">Tüm işletmeler</option>` + BIZ.map(b => `<option value="${b.id}">${esc(b.name)}</option>`).join("");
  $("#fBiz").value = cur;
  await fetchReviews(false);
});
["#fBiz", "#fRating", "#fDup"].forEach(s => $(s).onchange = guard(() => fetchReviews(false)));
let qT; $("#fQ").oninput = () => { clearTimeout(qT); qT = setTimeout(guard(() => fetchReviews(false)), 300); };
$("#moreRev").onclick = guard(() => fetchReviews(true));
$("#clearRev").onclick = guard(async () => {
  if (!confirm("Tüm simülasyon yorumları silinsin mi?")) return;
  await api("/api/reviews", {method: "DELETE"}); toast("Yorumlar silindi"); fetchReviews(false);
});

// ---------------------------------------------------------------- analiz
loaders.analysis = () => { if (!$("#dupTh").value) $("#dupTh").value = META.duplicate_threshold; };
$("#prevForm").onsubmit = guard(async e => {
  e.preventDefault(); const f = new FormData(e.target);
  const body = Object.fromEntries(f); body.count = +body.count; body.rating = body.rating ? +body.rating : null;
  const out = await api("/api/generate/preview", {method: "POST", body});
  $("#prevOut").innerHTML = out.map(r => reviewCard({...r, business_name: "Önizleme"})).join("");
});
$("#simBtn").onclick = guard(async () => {
  const r = await api("/api/analysis/similarity", {method: "POST", body: {a: $("#simA").value, b: $("#simB").value}});
  $("#simOut").textContent = `%${(r.similarity * 100).toFixed(1)} ${r.similarity >= r.threshold ? "· TEKRAR" : "· özgün"}`;
});
$("#dupBtn").onclick = guard(async () => {
  const r = await api(`/api/analysis/duplicates?threshold=${$("#dupTh").value}`);
  $("#dupOut").innerHTML = `<div class="muted">${r.scanned} yorum tarandı, ${r.pairs.length} benzer çift bulundu (eşik %${(r.threshold * 100).toFixed(0)}).</div>` +
    r.pairs.map(p => `<div class="rev dup"><header><b>#${p.a} ↔ #${p.b}</b><span class="tag dup">%${(p.similarity * 100).toFixed(1)}</span></header>
      <div class="pair"><div>${esc(p.text_a)}</div><div>${esc(p.text_b)}</div></div></div>`).join("");
});

// ---------------------------------------------------------------- kayıtlar
const logLine = l => `<div class="l-${l.level}"><span class="t">${fmtDate(l.created_at)}</span>${l.task_id ? `[#${l.task_id}] ` : ""}${esc(l.message)}</div>`;
loaders.logs = guard(async () => { $("#logList").innerHTML = (await api("/api/logs?limit=500")).map(logLine).join(""); });
$("#logRefresh").onclick = () => loaders.logs();

// ---------------------------------------------------------------- canlı akış (SSE)
let dashTimer;
function connect() {
  const es = new EventSource("/api/events");
  es.onopen = () => { $("#liveDot").className = "dot ok"; $("#liveText").textContent = "Canlı"; };
  es.onerror = () => { $("#liveDot").className = "dot err"; $("#liveText").textContent = "Bağlantı koptu, yeniden deneniyor…"; };
  es.addEventListener("review", e => {
    const r = JSON.parse(e.data), feed = $("#feed");
    feed.insertAdjacentHTML("afterbegin", reviewCard(r));
    while (feed.children.length > 40) feed.lastChild.remove();
    if ($("#v-dashboard").classList.contains("on")) { clearTimeout(dashTimer); dashTimer = setTimeout(loaders.dashboard, 1200); }
  });
  es.addEventListener("task", e => {
    const t = JSON.parse(e.data); TASKS.set(t.id, t);
    const row = $(`#taskTbl #task-${t.id}`);
    if (row) row.outerHTML = taskRow(t); else if ($("#v-tasks").classList.contains("on")) renderTasks();
    renderActive(); refreshEngine();
  });
  es.addEventListener("log", e => {
    const l = JSON.parse(e.data);
    $("#logList").insertAdjacentHTML("afterbegin", logLine(l));
    if (l.level === "error") toast(l.message, true);
  });
}
let engT;
function refreshEngine() {
  clearTimeout(engT);
  engT = setTimeout(guard(async () => {
    const s = await api("/api/engine");
    $("#engineInfo").textContent = `${s.workers} işçi · ${s.active_tasks.length} aktif · ${s.task_counts.scheduled || 0} zamanlı`;
  }), 300);
}

// ---------------------------------------------------------------- başlat
(async function init() {
  META = await api("/api/meta");
  $$("select[data-meta]").forEach(s => s.innerHTML = Object.entries(META[s.dataset.meta]).map(([k, v]) => `<option value="${k}">${v}</option>`).join(""));
  connect(); refreshEngine();
  show(location.hash.slice(1) in loaders ? location.hash.slice(1) : "dashboard");
})();
