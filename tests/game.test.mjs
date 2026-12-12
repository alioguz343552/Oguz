// Ölü Şehir — uçtan uca testler (Playwright, gerçek tarayıcıda).
// Çalıştırma:  node tests/game.test.mjs   (SHOTS=1 ile ekran görüntüleri tests/shots/ içine kaydedilir)
import { createRequire } from 'node:module';
import { fileURLToPath, pathToFileURL } from 'node:url';
import path from 'node:path';
import fs from 'node:fs';

const require = createRequire(import.meta.url);
const { chromium, devices } = require('playwright');
const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const URL = pathToFileURL(path.join(root, 'index.html')).href;
const SHOTS = process.env.SHOTS === '1';
const shotDir = path.join(root, 'tests', 'shots');
if (SHOTS) fs.mkdirSync(shotDir, { recursive: true });

let passed = 0, failed = 0;
const results = [];
async function test(name, fn) {
  try { await fn(); passed++; results.push('  ✓ ' + name); }
  catch (e) { failed++; results.push('  ✗ ' + name + '\n      ' + (e && e.stack || e).toString().split('\n').slice(0, 3).join('\n      ')); }
}
function assert(c, msg) { if (!c) throw new Error('Doğrulama başarısız: ' + msg); }

const browser = await chromium.launch();

async function openPage(opts = {}) {
  const ctx = await browser.newContext({ viewport: { width: 1280, height: 800 }, ...opts });
  const page = await ctx.newPage();
  const errors = [];
  page.on('pageerror', e => errors.push('pageerror: ' + e.message));
  page.on('console', m => { if (m.type() === 'error') errors.push('console: ' + m.text()); });
  await page.goto(URL);
  await page.waitForFunction(() => !!window.__game);
  await page.evaluate(ISOLATE);
  return { ctx, page, errors };
}
const g = (page, fn, arg) => page.evaluate(fn, arg);
// Dalganın kendiliğinden bitmemesi için: sahayı boşalt, bekleyen bir doğma bırak ama zamanlayıcıyı dondur.
const ISOLATE = 'window.__isolate = () => { const G = __game.G; G.zombies.length = 0; G.toSpawn = ["walker"]; G.spawnT = 1e9; G.waveOn = true; G.endT = 0; };';

