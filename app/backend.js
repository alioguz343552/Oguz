const ALPH = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
export function makeCode(n = 8) {
  return [...crypto.getRandomValues(new Uint8Array(n))].map(x => ALPH[x % ALPH.length]).join('');
}

function setPath(obj, path, val) {
  const ks = path.split('.');
  let o = obj;
  for (let i = 0; i < ks.length - 1; i++) {
    if (!o[ks[i]] || typeof o[ks[i]] !== 'object') o[ks[i]] = {};
    o = o[ks[i]];
  }
  o[ks[ks.length - 1]] = val;
}

/* Demo: localStorage + BroadcastChannel. Her sekme ayrı bir kişi. */
class LocalBackend {
  constructor() {
    this.demo = true;
    this.subs = new Set();
    this.ch = new BroadcastChannel('yanimda-demo');
    this.ch.onmessage = () => this._emit();
  }
  async init() {
    let u = sessionStorage.getItem('demo-uid');
    if (!u) { u = 'u' + makeCode(10); sessionStorage.setItem('demo-uid', u); }
    this.uid = u;
    return u;
  }
  _read(k, def) { try { return JSON.parse(localStorage.getItem('yd:' + k)) ?? def; } catch { return def; } }
  _write(k, v) { localStorage.setItem('yd:' + k, JSON.stringify(v)); this.ch.postMessage(k); this._emit(); }
  _emit() { for (const f of this.subs) f(); }
  _sub(fn) { this.subs.add(fn); queueMicrotask(fn); return () => this.subs.delete(fn); }

  async createCouple(name) {
    const code = makeCode();
    this._write('c:' + code, { members: [this.uid], names: { [this.uid]: name }, createdAt: Date.now(), presence: {} });
    return code;
  }
  async joinCouple(code, name) {
    const c = this._read('c:' + code);
    if (!c) throw new Error('Bu kodla bir bağ bulunamadı.');
    if (!c.members.includes(this.uid)) {
      if (c.members.length >= 2) throw new Error('Bu bağ zaten iki kişilik 💞');
      c.members.push(this.uid);
    }
    c.names[this.uid] = name;
    this._write('c:' + code, c);
  }
  subscribeCouple(code, cb) { return this._sub(() => cb(this._read('c:' + code, null))); }
  async updateCouple(code, patch) {
    const c = this._read('c:' + code);
    for (const [k, v] of Object.entries(patch)) setPath(c, k, v);
    this._write('c:' + code, c);
  }
  async addMessage(code, m) {
    const l = this._read('m:' + code, []);
    l.push({ id: makeCode(12), ...m });
    this._write('m:' + code, l.slice(-150));
  }
  subscribeMessages(code, cb) { return this._sub(() => cb(this._read('m:' + code, []))); }
  async setAnswer(code, day, text) {
    const a = this._read('a:' + code, {});
    a[day] = { ...(a[day] || {}), [this.uid]: text };
    this._write('a:' + code, a);
  }
  subscribeAnswers(code, cb) { return this._sub(() => cb(this._read('a:' + code, {}))); }
}

/* Gerçek: Firebase anonim giriş + Firestore gerçek zamanlı dinleme. */
class FirebaseBackend {
  constructor(cfg) { this.cfg = cfg; this.demo = false; }
  async init() {
    const B = 'https://www.gstatic.com/firebasejs/10.14.1/';
    const [{ initializeApp }, A, F] = await Promise.all([
      import(B + 'firebase-app.js'), import(B + 'firebase-auth.js'), import(B + 'firebase-firestore.js'),
    ]);
    this.F = F;
    const app = initializeApp(this.cfg);
    try { this.db = F.initializeFirestore(app, { localCache: F.persistentLocalCache() }); }
    catch { this.db = F.getFirestore(app); }
    const auth = A.getAuth(app);
    await auth.authStateReady();
    if (!auth.currentUser) await A.signInAnonymously(auth);
    this.uid = auth.currentUser.uid;
    return this.uid;
  }
  _doc(...p) { return this.F.doc(this.db, 'couples', ...p); }
  async createCouple(name) {
    const code = makeCode();
    await this.F.setDoc(this._doc(code), { members: [this.uid], names: { [this.uid]: name }, createdAt: Date.now(), presence: {} });
    return code;
  }
  async joinCouple(code, name) {
    let snap;
    try { snap = await this.F.getDoc(this._doc(code)); }
    catch { throw new Error('Kod bulunamadı ya da bu bağ zaten iki kişilik.'); }
    if (!snap.exists()) throw new Error('Bu kodla bir bağ bulunamadı.');
    const m = snap.data().members || [];
    if (m.includes(this.uid)) return this.F.updateDoc(this._doc(code), { [`names.${this.uid}`]: name });
    if (m.length >= 2) throw new Error('Bu bağ zaten iki kişilik 💞');
    await this.F.updateDoc(this._doc(code), { members: [...m, this.uid], [`names.${this.uid}`]: name });
  }
  subscribeCouple(code, cb) {
    return this.F.onSnapshot(this._doc(code), s => cb(s.exists() ? s.data() : null), e => console.error(e));
  }
  updateCouple(code, patch) { return this.F.updateDoc(this._doc(code), patch); }
  addMessage(code, m) { return this.F.addDoc(this.F.collection(this.db, 'couples', code, 'messages'), m); }
  subscribeMessages(code, cb) {
    const F = this.F;
    const q = F.query(F.collection(this.db, 'couples', code, 'messages'), F.orderBy('createdAt', 'desc'), F.limit(150));
    return F.onSnapshot(q, s => cb(s.docs.map(d => ({ id: d.id, ...d.data() })).reverse()), e => console.error(e));
  }
  setAnswer(code, day, text) {
    return this.F.setDoc(this._doc(code, 'answers', day), { [this.uid]: text }, { merge: true });
  }
  subscribeAnswers(code, cb) {
    return this.F.onSnapshot(this.F.collection(this.db, 'couples', code, 'answers'), s => {
      const o = {}; s.docs.forEach(d => { o[d.id] = d.data(); }); cb(o);
    }, e => console.error(e));
  }
}

export function createBackend() {
  const c = window.YANIMDA_FIREBASE;
  return c && c.apiKey ? new FirebaseBackend(c) : new LocalBackend();
}