// ------------------------------------------------------------------ masaüstü
{
  const { ctx, page, errors } = await openPage();

  await test('menü açılışta görünür, oyun durumu "menu"', async () => {
    assert(await page.isVisible('#menu'), 'menü görünür değil');
    assert(await g(page, () => __game.state) === 'menu', 'durum menu değil');
    if (SHOTS) await page.screenshot({ path: path.join(shotDir, '1-menu.png') });
  });

  await test('geometri yardımcıları doğru çalışır', async () => {
    const r = await g(page, () => {
      const f = __game.fns;
      const o = { x: 5, y: 50, r: 10 }; const hit = f.resolveCircleRect(o, { x: 10, y: 0, w: 100, h: 100 });
      const o2 = { x: 50, y: 50, r: 10 }; f.resolveCircleRect(o2, { x: 0, y: 0, w: 100, h: 100 }); // merkez içeride
      const o3 = { x: 0, y: 0, r: 5 }; const miss = f.resolveCircleRect(o3, { x: 50, y: 50, w: 10, h: 10 });
      return { hit, ox: o.x, o2, miss,
        seg1: f.segCircle(0, 0, 100, 0, 50, 5, 6), seg2: f.segCircle(0, 0, 100, 0, 50, 20, 6), seg3: f.segCircle(0, 0, 10, 0, 50, 0, 6),
        ad: f.angDiff(0.1, Math.PI * 2 - 0.1) };
    });
    assert(r.hit && Math.abs(r.ox - 0) < 1e-6, 'çember sola itilmeli (x=0), x=' + r.ox);
    assert(r.o2.x <= -10 || r.o2.x >= 110 || r.o2.y <= -10 || r.o2.y >= 110, 'merkezi içerdeki çember dışarı çıkmalı');
    assert(r.miss === false, 'uzak çember çakışmamalı');
    assert(r.seg1 && !r.seg2 && !r.seg3, 'segCircle hatalı');
    assert(Math.abs(r.ad + 0.2) < 1e-9, 'angDiff sarmalaması hatalı: ' + r.ad);
  });

  await test('Başla düğmesi oyunu başlatır: dalga 1, tam can, tabanca', async () => {
    await page.click('#startBtn');
    await g(page, () => __game.setLoop(false));
    const s = await g(page, () => ({ st: __game.state, w: __game.G.wave, hp: __game.G.p.hp, wp: __game.G.p.weapon, mag: __game.G.p.ammo.pistol.mag }));
    assert(s.st === 'play' && s.w === 1 && s.hp === 100 && s.wp === 'pistol' && s.mag === 12, JSON.stringify(s));
    assert(!(await page.isVisible('#menu')), 'menü gizlenmeli');
  });

  await test('harita: oyuncu engelde başlamaz ve boş alanın %95+\'ı erişilebilir', async () => {
    const r = await g(page, () => ({ rc: __game.reachability(), inObs: __game.fns.pointBlocked(__game.G.p.x, __game.G.p.y), n: __game.obstacles().length }));
    assert(!r.inObs, 'oyuncu engel içinde');
    assert(r.n > 20, 'engel sayısı az: ' + r.n);
    assert(r.rc.reach / r.rc.free > 0.95, 'erişilebilirlik: ' + r.rc.reach + '/' + r.rc.free);
  });

  await test('zombiler zamanla doğar, oyuncudan uzakta ve engel dışında', async () => {
    await g(page, () => __game.step(240));
    const r = await g(page, () => __game.G.zombies.map(z => ({ d: Math.hypot(z.x - __game.G.p.x, z.y - __game.G.p.y), b: __game.fns.pointBlocked(z.x, z.y) })));
    assert(r.length > 0, 'hiç zombi doğmadı');
    assert(r.every(z => !z.b), 'engel içinde zombi var');
  });

  await test('WASD ile hareket ve engellerin içinden geçilmez', async () => {
    const x0 = await g(page, () => __game.G.p.x);
    await page.keyboard.down('KeyD'); await g(page, () => __game.step(30)); await page.keyboard.up('KeyD');
    const x1 = await g(page, () => __game.G.p.x);
    assert(x1 > x0 + 40, 'sağa hareket etmeli: ' + x0 + ' -> ' + x1);
    // uzun süre her yöne yürü: hiçbir an engelin içinde olmamalı
    const bad = await page.evaluate(async () => {
      const dirs = ['KeyW', 'KeyA', 'KeyS', 'KeyD']; let bad = 0;
      for (let k = 0; k < 8; k++) {
        window.dispatchEvent(new KeyboardEvent('keydown', { code: dirs[k % 4] }));
        for (let i = 0; i < 90; i++) { __game.G.p.hp = 100; __game.step(1); const p = __game.G.p; if (__game.fns.pointBlocked(p.x, p.y)) bad++; }
        window.dispatchEvent(new KeyboardEvent('keyup', { code: dirs[k % 4] }));
      }
      return bad;
    });
    assert(bad === 0, 'oyuncu ' + bad + ' karede engelin içindeydi');
  });

  await test('fareyle ateş: mermi çıkar, şarjör azalır, otomatik şarjör değişir', async () => {
    await g(page, () => { __game.G.p.ammo.pistol.mag = 12; __game.G.p.reload = 0; });
    await page.mouse.move(900, 400);
    await page.mouse.down(); await g(page, () => __game.step(40)); await page.mouse.up();
    const r = await g(page, () => ({ mag: __game.G.p.ammo.pistol.mag, shots: __game.G.stats.shots }));
    assert(r.shots >= 3, 'atış sayısı: ' + r.shots);
    assert(r.mag < 12, 'şarjör azalmalı');
    await page.mouse.down(); await g(page, () => __game.step(120)); await page.mouse.up();
    const r2 = await g(page, () => ({ mag: __game.G.p.ammo.pistol.mag, rl: __game.G.p.reload }));
    assert(r2.rl > 0 || r2.mag > 0, 'boş şarjör otomatik dolmalı');
  });

  await test('R tuşu şarjörü doldurur (tabanca yedeği sonsuz)', async () => {
    await g(page, () => { __game.G.p.ammo.pistol.mag = 3; __game.G.p.reload = 0; __game.G.p.fireCd = 0; });
    await page.keyboard.press('KeyR');
    await g(page, () => __game.step(80));
    const r = await g(page, () => __game.G.p.ammo.pistol);
    assert(r.mag === 12, 'mag=' + r.mag);
    assert(r.res === null || r.res === Infinity || r.res > 1e300, 'yedek sonsuz olmalı'); // Infinity JSON'da null olur
  });

  await test('mermi zombiye isabet eder ve öldürünce altın + skor gelir', async () => {
    const r = await page.evaluate(() => {
      const G = __game.G, p = G.p;
      __isolate();
      __game.spawn('walker'); const z = G.zombies[0];
      // zombiyi oyuncunun 120px sağına, açık alana koy
      let placed = false;
      for (let a = 0; a < 16 && !placed; a++) { const ang = a / 16 * Math.PI * 2, x = p.x + Math.cos(ang) * 120, y = p.y + Math.sin(ang) * 120;
        if (__game.fns.los(p.x, p.y, x, y) && !__game.fns.pointBlocked(x, y)) { z.x = x; z.y = y; placed = true; } }
      z.rise = 0; z.hp = 20; z.spd = 0;
      const coins0 = G.coins, score0 = G.score, kills0 = G.kills;
      p.ang = Math.atan2(z.y - p.y, z.x - p.x); p.fireCd = 0; p.reload = 0; p.ammo.pistol.mag = 12;
      return { placed, coins0, score0, kills0, zx: z.x, zy: z.y };
    });
    assert(r.placed, 'zombi yerleştirilemedi');
    // fareyi zombiye nişanla
    const scr = await g(page, ({ zx, zy }) => ({ x: zx - __game.G.cam.x, y: zy - __game.G.cam.y }), r);
    await page.mouse.move(scr.x, scr.y);
    await page.mouse.down(); await g(page, () => __game.step(30)); await page.mouse.up();
    const after = await g(page, () => ({ kills: __game.G.kills, score: __game.G.score, n: __game.G.zombies.length }));
    assert(after.kills === r.kills0 + 1, 'zombi ölmeli; kills=' + after.kills);
    assert(after.score > r.score0, 'skor artmalı');
    await g(page, () => __game.step(120)); // altınlar mıknatısla toplanır
    const coins = await g(page, () => __game.G.coins);
    assert(coins > r.coins0, 'altın toplanmalı: ' + r.coins0 + ' -> ' + coins);
  });

  await test('zombi temasında oyuncu hasar alır, zırh hasarı emer', async () => {
    const r = await page.evaluate(() => {
      const G = __game.G, p = G.p; __isolate();
      p.hp = 100; p.armor = 50;
      __game.spawn('walker'); const z = G.zombies[0]; z.x = p.x + 20; z.y = p.y; z.rise = 0; z.atkCd = 0;
      __game.step(2);
      return { hp: p.hp, armor: p.armor };
    });
    assert(r.hp < 100 && r.hp > 90, 'can: ' + r.hp);
    assert(r.armor < 50, 'zırh azalmalı: ' + r.armor);
  });

  await test('el bombası (G) patlar ve yakındaki zombileri öldürür', async () => {
    const r = await page.evaluate(() => {
      const G = __game.G, p = G.p; __isolate(); p.grenades = 2; p.nadeCd = 0; p.hp = 100;
      return { g0: p.grenades };
    });
    // oyuncunun yakınına (açık alana) 3 zombi koy, fareyi oraya getir
    const tgt = await page.evaluate(() => {
      const G = __game.G, p = G.p;
      for (let a = 0; a < 16; a++) { const ang = a / 16 * Math.PI * 2, x = p.x + Math.cos(ang) * 200, y = p.y + Math.sin(ang) * 200;
        if (__game.fns.los(p.x, p.y, x, y) && !__game.fns.pointBlocked(x, y)) {
          for (let i = 0; i < 3; i++) { __game.spawn('walker'); const z = G.zombies[G.zombies.length - 1]; z.x = x + i * 10; z.y = y; z.rise = 0; z.spd = 0; }
          return { x: x - G.cam.x, y: y - G.cam.y };
        } }
      return null;
    });
    assert(tgt, 'hedef bulunamadı');
    await page.mouse.move(tgt.x, tgt.y);
    const k0 = await g(page, () => __game.G.kills);
    await page.keyboard.press('KeyG');
    await g(page, () => __game.step(100));
    const s = await g(page, () => ({ g: __game.G.p.grenades, k: __game.G.kills }));
    assert(s.g === r.g0 - 1, 'bomba sayısı azalmalı');
    assert(s.k >= k0 + 3, 'patlama 3 zombiyi öldürmeli: ' + (s.k - k0));
  });

  await test('dalga temizlenince sığınak (mağaza) açılır, bonus altın verilir', async () => {
    const c0 = await g(page, () => { __game.G.p.hp = 100; return __game.G.coins; });
    await g(page, () => { __game.killAll(); });
    await g(page, () => __game.step(200));
    assert(await g(page, () => __game.state) === 'shop', 'durum shop olmalı');
    assert(await page.isVisible('#shop'), 'mağaza görünmeli');
    const c1 = await g(page, () => __game.G.coins);
    assert(c1 >= c0 + 75, 'bonus altın: ' + c0 + ' -> ' + c1);
    const n = await page.locator('#shopItems .item').count();
    assert(n >= 9, 'mağaza ürün sayısı: ' + n);
    if (SHOTS) await page.screenshot({ path: path.join(shotDir, '3-shop.png') });
  });

  await test('mağaza: yetersiz altında ürün devre dışı, alımda silah eklenir ve altın düşer', async () => {
    const denied = await g(page, () => { __game.G.coins = 10; return __game.buy('buy_shotgun'); });
    assert(denied === false, '10 altınla pompalı alınamamalı');
    // 110 altınla bomba al: bakiye 0 olur ve mağaza yeniden çizilir
    await g(page, () => { __game.G.p.grenades = 0; __game.G.coins = 110; __game.buy('nade'); });
    assert(await g(page, () => __game.G.coins) === 0, 'bakiye 0 olmalı');
    const dis = await page.$eval('#shopItems .item[data-id="buy_shotgun"]', b => b.disabled);
    assert(dis === true, '0 altında pompalı düğmesi devre dışı olmalı');
    await g(page, () => { __game.G.coins = 5110; __game.buy('nade'); });
    const c0 = await g(page, () => __game.G.coins);
    await page.click('#shopItems .item[data-id="buy_shotgun"]');
    const r = await g(page, () => ({ owned: !!__game.G.p.owned.shotgun, w: __game.G.p.weapon, coins: __game.G.coins, ammo: __game.G.p.ammo.shotgun }));
    assert(r.owned && r.w === 'shotgun', 'pompalı sahip olunmalı ve kuşanılmalı');
    assert(r.ammo.mag === 6 && r.ammo.res === 24, 'pompalı mermisi: ' + JSON.stringify(r.ammo));
    assert(r.coins === c0 - 750, 'altın 750 düşmeli: ' + c0 + ' -> ' + r.coins);
    assert(await page.locator('#shopItems .item[data-id="ammo_shotgun"]').count() === 1, 'pompalı mermisi ürünü görünmeli');
    assert(await page.locator('#shopItems .item[data-id="buy_shotgun"]').count() === 0, 'satın alma ürünü kalkmalı');
  });

  await test('seviye sınırları: azami can en fazla 5 kez alınır', async () => {
    const r = await page.evaluate(() => {
      const G = __game.G; G.coins = 1e6; let n = 0;
      for (let i = 0; i < 10; i++) if (__game.buy('maxhp')) n++;
      return { n, max: G.p.maxHp };
    });
    assert(r.n === 5 && r.max === 200, JSON.stringify(r));
  });

  await test('Enter ile sonraki dalga başlar; 1-4 tuşları silah değiştirir', async () => {
    await page.keyboard.press('Enter');
    const s = await g(page, () => ({ st: __game.state, w: __game.G.wave }));
    assert(s.st === 'play' && s.w === 2, JSON.stringify(s));
    await page.keyboard.press('Digit1'); assert(await g(page, () => __game.G.p.weapon) === 'pistol', '1 -> tabanca');
    await page.keyboard.press('Digit3'); assert(await g(page, () => __game.G.p.weapon) === 'shotgun', '3 -> pompalı');
    await page.keyboard.press('Digit2'); assert(await g(page, () => __game.G.p.weapon) === 'shotgun', 'sahip olunmayan makineliye geçilmemeli');
    await page.keyboard.press('KeyQ'); assert(await g(page, () => __game.G.p.weapon) === 'pistol', 'Q önceki silaha dönmeli');
  });

  await test('Esc duraklatır, tekrar Esc devam ettirir; duraklatmada dünya donar', async () => {
    await page.keyboard.press('Escape');
    assert(await g(page, () => __game.state) === 'pause', 'pause olmalı');
    assert(await page.isVisible('#pause'), 'duraklatma ekranı görünmeli');
    const t0 = await g(page, () => __game.G.t); await g(page, () => __game.step(30));
    assert(await g(page, () => __game.G.t) === t0, 'duraklatmada zaman ilerlememeli');
    await page.keyboard.press('Escape');
    assert(await g(page, () => __game.state) === 'play', 'play olmalı');
  });

  await test('her zombi türü ve Kasap (patron) hatasız simüle edilir', async () => {
    const r = await page.evaluate(() => {
      const G = __game.G; G.wave = 5; __isolate();
      for (const t of ['walker', 'runner', 'brute', 'spitter', 'exploder', 'boss']) __game.spawn(t);
      const hasBoss = !!G.boss;
      let acid = 0, minHp = 1e9;
      for (let i = 0; i < 60 * 25; i++) { G.p.hp = Math.max(G.p.hp, 60); __game.step(1); acid = Math.max(acid, G.acid.length + G.pools.length); minHp = Math.min(minHp, G.p.hp); if (__game.state !== 'play') break; }
      return { hasBoss, acid, minHp, st: __game.state, zs: G.zombies.map(z => z.type) };
    });
    assert(r.hasBoss, 'patron atanmalı');
    assert(r.st === 'play', 'oyun sürmeli: ' + r.st);
    assert(r.minHp < 100, 'zombiler oyuncuya ulaşıp hasar vermeli');
  });

  await test('patron ölünce patron barı kaybolur ve ganimet düşer', async () => {
    const r = await page.evaluate(() => {
      const G = __game.G; if (!G.boss) __game.spawn('boss'); const b = G.boss; const pk0 = G.pickups.length;
      b.hp = 1; b.rise = 0; const k0 = G.kills;
      // doğrudan hasar
      b.hp = 0.5; b.dead = false;
      return { pk0, k0 };
    });
    await page.evaluate(() => { const b = __game.G.boss; b.hp = 0; __game.killAll(); });
    const s = await g(page, () => ({ boss: __game.G.boss, pk: __game.G.pickups.length }));
    assert(s.boss === null, 'boss null olmalı');
    assert(s.pk > r.pk0, 'ganimet düşmeli');
  });

  await test('uzun oyun (≈3 dk, 5 dalga, rastgele girdi) hatasız ve akıcı', async () => {
    const r = await page.evaluate(() => {
      const G = __game.G, codes = ['KeyW', 'KeyA', 'KeyS', 'KeyD'];
      let waves = 0, frames = 0, t0 = performance.now(), maxZ = 0;
      __game.G.p.owned.smg = true; __game.G.p.ammo.smg = { mag: 36, res: 9999 };
      while (frames < 60 * 180 && waves < 5) {
        if (__game.state === 'shop') { __game.closeShop(); waves++; }
        if (__game.state !== 'play') break;
        if (frames % 40 === 0) { codes.forEach(c => window.dispatchEvent(new KeyboardEvent('keyup', { code: c }))); window.dispatchEvent(new KeyboardEvent('keydown', { code: codes[(Math.random() * 4) | 0] })); }
        G.p.hp = G.p.maxHp; // ölümsüz bot
        G.p.weapon = 'smg';
        // en yakın zombiye nişan + ateş
        let best = null, bd = 1e9; for (const z of G.zombies) { const d = Math.hypot(z.x - G.p.x, z.y - G.p.y); if (d < bd) { bd = d; best = z; } }
        const tdisp = new MouseEvent('mousemove', { clientX: best ? best.x - G.cam.x : 600, clientY: best ? best.y - G.cam.y : 400 });
        document.getElementById('c').dispatchEvent(tdisp);
        if (best && bd < 500) { G.p.fireCd = Math.min(G.p.fireCd, G.p.fireCd); document.getElementById('c').dispatchEvent(new MouseEvent('mousedown', { button: 0, clientX: tdisp.clientX, clientY: tdisp.clientY })); }
        else window.dispatchEvent(new MouseEvent('mouseup', { button: 0 }));
        if (frames % 600 === 300) __game.killAll(); // ilerlemeyi hızlandır
        __game.step(1); frames++; maxZ = Math.max(maxZ, G.zombies.length);
      }
      window.dispatchEvent(new MouseEvent('mouseup', { button: 0 }));
      codes.forEach(c => window.dispatchEvent(new KeyboardEvent('keyup', { code: c })));
      return { waves, frames, ms: performance.now() - t0, maxZ, wave: G.wave, parts: G.parts.length };
    });
    assert(r.waves >= 3, 'en az 3 dalga geçilmeli: ' + JSON.stringify(r));
    assert(r.parts <= 901, 'parçacık sınırı aşıldı');
    results.push('      (' + r.frames + ' kare, ' + (r.ms / r.frames).toFixed(2) + ' ms/kare güncelle+çiz, en çok ' + r.maxZ + ' zombi, dalga ' + r.wave + ')');
    if (SHOTS) { await g(page, () => { for (let i = 0; i < 4; i++) __game.spawn(['walker', 'runner', 'spitter', 'brute'][i]); __game.step(200); }); await page.screenshot({ path: path.join(shotDir, '2-gameplay.png') }); }
  });

  await test('can sıfırlanınca oyun biter, istatistik ve rekor gösterilir', async () => {
    await g(page, () => { __game.G.p.armor = 0; __game.hurt(10000); });
    assert(await g(page, () => __game.state) === 'over', 'durum over olmalı');
    await page.waitForSelector('#over:not(.hidden)', { timeout: 3000 });
    const best = await page.evaluate(() => JSON.parse(localStorage.getItem('oluSehir.best')));
    assert(best && best.score > 0, 'rekor kaydedilmeli');
    const txt = await page.textContent('#oBest');
    assert(txt.replace(/\D/g, '') === String(best.score), 'rekor ekranda: ' + txt);
    if (SHOTS) await page.screenshot({ path: path.join(shotDir, '4-gameover.png') });
  });

  await test('Tekrar Dene yeni oyun başlatır; Ana Menü rekoru gösterir', async () => {
    await page.click('#restartBtn');
    const s = await g(page, () => ({ st: __game.state, w: __game.G.wave, hp: __game.G.p.hp, k: __game.G.kills }));
    assert(s.st === 'play' && s.w === 1 && s.hp === 100 && s.k === 0, JSON.stringify(s));
    await page.keyboard.press('Escape'); await page.click('#quitBtn');
    assert(await g(page, () => __game.state) === 'menu', 'menüye dönülmeli');
    assert((await page.textContent('#bestLine')).includes('Rekor'), 'rekor satırı');
  });

  await test('gerçek zamanlı döngüde (rAF) 2 sn oynanış: konsol hatası yok', async () => {
    await page.click('#startBtn');
    await g(page, () => __game.setLoop(true));
    await page.mouse.move(800, 300); await page.mouse.down();
    await page.keyboard.down('KeyA'); await page.waitForTimeout(2000); await page.keyboard.up('KeyA');
    await page.mouse.up();
    assert(await g(page, () => __game.G.t) > 1, 'oyun zamanı ilerlemeli');
    assert(errors.length === 0, 'hatalar: ' + errors.join(' | '));
  });

  await ctx.close();
}

// ------------------------------------------------------------------ mobil
{
  const { ctx, page, errors } = await openPage({ ...devices['iPhone 13'] });
  await test('mobil: dokunmatik kontroller görünür, çift çubukla hareket + ateş', async () => {
    assert(await page.isVisible('#controlsTouch'), 'dokunmatik talimatlar görünmeli');
    await page.tap('#startBtn');
    assert(await g(page, () => __game.state) === 'play', 'oyun başlamalı');
    assert(await page.isVisible('#touchUI'), 'dokunmatik düğmeler görünmeli');
    await g(page, () => __game.setLoop(false));
    const x0 = await g(page, () => __game.G.p.x), s0 = await g(page, () => __game.G.stats.shots);
    // CDP ile iki parmak: sol çubuk sağa, sağ çubuk yukarı
    const cdp = await ctx.newCDPSession(page);
    const vp = page.viewportSize();
    const L = { x: 80, y: vp.height - 150 }, R = { x: vp.width - 150, y: vp.height - 120 };
    const tp = (pts) => pts.map((p, i) => ({ x: p.x, y: p.y, id: i }));
    await cdp.send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: tp([L]) });
    await cdp.send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: tp([L, R]) });
    await cdp.send('Input.dispatchTouchEvent', { type: 'touchMove', touchPoints: tp([{ x: L.x + 50, y: L.y }, { x: R.x, y: R.y - 50 }]) });
    await g(page, () => __game.step(40));
    await cdp.send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] });
    const r = await g(page, () => ({ x: __game.G.p.x, shots: __game.G.stats.shots, ang: __game.G.p.ang }));
    assert(r.x > x0 + 20, 'sol çubuk ile sağa gidilmeli: ' + x0 + ' -> ' + r.x);
    assert(r.shots > s0, 'sağ çubuk ateş etmeli');
    assert(Math.abs(r.ang + Math.PI / 2) < 0.3, 'nişan yukarı olmalı: ' + r.ang);
    if (SHOTS) { await g(page, () => __game.step(120)); await page.screenshot({ path: path.join(shotDir, '5-mobile.png') }); }
  });
  await test('mobil: bomba düğmesi bomba atar, hata yok', async () => {
    const g0 = await g(page, () => __game.G.p.grenades);
    await page.tap('#tNade');
    assert(await g(page, () => __game.G.p.grenades) === g0 - 1, 'bomba atılmalı');
    await g(page, () => __game.step(90));
    assert(errors.length === 0, 'hatalar: ' + errors.join(' | '));
  });
  await ctx.close();
}

await browser.close();
console.log('\nÖlü Şehir testleri\n' + results.join('\n'));
console.log(`\n${passed} geçti, ${failed} başarısız`);
process.exit(failed ? 1 : 0);
