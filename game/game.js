/* ÖLÜ HAT — Son Barikat. Özgün 3D zombi savunma oyunu. */
(() => {
'use strict';
const $ = id => document.getElementById(id);
const rand = (a, b) => a + Math.random() * (b - a);
const pick = a => a[Math.floor(Math.random() * a.length)];
const clamp = (v, a, b) => v < a ? a : v > b ? b : v;
const lerp = (a, b, t) => a + (b - a) * t;

const isMobile = /Android|iPhone|iPad|Mobile/i.test(navigator.userAgent);
const DPR = Math.min(window.devicePixelRatio || 1, isMobile ? 1.3 : 1.5);

/* ================= RENDERER ================= */
const canvas = $('c');
const renderer = new THREE.WebGLRenderer({ canvas, antialias: !isMobile, powerPreference: 'high-performance' });
renderer.setPixelRatio(DPR);
renderer.setSize(innerWidth, innerHeight);
renderer.outputColorSpace = THREE.SRGBColorSpace;
renderer.toneMapping = THREE.ACESFilmicToneMapping;
renderer.toneMappingExposure = 1.45;
renderer.shadowMap.enabled = true;
renderer.shadowMap.type = THREE.PCFSoftShadowMap;

const scene = new THREE.Scene();
const FOG = 0x10161d;
scene.background = new THREE.Color(FOG);
scene.fog = new THREE.FogExp2(FOG, 0.026);

const camera = new THREE.PerspectiveCamera(66, innerWidth / innerHeight, 0.05, 220);
const CAM_BASE = new THREE.Vector3(0, 2.05, 1.5);
camera.position.copy(CAM_BASE);
camera.rotation.order = 'YXZ';
scene.add(camera);

addEventListener('resize', () => {
  renderer.setSize(innerWidth, innerHeight);
  camera.aspect = innerWidth / innerHeight;
  camera.updateProjectionMatrix();
});

/* ================= PROCEDURAL TEXTURES ================= */
const maxAniso = Math.min(4, renderer.capabilities.getMaxAnisotropy());
function mkCanvas(w, h) { const c = document.createElement('canvas'); c.width = w; c.height = h; return c; }
function tex(c, rep, srgb = true) {
  const t = new THREE.CanvasTexture(c);
  if (srgb) t.colorSpace = THREE.SRGBColorSpace;
  t.wrapS = t.wrapT = THREE.RepeatWrapping;
  if (rep) t.repeat.set(rep[0], rep[1]);
  t.anisotropy = maxAniso;
  return t;
}
function speckle(g, w, h, n, colors, smax) {
  for (let i = 0; i < n; i++) {
    g.fillStyle = pick(colors);
    const s = Math.random() * smax + 0.5;
    g.fillRect(Math.random() * w, Math.random() * h, s, s);
  }
}
function blot(g, x, y, r, color) {
  const gr = g.createRadialGradient(x, y, 0, x, y, r);
  gr.addColorStop(0, color); gr.addColorStop(1, 'rgba(0,0,0,0)');
  g.fillStyle = gr; g.beginPath(); g.arc(x, y, r, 0, 7); g.fill();
}
function splatter(g, x, y, r, col) {
  g.fillStyle = col;
  g.beginPath(); g.arc(x, y, r * 0.55, 0, 7); g.fill();
  for (let i = 0; i < 14; i++) {
    const a = Math.random() * 6.28, d = r * rand(0.3, 1);
    g.beginPath(); g.arc(x + Math.cos(a) * d, y + Math.sin(a) * d, r * rand(0.08, 0.3), 0, 7); g.fill();
  }
  for (let i = 0; i < 18; i++) {
    const a = Math.random() * 6.28, d = r * rand(1, 1.8);
    g.beginPath(); g.arc(x + Math.cos(a) * d, y + Math.sin(a) * d, r * rand(0.02, 0.08), 0, 7); g.fill();
  }
}

const asphaltC = (() => {
  const c = mkCanvas(512, 512), g = c.getContext('2d');
  g.fillStyle = '#2b2c2f'; g.fillRect(0, 0, 512, 512);
  speckle(g, 512, 512, 16000, ['rgba(255,255,255,0.07)', 'rgba(0,0,0,0.3)', 'rgba(130,130,140,0.09)'], 2.5);
  for (let i = 0; i < 16; i++) blot(g, rand(0, 512), rand(0, 512), rand(20, 90), 'rgba(0,0,0,0.35)');
  for (let i = 0; i < 6; i++) blot(g, rand(0, 512), rand(0, 512), rand(30, 70), 'rgba(80,90,110,0.12)');
  g.strokeStyle = 'rgba(5,5,5,0.85)';
  for (let i = 0; i < 12; i++) {
    g.lineWidth = rand(0.6, 2); g.beginPath();
    let x = rand(0, 512), y = rand(0, 512); g.moveTo(x, y);
    for (let j = 0; j < 14; j++) { x += rand(-20, 20); y += rand(-20, 20); g.lineTo(x, y); }
    g.stroke();
  }
  return c;
})();

const concreteC = (() => {
  const c = mkCanvas(256, 256), g = c.getContext('2d');
  g.fillStyle = '#55555a'; g.fillRect(0, 0, 256, 256);
  speckle(g, 256, 256, 6000, ['rgba(255,255,255,0.06)', 'rgba(0,0,0,0.2)'], 2);
  for (let i = 0; i < 8; i++) blot(g, rand(0, 256), rand(0, 256), rand(15, 50), 'rgba(0,0,0,0.25)');
  g.strokeStyle = 'rgba(20,20,20,0.8)'; g.lineWidth = 2;
  g.strokeRect(1, 1, 254, 254); g.beginPath(); g.moveTo(128, 0); g.lineTo(128, 256); g.stroke();
  return c;
})();

function brickPaint(g, w, h, hueBase) {
  g.fillStyle = '#2e2925'; g.fillRect(0, 0, w, h);
  const bw = 48, bh = 18;
  for (let row = 0; row * bh < h; row++) {
    const off = (row % 2) * bw / 2;
    for (let x = -bw; x < w + bw; x += bw) {
      const l = rand(16, 30), s = rand(25, 45), hu = hueBase + rand(-6, 6);
      g.fillStyle = `hsl(${hu},${s}%,${l}%)`;
      g.fillRect(x + off + 1.5, row * bh + 1.5, bw - 3, bh - 3);
    }
  }
  speckle(g, w, h, 5000, ['rgba(0,0,0,0.25)', 'rgba(255,255,255,0.05)'], 2);
  const gr = g.createLinearGradient(0, 0, 0, h);
  gr.addColorStop(0, 'rgba(0,0,0,0.1)'); gr.addColorStop(1, 'rgba(0,0,0,0.55)');
  g.fillStyle = gr; g.fillRect(0, 0, w, h);
  for (let i = 0; i < 10; i++) {
    const x = rand(0, w); g.fillStyle = 'rgba(0,0,0,0.18)';
    g.fillRect(x, rand(0, h * 0.5), rand(3, 10), rand(40, h));
  }
}
const brickC = (() => { const c = mkCanvas(512, 512); brickPaint(c.getContext('2d'), 512, 512, 12); return c; })();

function facade(hue, litChance) {
  const c = mkCanvas(512, 512), g = c.getContext('2d');
  const e = mkCanvas(512, 512), ge = e.getContext('2d');
  brickPaint(g, 512, 512, hue);
  ge.fillStyle = '#000'; ge.fillRect(0, 0, 512, 512);
  for (let r = 0; r < 2; r++) for (let col = 0; col < 2; col++) {
    const x = 70 + col * 256, y = 50 + r * 256, ww = 116, hh = 150;
    g.fillStyle = '#1b1814'; g.fillRect(x - 10, y - 10, ww + 20, hh + 24);
    const roll = Math.random();
    if (roll < litChance) {
      const warm = Math.random() < 0.7;
      const col1 = warm ? 'rgba(255,170,80,1)' : 'rgba(140,190,255,1)';
      g.fillStyle = warm ? '#7a5228' : '#3a4d66'; g.fillRect(x, y, ww, hh);
      ge.fillStyle = col1; ge.fillRect(x, y, ww, hh);
      ge.fillStyle = 'rgba(0,0,0,0.55)'; ge.fillRect(x, y, ww, hh * rand(0.2, 0.6));
      ge.fillStyle = '#000'; ge.fillRect(x + ww / 2 - 3, y, 6, hh); ge.fillRect(x, y + hh / 2 - 3, ww, 6);
    } else if (roll < 0.75) {
      g.fillStyle = '#0c0f13'; g.fillRect(x, y, ww, hh);
      g.fillStyle = 'rgba(120,140,170,0.15)';
      g.beginPath(); g.moveTo(x, y); g.lineTo(x + ww * 0.6, y); g.lineTo(x, y + hh * 0.5); g.fill();
    } else {
      g.fillStyle = '#4a3220'; g.fillRect(x, y, ww, hh);
      for (let k = 0; k < 4; k++) { g.fillStyle = `hsl(25,40%,${rand(15, 28)}%)`; g.save(); g.translate(x + ww / 2, y + 20 + k * 36); g.rotate(rand(-0.25, 0.25)); g.fillRect(-ww * 0.65, -9, ww * 1.3, 18); g.restore(); }
    }
    g.fillStyle = '#3a3a3a'; g.fillRect(x - 14, y + hh + 10, ww + 28, 8);
    g.fillStyle = 'rgba(0,0,0,0.25)'; g.fillRect(x - 6, y + hh + 18, ww + 12, rand(20, 70));
  }
  return { map: tex(c), emi: tex(e) };
}

const woodC = (() => {
  const c = mkCanvas(256, 64), g = c.getContext('2d');
  g.fillStyle = '#5b3d22'; g.fillRect(0, 0, 256, 64);
  for (let i = 0; i < 40; i++) {
    g.strokeStyle = `rgba(${pick([30, 40, 90])},${pick([18, 25, 60])},10,${rand(0.2, 0.5)})`;
    g.lineWidth = rand(0.5, 2); g.beginPath();
    const y = rand(0, 64); g.moveTo(0, y);
    for (let x = 0; x <= 256; x += 32) g.lineTo(x, y + rand(-2, 2));
    g.stroke();
  }
  speckle(g, 256, 64, 800, ['rgba(0,0,0,0.3)'], 1.5);
  g.fillStyle = '#222'; [[10, 14], [10, 48], [244, 16], [246, 46]].forEach(([x, y]) => { g.beginPath(); g.arc(x, y, 2.5, 0, 7); g.fill(); });
  const gr = g.createLinearGradient(0, 0, 0, 64); gr.addColorStop(0, 'rgba(0,0,0,0.3)'); gr.addColorStop(0.5, 'rgba(0,0,0,0)'); gr.addColorStop(1, 'rgba(0,0,0,0.35)');
  g.fillStyle = gr; g.fillRect(0, 0, 256, 64);
  return c;
})();

const burlapC = (() => {
  const c = mkCanvas(128, 128), g = c.getContext('2d');
  g.fillStyle = '#6e5f45'; g.fillRect(0, 0, 128, 128);
  for (let i = 0; i < 128; i += 3) { g.fillStyle = 'rgba(0,0,0,0.15)'; g.fillRect(i, 0, 1, 128); g.fillRect(0, i, 128, 1); }
  speckle(g, 128, 128, 1500, ['rgba(0,0,0,0.25)', 'rgba(255,255,255,0.05)'], 2);
  return c;
})();

const rustC = (() => {
  const c = mkCanvas(256, 256), g = c.getContext('2d');
  g.fillStyle = '#4a3a30'; g.fillRect(0, 0, 256, 256);
  for (let i = 0; i < 40; i++) blot(g, rand(0, 256), rand(0, 256), rand(10, 50), pick(['rgba(120,50,20,0.5)', 'rgba(30,25,22,0.6)', 'rgba(90,80,70,0.4)']));
  speckle(g, 256, 256, 3000, ['rgba(0,0,0,0.3)', 'rgba(160,80,30,0.2)'], 2);
  return c;
})();

const skinC = (() => {
  const c = mkCanvas(256, 256), g = c.getContext('2d');
  g.fillStyle = '#a7ad96'; g.fillRect(0, 0, 256, 256);
  for (let i = 0; i < 40; i++) blot(g, rand(0, 256), rand(0, 256), rand(8, 40), pick(['rgba(80,100,60,0.35)', 'rgba(90,60,90,0.3)', 'rgba(60,50,40,0.35)']));
  g.strokeStyle = 'rgba(60,40,70,0.4)';
  for (let i = 0; i < 18; i++) { g.lineWidth = rand(0.5, 1.5); g.beginPath(); let x = rand(0, 256), y = rand(0, 256); g.moveTo(x, y); for (let j = 0; j < 6; j++) { x += rand(-12, 12); y += rand(-12, 12); g.lineTo(x, y); } g.stroke(); }
  for (let i = 0; i < 5; i++) splatter(g, rand(0, 256), rand(0, 256), rand(6, 16), 'rgba(90,5,5,0.85)');
  speckle(g, 256, 256, 2500, ['rgba(0,0,0,0.15)'], 2);
  return c;
})();

const clothC = (() => {
  const c = mkCanvas(256, 256), g = c.getContext('2d');
  g.fillStyle = '#c8c8c8'; g.fillRect(0, 0, 256, 256);
  for (let i = 0; i < 256; i += 2) { g.fillStyle = 'rgba(0,0,0,0.06)'; g.fillRect(0, i, 256, 1); }
  for (let i = 0; i < 25; i++) blot(g, rand(0, 256), rand(0, 256), rand(10, 50), 'rgba(40,30,20,0.4)');
  for (let i = 0; i < 6; i++) splatter(g, rand(0, 256), rand(0, 256), rand(8, 22), 'rgba(100,0,0,0.9)');
  g.fillStyle = '#111';
  for (let i = 0; i < 5; i++) { g.beginPath(); g.ellipse(rand(0, 256), rand(0, 256), rand(4, 14), rand(2, 6), rand(0, 3), 0, 7); g.fill(); }
  return c;
})();

const bloodDecalC = (() => {
  const c = mkCanvas(256, 256), g = c.getContext('2d');
  splatter(g, 128, 128, 55, 'rgba(70,0,0,0.95)');
  blot(g, 128, 128, 60, 'rgba(40,0,0,0.6)');
  return c;
})();
const scorchC = (() => {
  const c = mkCanvas(256, 256), g = c.getContext('2d');
  blot(g, 128, 128, 120, 'rgba(0,0,0,0.9)');
  splatter(g, 128, 128, 50, 'rgba(10,8,6,0.8)');
  return c;
})();
function radialTex(stops, size = 128) {
  const c = mkCanvas(size, size), g = c.getContext('2d');
  const gr = g.createRadialGradient(size / 2, size / 2, 0, size / 2, size / 2, size / 2);
  stops.forEach(([o, col]) => gr.addColorStop(o, col));
  g.fillStyle = gr; g.fillRect(0, 0, size, size);
  const t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace; return t;
}
const fireTex = radialTex([[0, 'rgba(255,250,220,1)'], [0.25, 'rgba(255,190,60,0.95)'], [0.55, 'rgba(230,80,10,0.55)'], [1, 'rgba(120,20,0,0)']]);
const smokeTex = radialTex([[0, 'rgba(70,70,70,0.7)'], [0.6, 'rgba(40,40,40,0.35)'], [1, 'rgba(20,20,20,0)']]);
const bloodMistTex = radialTex([[0, 'rgba(140,0,0,0.95)'], [0.5, 'rgba(100,0,0,0.6)'], [1, 'rgba(60,0,0,0)']]);
const glowTex = radialTex([[0, 'rgba(255,255,255,1)'], [0.3, 'rgba(255,255,255,0.4)'], [1, 'rgba(255,255,255,0)']]);
const flashTex = (() => {
  const c = mkCanvas(128, 128), g = c.getContext('2d');
  g.translate(64, 64);
  for (let i = 0; i < 7; i++) {
    g.rotate(Math.PI * 2 / 7 + rand(-0.2, 0.2));
    const gr = g.createLinearGradient(0, 0, 0, -60); gr.addColorStop(0, 'rgba(255,240,180,1)'); gr.addColorStop(1, 'rgba(255,120,20,0)');
    g.fillStyle = gr; g.beginPath(); g.moveTo(-7, 0); g.lineTo(0, -rand(40, 62)); g.lineTo(7, 0); g.fill();
  }
  const gr = g.createRadialGradient(0, 0, 0, 0, 0, 30); gr.addColorStop(0, 'rgba(255,255,230,1)'); gr.addColorStop(1, 'rgba(255,160,40,0)');
  g.fillStyle = gr; g.beginPath(); g.arc(0, 0, 30, 0, 7); g.fill();
  const t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace; return t;
})();

/* ================= MATERIALS ================= */
const std = (o) => new THREE.MeshStandardMaterial(o);
const asphaltMap = tex(asphaltC, [3, 32]);
const MAT = {
  asphalt: std({ map: asphaltMap, bumpMap: tex(asphaltC, [3, 32], false), bumpScale: 1.5, roughness: 0.62, metalness: 0.05 }),
  concrete: std({ map: tex(concreteC, [1, 50]), roughness: 0.9 }),
  curb: std({ color: 0x777777, roughness: 0.9 }),
  brick: std({ map: tex(brickC, [2, 2]), roughness: 0.95 }),
  wood: std({ map: tex(woodC, [1, 1]), roughness: 0.85 }),
  woodDark: std({ map: tex(woodC, [1, 1]), color: 0x8a7a6a, roughness: 0.9 }),
  burlap: std({ map: tex(burlapC, [2, 1]), roughness: 1 }),
  rust: std({ map: tex(rustC, [1, 1]), roughness: 0.8, metalness: 0.4 }),
  metal: std({ color: 0x2a2b2e, roughness: 0.45, metalness: 0.7 }),
  wire: std({ color: 0x555555, roughness: 0.4, metalness: 0.8 }),
  carPaint: [0x3a1d18, 0x1e2a35, 0x2f3329, 0x403a30].map(c => std({ color: c, map: tex(rustC, [1, 1]), roughness: 0.55, metalness: 0.5 })),
  glassDark: std({ color: 0x0a0d10, roughness: 0.1, metalness: 0.9 }),
  tire: std({ color: 0x111111, roughness: 0.95 }),
  lampHead: new THREE.MeshBasicMaterial({ color: 0xdfe8ff }),
  line: std({ color: 0xa08a3a, roughness: 0.8, map: tex(asphaltC, [1, 1]) }),
  trash: std({ color: 0x101012, roughness: 0.35, metalness: 0.1 }),
  gun: std({ color: 0x45474c, roughness: 0.35, metalness: 0.55 }),
  gunLight: std({ color: 0x6a6d72, roughness: 0.4, metalness: 0.5 }),
  gunWood: std({ color: 0x5a3820, map: tex(woodC, [1, 1]), roughness: 0.6 }),
  sleeve: std({ color: 0x2f3a26, map: tex(clothC, [1, 1]), roughness: 1 }),
  glove: std({ color: 0x1a1a1a, roughness: 0.8 }),
  skinHand: std({ color: 0xc89a7a, roughness: 0.7 }),
};
const skinMap = tex(skinC, [1, 1]);
function faceTex(variant) {
  const c = mkCanvas(256, 128), g = c.getContext('2d');
  g.drawImage(skinC, 0, 0, 256, 128);
  const cx = 64; // sphere +z faces u = 0.25
  // eye sockets
  for (const dx of [-13, 13]) { blot(g, cx + dx, 58, 13, 'rgba(20,5,5,0.95)'); blot(g, cx + dx, 58, 7, 'rgba(0,0,0,1)'); }
  // brow / nose
  g.fillStyle = 'rgba(40,30,25,0.6)'; g.fillRect(cx - 22, 46, 44, 4);
  g.fillStyle = 'rgba(30,10,10,0.8)'; g.beginPath(); g.moveTo(cx - 3, 66); g.lineTo(cx + 3, 66); g.lineTo(cx, 72); g.fill();
  // mouth
  g.fillStyle = '#1a0303'; g.beginPath(); g.ellipse(cx, 84, 15 + variant * 2, 6 + variant * 2, 0, 0, 7); g.fill();
  g.fillStyle = '#c9b98a';
  for (let i = -12; i <= 12; i += 4) { g.fillRect(cx + i - 1, 80 - variant, 2.5, 4); g.fillRect(cx + i, 86 + variant, 2.5, 3); }
  splatter(g, cx + rand(-8, 8), 96, 10, 'rgba(110,0,0,0.9)');
  g.fillStyle = 'rgba(110,0,0,0.85)'; for (let i = 0; i < 5; i++) g.fillRect(cx + rand(-12, 12), 88, 2, rand(10, 30));
  // scalp hair
  g.fillStyle = 'rgba(20,15,10,0.85)';
  for (let i = 0; i < 260; i++) if (Math.random() < 0.7 - variant * 0.2) g.fillRect(rand(0, 256), rand(0, 34), 1.5, rand(3, 9));
  return tex(c, [1, 1]);
}
const FACES = [0, 1, 2].map(faceTex);
const HEAD_CACHE = {};
const clothMap = tex(clothC, [1, 1]);
const SKIN = [0xc8cdb5, 0xb5b89e, 0xd0c0b0, 0x9fae94].map(c => std({ color: c, map: skinMap, roughness: 0.7 }));
const BOSS_SKIN = std({ color: 0xc09090, map: skinMap, roughness: 0.6 });
const BLOAT_SKIN = std({ color: 0xa8c080, map: skinMap, roughness: 0.4 });
const CLOTH = [0x6a7a8a, 0x8a3a2a, 0x3a4a3a, 0xa08a60, 0x4a4a5a, 0xc0c0c0, 0x5a3a5a, 0x2a3a6a].map(c => std({ color: c, map: clothMap, roughness: 0.95 }));
const PANTS = [0x2a2a35, 0x3a3025, 0x1f2a3a, 0x2a2a2a].map(c => std({ color: c, map: clothMap, roughness: 1 }));
const ARMOR = std({ color: 0x2b2f2a, map: tex(rustC, [1, 1]), roughness: 0.5, metalness: 0.6 });
const EYE = new THREE.MeshBasicMaterial({ color: 0xff2a10, fog: false });
const EYE_BOSS = new THREE.MeshBasicMaterial({ color: 0xffd000, fog: false });
const GORE = std({ color: 0x5a0505, roughness: 0.3 });

/* ================= LIGHTING ================= */
const hemi = new THREE.HemisphereLight(0x5a6e8c, 0x2a2018, 1.0);
scene.add(hemi);
const moon = new THREE.DirectionalLight(0x9db4ff, 1.15);
moon.position.set(-10, 26, -4);
moon.target.position.set(0, 0, -16);
moon.castShadow = true;
moon.shadow.mapSize.set(isMobile ? 1024 : 2048, isMobile ? 1024 : 2048);
Object.assign(moon.shadow.camera, { left: -16, right: 16, top: 26, bottom: -26, near: 1, far: 70 });
moon.shadow.bias = -0.0008;
moon.shadow.normalBias = 0.03;
scene.add(moon, moon.target);

function pointLight(color, intensity, dist, x, y, z) {
  const l = new THREE.PointLight(color, intensity, dist, 2);
  l.position.set(x, y, z); scene.add(l); return l;
}
const fireLights = [pointLight(0xff7a2a, 22, 18, -7.6, 1.7, -5.5), pointLight(0xff7a2a, 22, 18, 7.6, 1.7, -5.5)];
const lanternLight = pointLight(0xffc27a, 6, 7, -2.6, 1.25, 0.25);
const lampLight = pointLight(0xc8dcff, 45, 22, -6.4, 5.6, -22);
const muzzleLight = new THREE.PointLight(0xffb050, 0, 14, 2);
camera.add(muzzleLight);
const boomLight = pointLight(0xff8a30, 0, 30, 0, 2, -20);

/* ================= WORLD ================= */
const solids = [];
function mesh(geo, mat, x, y, z, cast = true, recv = true, parent = scene) {
  const m = new THREE.Mesh(geo, mat);
  m.position.set(x, y, z); m.castShadow = cast; m.receiveShadow = recv;
  parent.add(m); return m;
}
function box(w, h, d, mat, x, y, z, cast = true, recv = true) { return mesh(new THREE.BoxGeometry(w, h, d), mat, x, y, z, cast, recv); }

// road & sidewalks
const road = mesh(new THREE.PlaneGeometry(14, 150), MAT.asphalt, 0, 0, -60, false, true);
road.rotation.x = -Math.PI / 2; solids.push(road);
for (const s of [-1, 1]) {
  solids.push(box(3.2, 0.16, 150, MAT.concrete, s * 8.6, 0.08, -60, false, true));
  box(0.2, 0.18, 150, MAT.curb, s * 7.05, 0.09, -60, false, true);
}
const lineGeo = new THREE.PlaneGeometry(0.15, 2.2);
for (let z = -2; z > -130; z -= 5) { const l = mesh(lineGeo, MAT.line, 0, 0.005, z, false, true); l.rotation.x = -Math.PI / 2; }

// buildings
const facades = [facade(12, 0.25), facade(25, 0.15), facade(5, 0.3), facade(35, 0.2)];
for (const side of [-1, 1]) {
  let z = 10;
  while (z > -135) {
    const len = rand(10, 18), h = rand(9, 22), d = 8;
    const f = pick(facades);
    const fm = f.map.clone(); fm.needsUpdate = true; fm.repeat.set(len / 6, h / 6);
    const fe = f.emi.clone(); fe.needsUpdate = true; fe.repeat.set(len / 6, h / 6);
    const front = std({ map: fm, emissiveMap: fe, emissive: 0xffffff, emissiveIntensity: 0.9, roughness: 0.92 });
    const plain = MAT.brick;
    const mats = side < 0 ? [plain, plain, plain, plain, plain, plain] : [plain, plain, plain, plain, plain, plain];
    // BoxGeometry rotated so its +z face looks to the street
    const b = mesh(new THREE.BoxGeometry(len, h, d), mats, side * (10.2 + d / 2), h / 2, z - len / 2, true, true);
    b.rotation.y = side < 0 ? Math.PI / 2 : -Math.PI / 2;
    b.material = [plain, plain, plain, plain, front, plain];
    solids.push(b);
    // roof ledge
    box(0.6, 0.5, len, MAT.concrete, side * 10.4, h + 0.25, z - len / 2, false, false);
    z -= len + (Math.random() < 0.3 ? rand(2.5, 4) : 0);
  }
}
box(30, 20, 2, MAT.brick, 0, 10, 12, false, true);
box(30, 26, 4, MAT.brick, 0, 13, -138, false, false);

// barricade
const barricade = new THREE.Group(); scene.add(barricade);
const planks = [];
{
  const bagGeo = new THREE.SphereGeometry(1, 10, 6);
  const bags = new THREE.InstancedMesh(bagGeo, MAT.burlap, 80);
  bags.castShadow = bags.receiveShadow = true;
  const m4 = new THREE.Matrix4(), q = new THREE.Quaternion(), e = new THREE.Euler();
  let i = 0;
  for (let row = 0; row < 3; row++) {
    for (let x = -6.9 + (row % 2) * 0.28; x <= 6.9 && i < 80; x += 0.56) {
      e.set(0, rand(-0.15, 0.15), rand(-0.05, 0.05)); q.setFromEuler(e);
      m4.compose(new THREE.Vector3(x, 0.14 + row * 0.24, -0.15 + rand(-0.03, 0.03)), q, new THREE.Vector3(0.3, 0.14, 0.22));
      bags.setMatrixAt(i++, m4);
    }
  }
  bags.count = i; barricade.add(bags);
  for (const x of [-6.6, -3.3, 0, 3.3, 6.6]) {
    const p = mesh(new THREE.BoxGeometry(0.16, 1.35, 0.16), MAT.woodDark, x, 0.67, -0.3, true, true, barricade);
    p.rotation.z = rand(-0.06, 0.06);
  }
  const plankGeo = new THREE.BoxGeometry(3.6, 0.26, 0.06);
  for (let row = 0; row < 3; row++) for (let k = 0; k < 4; k++) {
    const p = mesh(plankGeo, MAT.wood, -5 + k * 3.33 + rand(-0.2, 0.2), 0.72 + row * 0.24 + rand(-0.04, 0.04), -0.42, true, true, barricade);
    p.rotation.z = rand(-0.12, 0.12);
    planks.push(p);
  }
  // metal sheets
  for (const x of [-4.2, 1.6, 5.2]) {
    const s = mesh(new THREE.BoxGeometry(1.6, 0.8, 0.03), MAT.rust, x, 0.85, -0.48, true, true, barricade);
    s.rotation.z = rand(-0.2, 0.2); planks.push(s);
  }
  // barbed wire coil
  const pts = [];
  for (let t = 0; t <= 1; t += 0.002) { const a = t * Math.PI * 2 * 70; pts.push(new THREE.Vector3(-7 + t * 14, 1.42 + Math.sin(a) * 0.12, -0.35 + Math.cos(a) * 0.14)); }
  const wire = mesh(new THREE.TubeGeometry(new THREE.CatmullRomCurve3(pts), 1400, 0.008, 3), MAT.wire, 0, 0, 0, false, false, barricade);
  planks.push(wire);
}
planks.sort(() => Math.random() - 0.5);

// fire barrels
const fires = [];
function makeFire(x, y, z, scale, withLight) {
  const group = new THREE.Group(); group.position.set(x, y, z); scene.add(group);
  const sprites = [];
  for (let i = 0; i < 6; i++) {
    const s = new THREE.Sprite(new THREE.SpriteMaterial({ map: fireTex, blending: THREE.AdditiveBlending, depthWrite: false, transparent: true, fog: false }));
    s.userData.phase = Math.random(); group.add(s); sprites.push(s);
  }
  const f = { group, sprites, scale, light: withLight }; fires.push(f); return f;
}
for (const [i, x] of [-7.7, 7.7].entries()) {
  const b = mesh(new THREE.CylinderGeometry(0.32, 0.3, 0.9, 14, 1, true), MAT.rust, x, 0.61, -5.5);
  b.material = b.material.clone(); b.material.side = THREE.DoubleSide;
  makeFire(x, 1.1, -5.5, 1, fireLights[i]);
}

// lantern on sandbags
{
  const lg = new THREE.Group(); lg.position.set(-2.6, 0.92, 0.2); scene.add(lg);
  mesh(new THREE.CylinderGeometry(0.09, 0.1, 0.05, 10), MAT.metal, 0, 0, 0, false, false, lg);
  mesh(new THREE.CylinderGeometry(0.075, 0.075, 0.2, 10), new THREE.MeshBasicMaterial({ color: 0xffd9a0 }), 0, 0.13, 0, false, false, lg);
  mesh(new THREE.CylinderGeometry(0.03, 0.09, 0.06, 10), MAT.metal, 0, 0.26, 0, false, false, lg);
  const gl = new THREE.Sprite(new THREE.SpriteMaterial({ map: glowTex, color: 0xffb060, blending: THREE.AdditiveBlending, depthWrite: false, transparent: true, opacity: 0.7 }));
  gl.scale.set(0.9, 0.9, 1); gl.position.set(0, 0.13, 0); lg.add(gl);
}
// street lamps
function lamp(x, z, side) {
  mesh(new THREE.CylinderGeometry(0.07, 0.1, 6, 8), MAT.metal, x, 3, z);
  const arm = mesh(new THREE.BoxGeometry(1.2, 0.08, 0.08), MAT.metal, x - side * 0.6, 5.95, z); arm.castShadow = false;
  const head = mesh(new THREE.BoxGeometry(0.5, 0.12, 0.25), MAT.lampHead, x - side * 1.1, 5.85, z, false, false);
  const glow = new THREE.Sprite(new THREE.SpriteMaterial({ map: glowTex, color: 0xaac4ff, blending: THREE.AdditiveBlending, depthWrite: false, transparent: true, opacity: 0.6 }));
  glow.scale.set(3, 3, 1); glow.position.copy(head.position); scene.add(glow);
  return { head, glow };
}
const lamp1 = lamp(-7.6, -22, -1);
lamp(7.6, -52, 1);
lamp(-7.6, -84, -1);

// wrecked cars
function car(x, z, rot, burning) {
  const g = new THREE.Group(); g.position.set(x, 0, z); g.rotation.y = rot; scene.add(g);
  const paint = pick(MAT.carPaint);
  const body = mesh(new THREE.BoxGeometry(1.9, 0.7, 4.3), paint, 0, 0.6, 0, true, true, g);
  const cab = mesh(new THREE.BoxGeometry(1.7, 0.6, 2.2), paint, 0, 1.25, -0.2, true, true, g);
  mesh(new THREE.BoxGeometry(1.72, 0.45, 2.0), MAT.glassDark, 0, 1.25, -0.2, false, false, g).scale.set(1.0, 1, 1.05);
  const wg = new THREE.CylinderGeometry(0.36, 0.36, 0.25, 14); wg.rotateZ(Math.PI / 2);
  for (const [wx, wz] of [[-0.9, 1.4], [0.9, 1.4], [-0.9, -1.4], [0.9, -1.4]]) mesh(wg, MAT.tire, wx, 0.34, wz, true, true, g);
  g.rotation.z = rand(-0.06, 0.06);
  solids.push(body, cab);
  if (burning) makeFire(x, 1.7, z, 2.2, null);
}
car(4.2, -28, 0.5, false);
car(-4.6, -47, -0.3, true);
car(2.5, -72, 1.4, false);
car(-3, -98, 0.2, false);

// debris
{
  const crate = new THREE.BoxGeometry(0.8, 0.8, 0.8);
  for (let i = 0; i < 10; i++) { const s = Math.random() < 0.5 ? -1 : 1; const c = mesh(crate, MAT.woodDark, s * rand(6, 9), 0.4 + (Math.abs(rand(6, 9)) > 7 ? 0.16 : 0), rand(-110, -6)); c.rotation.y = rand(0, 3); c.scale.setScalar(rand(0.6, 1.1)); c.position.y = 0.4 * c.scale.y + 0.16; }
  const bag = new THREE.SphereGeometry(0.4, 10, 8);
  for (let i = 0; i < 18; i++) { const s = Math.random() < 0.5 ? -1 : 1; const b = mesh(bag, MAT.trash, s * rand(7.5, 9.8), 0.3, rand(-120, -4)); b.scale.set(rand(0.8, 1.2), rand(0.6, 0.9), rand(0.8, 1.2)); }
  const drum = new THREE.CylinderGeometry(0.3, 0.3, 0.9, 12);
  for (let i = 0; i < 4; i++) { const d = mesh(drum, MAT.rust, rand(-5, 5), 0.3, rand(-90, -15)); d.rotation.z = Math.PI / 2; d.rotation.y = rand(0, 3); }
}

// moon
{
  const m = new THREE.Sprite(new THREE.SpriteMaterial({ map: glowTex, color: 0xcfdcff, fog: false, transparent: true, depthWrite: false }));
  m.position.set(-40, 70, -160); m.scale.set(40, 40, 1); scene.add(m);
}

// rain
const RAIN_N = isMobile ? 900 : 1600;
const rainGeo = new THREE.BufferGeometry();
const rainPos = new Float32Array(RAIN_N * 6);
for (let i = 0; i < RAIN_N; i++) {
  const x = rand(-12, 12), y = rand(0, 16), z = rand(-45, 6);
  rainPos.set([x, y, z, x + 0.02, y - 0.45, z + 0.04], i * 6);
}
rainGeo.setAttribute('position', new THREE.BufferAttribute(rainPos, 3));
const rain = new THREE.LineSegments(rainGeo, new THREE.LineBasicMaterial({ color: 0x8090a8, transparent: true, opacity: 0.32 }));
rain.frustumCulled = false; scene.add(rain);

/* ================= PARTICLES ================= */
class ParticlePool {
  constructor(n, size, color, opacity, additive) {
    this.n = n; this.i = 0;
    this.pos = new Float32Array(n * 3).fill(-999);
    this.vel = new Float32Array(n * 3);
    this.life = new Float32Array(n);
    this.geo = new THREE.BufferGeometry();
    this.geo.setAttribute('position', new THREE.BufferAttribute(this.pos, 3));
    this.mat = new THREE.PointsMaterial({ size, color, transparent: true, opacity, depthWrite: false, map: glowTex, blending: additive ? THREE.AdditiveBlending : THREE.NormalBlending });
    this.points = new THREE.Points(this.geo, this.mat); this.points.frustumCulled = false; scene.add(this.points);
  }
  emit(p, v, life) {
    const i = this.i; this.i = (this.i + 1) % this.n;
    this.pos[i * 3] = p.x; this.pos[i * 3 + 1] = p.y; this.pos[i * 3 + 2] = p.z;
    this.vel[i * 3] = v.x; this.vel[i * 3 + 1] = v.y; this.vel[i * 3 + 2] = v.z;
    this.life[i] = life;
  }
  update(dt, grav, drag) {
    const P = this.pos, V = this.vel;
    for (let i = 0; i < this.n; i++) {
      if (this.life[i] <= 0) continue;
      this.life[i] -= dt;
      if (this.life[i] <= 0) { P[i * 3 + 1] = -999; continue; }
      V[i * 3 + 1] -= grav * dt;
      const k = 1 - drag * dt;
      V[i * 3] *= k; V[i * 3 + 2] *= k;
      P[i * 3] += V[i * 3] * dt; P[i * 3 + 1] += V[i * 3 + 1] * dt; P[i * 3 + 2] += V[i * 3 + 2] * dt;
      if (P[i * 3 + 1] < 0.02 && grav > 0) { P[i * 3 + 1] = 0.02; V[i * 3] = V[i * 3 + 1] = V[i * 3 + 2] = 0; }
    }
    this.geo.attributes.position.needsUpdate = true;
  }
}
const bloodP = new ParticlePool(1200, 0.075, 0x8a0000, 0.95, false);
const goreP = new ParticlePool(300, 0.14, 0x4a0000, 1, false);
const sparkP = new ParticlePool(300, 0.06, 0xffc060, 1, true);
const dustP = new ParticlePool(300, 0.12, 0x8a8a8a, 0.5, false);
const emberP = new ParticlePool(160, 0.06, 0xff8a30, 1, true);

// sprite effect pool (blood mist, smoke, fireball)
const fx = [];
function spriteFx(texture, pos, startScale, endScale, life, opts = {}) {
  let s = fx.find(f => !f.alive && f.tex === texture);
  if (!s) {
    const spr = new THREE.Sprite(new THREE.SpriteMaterial({ map: texture, transparent: true, depthWrite: false, blending: opts.additive ? THREE.AdditiveBlending : THREE.NormalBlending, fog: !opts.additive }));
    scene.add(spr); s = { spr, tex: texture }; fx.push(s);
  }
  s.alive = true; s.t = 0; s.life = life; s.a = startScale; s.b = endScale;
  s.op = opts.opacity ?? 1; s.vel = opts.vel ? opts.vel.clone() : new THREE.Vector3(0, opts.rise || 0, 0);
  s.spr.position.copy(pos); s.spr.visible = true; s.spr.material.opacity = s.op;
  s.spr.material.rotation = Math.random() * 6.28;
  s.spr.scale.setScalar(startScale);
}
function updateFx(dt) {
  for (const s of fx) {
    if (!s.alive) continue;
    s.t += dt; const k = s.t / s.life;
    if (k >= 1) { s.alive = false; s.spr.visible = false; continue; }
    s.spr.position.addScaledVector(s.vel, dt);
    s.spr.scale.setScalar(lerp(s.a, s.b, 1 - Math.pow(1 - k, 2)));
    s.spr.material.opacity = s.op * (1 - k);
  }
}

// ground decals
const decals = [];
const decalGeo = new THREE.PlaneGeometry(1, 1);
let decalI = 0;
function decal(x, z, size, texCanvas) {
  let d;
  if (decals.length < 70) {
    const t = texCanvas === 'scorch' ? scorchTexture : bloodTexture;
    d = new THREE.Mesh(decalGeo, std({ map: t, transparent: true, depthWrite: false, roughness: 0.25, metalness: 0.1, polygonOffset: true, polygonOffsetFactor: -2 }));
    d.rotation.x = -Math.PI / 2; d.receiveShadow = true; scene.add(d); decals.push(d);
  } else { d = decals[decalI]; decalI = (decalI + 1) % decals.length; }
  d.material.map = texCanvas === 'scorch' ? scorchTexture : bloodTexture;
  d.position.set(x, 0.012 + Math.random() * 0.004, z);
  d.rotation.z = Math.random() * 6.28;
  d.scale.setScalar(size);
  d.material.opacity = 0.95;
}
const bloodTexture = new THREE.CanvasTexture(bloodDecalC); bloodTexture.colorSpace = THREE.SRGBColorSpace;
const scorchTexture = new THREE.CanvasTexture(scorchC); scorchTexture.colorSpace = THREE.SRGBColorSpace;

// tracers
const tracers = [];
for (let i = 0; i < 12; i++) {
  const g = new THREE.BufferGeometry(); g.setAttribute('position', new THREE.BufferAttribute(new Float32Array(6), 3));
  const l = new THREE.Line(g, new THREE.LineBasicMaterial({ color: 0xffd890, transparent: true, opacity: 0, blending: THREE.AdditiveBlending, fog: false }));
  l.frustumCulled = false; scene.add(l); tracers.push({ l, t: 0 });
}
let tracerI = 0;
function tracer(a, b) {
  const tr = tracers[tracerI]; tracerI = (tracerI + 1) % tracers.length;
  const p = tr.l.geometry.attributes.position.array;
  const dir = b.clone().sub(a); const len = dir.length();
  const start = a.clone().addScaledVector(dir, Math.min(0.3, 2 / len));
  const end = a.clone().addScaledVector(dir, Math.min(1, (2 + len * 0.35) / len));
  p.set([start.x, start.y, start.z, end.x, end.y, end.z]); tr.l.geometry.attributes.position.needsUpdate = true;
  tr.t = 0.06; tr.l.material.opacity = 0.9;
}

const V = (x, y, z) => new THREE.Vector3(x, y, z);
function bloodBurst(p, dir, amount, big) {
  for (let i = 0; i < amount; i++) {
    const v = V(rand(-1.5, 1.5), rand(0.5, 3.5), rand(-1.5, 1.5)).addScaledVector(dir, rand(1, 4));
    bloodP.emit(p, v, rand(0.6, 1.5));
  }
  if (big) for (let i = 0; i < amount / 3; i++) goreP.emit(p, V(rand(-2.5, 2.5), rand(1, 5), rand(-2.5, 2.5)).addScaledVector(dir, 2), rand(1, 2));
  spriteFx(bloodMistTex, p, big ? 0.4 : 0.15, big ? 1.8 : 0.7, big ? 0.6 : 0.35, { opacity: 0.9 });
}

/* ================= AUDIO ================= */
const Snd = {
  on: localStorage.getItem('oh_sound') !== '0', ac: null,
  init() {
    if (this.ac) { if (this.ac.state === 'suspended') this.ac.resume(); return; }
    const AC = window.AudioContext || window.webkitAudioContext; if (!AC) return;
    const ac = this.ac = new AC();
    this.master = ac.createGain(); this.master.gain.value = this.on ? 0.9 : 0;
    const comp = ac.createDynamicsCompressor(); comp.threshold.value = -14; comp.ratio.value = 4;
    this.master.connect(comp); comp.connect(ac.destination);
    const len = ac.sampleRate * 2; this.noise = ac.createBuffer(1, len, ac.sampleRate);
    const d = this.noise.getChannelData(0); for (let i = 0; i < len; i++) d[i] = Math.random() * 2 - 1;
    // ambience: wind + rain
    const wind = this.src(true), wf = ac.createBiquadFilter(); wf.type = 'lowpass'; wf.frequency.value = 350;
    const wg = ac.createGain(); wg.gain.value = 0.09;
    const lfo = ac.createOscillator(); lfo.frequency.value = 0.08; const lg = ac.createGain(); lg.gain.value = 180;
    lfo.connect(lg); lg.connect(wf.frequency); lfo.start();
    wind.connect(wf); wf.connect(wg); wg.connect(this.master); wind.start();
    const rainS = this.src(true), rf = ac.createBiquadFilter(); rf.type = 'highpass'; rf.frequency.value = 2500;
    const rg = ac.createGain(); rg.gain.value = 0.035; rainS.connect(rf); rf.connect(rg); rg.connect(this.master); rainS.start();
  },
  setOn(v) { this.on = v; localStorage.setItem('oh_sound', v ? '1' : '0'); if (this.master) this.master.gain.value = v ? 0.9 : 0; },
  src(loop) { const s = this.ac.createBufferSource(); s.buffer = this.noise; s.loop = !!loop; return s; },
  env(node, t, a, peak, dec) { node.gain.setValueAtTime(0.0001, t); node.gain.exponentialRampToValueAtTime(peak, t + a); node.gain.exponentialRampToValueAtTime(0.0001, t + a + dec); },
  out(pan) {
    if (pan !== undefined && this.ac.createStereoPanner) { const p = this.ac.createStereoPanner(); p.pan.value = clamp(pan, -1, 1); p.connect(this.master); return p; }
    return this.master;
  },
  shot(kind) {
    if (!this.ac) return; const ac = this.ac, t = ac.currentTime;
    const cfg = { pistol: [2600, 0.18, 0.9, 140], shotgun: [1500, 0.42, 1.4, 90], rifle: [3400, 0.14, 0.8, 160] }[kind];
    const n = this.src(), f = ac.createBiquadFilter(); f.type = 'lowpass'; f.frequency.setValueAtTime(cfg[0] * 2, t); f.frequency.exponentialRampToValueAtTime(cfg[0] * 0.3, t + cfg[1]);
    const g = ac.createGain(); this.env(g, t, 0.002, cfg[2], cfg[1]);
    n.connect(f); f.connect(g); g.connect(this.master); n.start(t, Math.random()); n.stop(t + cfg[1] + 0.1);
    const o = ac.createOscillator(); o.type = 'sine'; o.frequency.setValueAtTime(cfg[3], t); o.frequency.exponentialRampToValueAtTime(35, t + 0.15);
    const og = ac.createGain(); this.env(og, t, 0.002, cfg[2] * 0.9, 0.16); o.connect(og); og.connect(this.master); o.start(t); o.stop(t + 0.25);
    // tail echo from buildings
    const n2 = this.src(), f2 = ac.createBiquadFilter(); f2.type = 'bandpass'; f2.frequency.value = 700; f2.Q.value = 0.7;
    const g2 = ac.createGain(); g2.gain.setValueAtTime(0.0001, t); g2.gain.linearRampToValueAtTime(cfg[2] * 0.12, t + 0.08); g2.gain.exponentialRampToValueAtTime(0.0001, t + 0.9);
    n2.connect(f2); f2.connect(g2); g2.connect(this.master); n2.start(t, Math.random()); n2.stop(t + 1);
  },
  groan(pan, vol, pitch) {
    if (!this.ac) return; const ac = this.ac, t = ac.currentTime, dur = rand(0.8, 1.8);
    const o = ac.createOscillator(); o.type = 'sawtooth'; const base = rand(70, 120) * pitch;
    o.frequency.setValueAtTime(base * 1.2, t); o.frequency.linearRampToValueAtTime(base, t + dur);
    const vib = ac.createOscillator(); vib.frequency.value = rand(5, 11); const vg = ac.createGain(); vg.gain.value = base * 0.08; vib.connect(vg); vg.connect(o.frequency);
    const f = ac.createBiquadFilter(); f.type = 'bandpass'; f.frequency.value = rand(450, 800) * pitch; f.Q.value = 2.5;
    const g = ac.createGain(); g.gain.setValueAtTime(0.0001, t); g.gain.linearRampToValueAtTime(vol, t + 0.25); g.gain.exponentialRampToValueAtTime(0.0001, t + dur);
    o.connect(f); f.connect(g); g.connect(this.out(pan)); o.start(t); vib.start(t); o.stop(t + dur + 0.1); vib.stop(t + dur + 0.1);
  },
  splat(v = 0.5) {
    if (!this.ac) return; const ac = this.ac, t = ac.currentTime;
    const n = this.src(), f = ac.createBiquadFilter(); f.type = 'bandpass'; f.frequency.value = rand(500, 900); f.Q.value = 1.5;
    const g = ac.createGain(); this.env(g, t, 0.003, v, 0.12); n.connect(f); f.connect(g); g.connect(this.master); n.start(t, Math.random()); n.stop(t + 0.2);
  },
  thud(v = 0.6) {
    if (!this.ac) return; const ac = this.ac, t = ac.currentTime;
    const o = ac.createOscillator(); o.frequency.setValueAtTime(90, t); o.frequency.exponentialRampToValueAtTime(40, t + 0.2);
    const g = ac.createGain(); this.env(g, t, 0.003, v, 0.2); o.connect(g); g.connect(this.master); o.start(t); o.stop(t + 0.3);
    const n = this.src(), f = ac.createBiquadFilter(); f.type = 'lowpass'; f.frequency.value = 900;
    const g2 = ac.createGain(); this.env(g2, t, 0.002, v * 0.6, 0.1); n.connect(f); f.connect(g2); g2.connect(this.master); n.start(t, Math.random()); n.stop(t + 0.2);
  },
  click(f0 = 1800, v = 0.25) {
    if (!this.ac) return; const ac = this.ac, t = ac.currentTime;
    const o = ac.createOscillator(); o.type = 'square'; o.frequency.value = f0;
    const g = ac.createGain(); this.env(g, t, 0.001, v, 0.035); o.connect(g); g.connect(this.master); o.start(t); o.stop(t + 0.06);
  },
  boom(v = 1.4) {
    if (!this.ac) return; const ac = this.ac, t = ac.currentTime;
    const n = this.src(), f = ac.createBiquadFilter(); f.type = 'lowpass'; f.frequency.setValueAtTime(1500, t); f.frequency.exponentialRampToValueAtTime(120, t + 1.4);
    const g = ac.createGain(); this.env(g, t, 0.005, v, 1.6); n.connect(f); f.connect(g); g.connect(this.master); n.start(t); n.stop(t + 1.8);
    const o = ac.createOscillator(); o.frequency.setValueAtTime(80, t); o.frequency.exponentialRampToValueAtTime(20, t + 0.8);
    const og = ac.createGain(); this.env(og, t, 0.005, v, 0.8); o.connect(og); og.connect(this.master); o.start(t); o.stop(t + 1);
  },
  sting() {
    if (!this.ac) return; const ac = this.ac, t = ac.currentTime;
    [55, 58.3, 82.4].forEach((fr, i) => {
      const o = ac.createOscillator(); o.type = 'sawtooth'; o.frequency.value = fr;
      const f = ac.createBiquadFilter(); f.type = 'lowpass'; f.frequency.value = 600;
      const g = ac.createGain(); g.gain.setValueAtTime(0.0001, t); g.gain.linearRampToValueAtTime(0.18, t + 0.3); g.gain.exponentialRampToValueAtTime(0.0001, t + 3);
      o.connect(f); f.connect(g); g.connect(this.master); o.start(t + i * 0.02); o.stop(t + 3.1);
    });
  },
  cash() { this.click(2400, 0.12); setTimeout(() => this.click(3200, 0.12), 70); }
};

/* ================= WEAPONS ================= */
const WEAPONS = {
  pistol: { name: 'TABANCA', dmg: 34, rate: 0.26, mag: 12, reload: 1.2, spread: 0.006, pellets: 1, kick: 0.035, shake: 0.04, price: 0, snd: 'pistol', auto: true },
  shotgun: { name: 'POMPALI', dmg: 20, rate: 0.8, mag: 6, reload: 2.2, spread: 0.065, pellets: 9, kick: 0.09, shake: 0.14, price: 600, snd: 'shotgun', auto: true },
  rifle: { name: 'MAKİNELİ', dmg: 30, rate: 0.095, mag: 30, reload: 2.0, spread: 0.018, pellets: 1, kick: 0.022, shake: 0.05, price: 1500, snd: 'rifle', auto: true },
};
const ORDER = ['pistol', 'shotgun', 'rifle'];

function buildGun(kind) {
  const g = new THREE.Group();
  const add = (geo, mat, x, y, z, rx = 0) => { const m = new THREE.Mesh(geo, mat); m.position.set(x, y, z); m.rotation.x = rx; g.add(m); return m; };
  let muzzle;
  // arm + hand
  add(new THREE.BoxGeometry(0.11, 0.11, 0.42), MAT.sleeve, 0.02, -0.12, 0.28, 0.25);
  add(new THREE.BoxGeometry(0.09, 0.1, 0.11), MAT.glove, 0, -0.06, 0.05);
  if (kind === 'pistol') {
    add(new THREE.BoxGeometry(0.05, 0.06, 0.24), MAT.gun, 0, 0.03, -0.05);
    add(new THREE.BoxGeometry(0.046, 0.04, 0.22), MAT.gunLight, 0, -0.005, -0.04);
    add(new THREE.BoxGeometry(0.045, 0.13, 0.06), MAT.gun, 0, -0.06, 0.04, -0.25);
    add(new THREE.BoxGeometry(0.01, 0.015, 0.01), MAT.gunLight, 0, 0.068, -0.16);
    muzzle = V(0, 0.03, -0.19);
  } else if (kind === 'shotgun') {
    const bar = new THREE.CylinderGeometry(0.018, 0.018, 0.7, 10); bar.rotateX(Math.PI / 2);
    add(bar, MAT.gun, 0, 0.035, -0.38);
    const tube = new THREE.CylinderGeometry(0.016, 0.016, 0.55, 10); tube.rotateX(Math.PI / 2);
    add(tube, MAT.gunLight, 0, 0.0, -0.3);
    add(new THREE.BoxGeometry(0.06, 0.06, 0.16), MAT.gunWood, 0, 0.0, -0.32);
    add(new THREE.BoxGeometry(0.06, 0.08, 0.22), MAT.gun, 0, 0.02, -0.02);
    add(new THREE.BoxGeometry(0.05, 0.1, 0.3), MAT.gunWood, 0, -0.03, 0.2, 0.15);
    muzzle = V(0, 0.035, -0.74);
  } else {
    add(new THREE.BoxGeometry(0.06, 0.08, 0.36), MAT.gun, 0, 0.02, -0.1);
    const bar = new THREE.CylinderGeometry(0.013, 0.013, 0.36, 10); bar.rotateX(Math.PI / 2);
    add(bar, MAT.gun, 0, 0.03, -0.45);
    add(new THREE.BoxGeometry(0.07, 0.07, 0.2), MAT.gunLight, 0, 0.02, -0.34);
    add(new THREE.BoxGeometry(0.04, 0.14, 0.06), MAT.gun, 0, -0.08, -0.12, 0.3);
    add(new THREE.BoxGeometry(0.04, 0.11, 0.05), MAT.gun, 0, -0.06, 0.03, -0.25);
    add(new THREE.BoxGeometry(0.05, 0.08, 0.22), MAT.gun, 0, -0.01, 0.2);
    add(new THREE.BoxGeometry(0.03, 0.04, 0.12), MAT.gunLight, 0, 0.08, -0.08);
    muzzle = V(0, 0.03, -0.64);
  }
  g.traverse(m => { if (m.isMesh) { m.castShadow = false; m.receiveShadow = false; } });
  const flash = new THREE.Sprite(new THREE.SpriteMaterial({ map: flashTex, blending: THREE.AdditiveBlending, depthWrite: false, transparent: true, fog: false }));
  flash.position.copy(muzzle); flash.scale.setScalar(kind === 'shotgun' ? 0.42 : 0.3); flash.visible = false; g.add(flash);
  g.userData = { muzzle, flash };
  g.visible = false; camera.add(g);
  return g;
}
const envTex = (() => {
  const c = mkCanvas(256, 128), g = c.getContext('2d');
  const gr = g.createLinearGradient(0, 0, 0, 128); gr.addColorStop(0, '#5a6a88'); gr.addColorStop(0.5, '#2a2f38'); gr.addColorStop(0.55, '#3a2a1a'); gr.addColorStop(1, '#0a0806');
  g.fillStyle = gr; g.fillRect(0, 0, 256, 128);
  blot(g, 60, 40, 30, 'rgba(255,200,140,0.9)'); blot(g, 190, 50, 20, 'rgba(200,220,255,0.8)');
  const t = new THREE.CanvasTexture(c); t.mapping = THREE.EquirectangularReflectionMapping; t.colorSpace = THREE.SRGBColorSpace; return t;
})();
[MAT.gun, MAT.gunLight, MAT.gunWood, MAT.sleeve, MAT.glove].forEach(m => { m.envMap = envTex; m.envMapIntensity = 1.4; });
const gunModels = {}; ORDER.forEach(k => gunModels[k] = buildGun(k));
const GUN_POS = V(0.2, -0.16, -0.4);

/* ================= ZOMBIES ================= */
const TYPES = {
  walker: { hp: 70, speed: 1.15, scale: 1, dmg: 6, atk: 1.3, money: 10, pitch: 1 },
  runner: { hp: 45, speed: 3.7, scale: 0.95, dmg: 4, atk: 0.8, money: 15, pitch: 1.3, lean: 0.5 },
  bloater: { hp: 95, speed: 0.95, scale: 1.1, dmg: 0, atk: 1, money: 22, pitch: 0.75, explode: true },
  brute: { hp: 430, speed: 0.75, scale: 1.55, dmg: 16, atk: 1.7, money: 60, pitch: 0.6, armor: true },
  boss: { hp: 2600, speed: 0.85, scale: 2.35, dmg: 30, atk: 2.4, money: 400, pitch: 0.45, armor: true, boss: true },
};
const G = {
  torso: new THREE.BoxGeometry(0.46, 0.66, 0.26),
  head: (() => { const g = new THREE.SphereGeometry(0.165, 14, 10); g.scale(0.95, 1.12, 1); return g; })(),
  jaw: new THREE.BoxGeometry(0.18, 0.06, 0.12),
  arm: (() => { const g = new THREE.BoxGeometry(0.12, 0.62, 0.12); g.translate(0, -0.31, 0); return g; })(),
  hand: (() => { const g = new THREE.BoxGeometry(0.1, 0.13, 0.08); g.translate(0, -0.67, 0); return g; })(),
  leg: (() => { const g = new THREE.BoxGeometry(0.16, 0.82, 0.17); g.translate(0, -0.41, 0); return g; })(),
  eye: new THREE.SphereGeometry(0.028, 6, 6),
  belly: new THREE.SphereGeometry(0.4, 16, 12),
  helmet: new THREE.SphereGeometry(0.2, 14, 8, 0, Math.PI * 2, 0, Math.PI / 1.8),
  plate: new THREE.BoxGeometry(0.52, 0.5, 0.08),
  cleaver: new THREE.BoxGeometry(0.04, 0.5, 0.25),
  stump: new THREE.SphereGeometry(0.075, 8, 6),
};

const zombies = [];
const hittables = [];
class Zombie {
  constructor(type, wave) {
    const T = this.T = TYPES[type]; this.type = type;
    const hpMul = 1 + 0.13 * (wave - 1);
    this.hp = this.maxHp = Math.round(T.hp * hpMul);
    this.speed = T.speed * rand(0.85, 1.15) * Math.min(1.5, 1 + 0.025 * wave);
    this.dead = false; this.deadT = 0; this.atkT = rand(0, T.atk); this.t = rand(0, 10); this.flinch = 0;
    this.groanT = rand(1, 6); this.armsLost = 0;
    const root = this.root = new THREE.Group();
    const s = T.scale; root.scale.setScalar(s);
    const skin = T.boss ? BOSS_SKIN : type === 'bloater' ? BLOAT_SKIN : pick(SKIN);
    const cloth = pick(CLOTH), pants = pick(PANTS);
    const upper = this.upper = new THREE.Group(); upper.position.y = 0.86; root.add(upper);
    const parts = this.parts = [];
    const part = (geo, mat, parent, x, y, z, kind) => { const m = new THREE.Mesh(geo, mat); m.position.set(x, y, z); m.castShadow = true; m.receiveShadow = true; parent.add(m); if (kind) { m.userData = { z: this, part: kind }; parts.push(m); } return m; };
    this.torso = part(G.torso, type === 'bloater' ? skin : cloth, upper, 0, 0.34, 0, 'body');
    this.neck = new THREE.Group(); this.neck.position.set(0, 0.72, 0.02); upper.add(this.neck);
    const fi = Math.floor(Math.random() * FACES.length), key = skin.uuid + fi;
    let headMat = HEAD_CACHE[key];
    if (!headMat) { headMat = HEAD_CACHE[key] = skin.clone(); headMat.map = FACES[fi]; }
    this.head = part(G.head, headMat, this.neck, 0, 0.13, 0, 'head');
    part(G.jaw, skin, this.head, 0, -0.14, 0.06).rotation.x = 0.35;
    const eyeMat = T.boss ? EYE_BOSS : EYE;
    part(G.eye, eyeMat, this.head, -0.06, 0.03, 0.145).castShadow = false;
    part(G.eye, eyeMat, this.head, 0.06, 0.03, 0.145).castShadow = false;
    this.armL = new THREE.Group(); this.armL.position.set(-0.3, 0.62, 0); upper.add(this.armL);
    this.armR = new THREE.Group(); this.armR.position.set(0.3, 0.62, 0); upper.add(this.armR);
    for (const a of [this.armL, this.armR]) { part(G.arm, Math.random() < 0.5 ? cloth : skin, a, 0, 0, 0, 'limb'); part(G.hand, skin, a, 0, 0, 0, 'limb'); }
    this.legL = new THREE.Group(); this.legL.position.set(-0.12, 0.86, 0); root.add(this.legL);
    this.legR = new THREE.Group(); this.legR.position.set(0.12, 0.86, 0); root.add(this.legR);
    part(G.leg, pants, this.legL, 0, 0, 0, 'limb'); part(G.leg, pants, this.legR, 0, 0, 0, 'limb');
    if (type === 'bloater') { const b = part(G.belly, skin, upper, 0, 0.3, 0.14, 'body'); b.scale.set(1, 0.95, 0.9); this.torso.visible = true; }
    if (T.armor) {
      this.helmet = part(G.helmet, ARMOR, this.head, 0, 0.04, -0.01, 'head');
      part(G.plate, ARMOR, upper, 0, 0.4, 0.15, 'body');
    }
    if (T.boss) { const c = part(G.cleaver, MAT.metal, this.armR, 0, -0.75, 0.15); c.rotation.x = 0.3; }
    this.lean = T.lean || rand(0, 0.15);
    this.headTilt = rand(-0.4, 0.4);
    this.armOff = [rand(-0.3, 0.3), rand(-0.3, 0.3)];
    this.gait = type === 'runner' ? 9 : rand(3.2, 4.2);
    root.position.set(rand(-5.5, 5.5), 0, -rand(48, 62));
    this.targetX = clamp(root.position.x * 0.6 + rand(-3, 3), -6.3, 6.3);
    this.stopZ = -0.62 - 0.25 * s;
    this.state = 'walk';
    scene.add(root);
    parts.forEach(p => hittables.push(p));
  }
  damage(amount, part, point, dir) {
    if (this.dead) return false;
    let mul = part === 'head' ? (this.T.armor ? (this.helmet && this.helmet.visible ? 1.5 : 2.5) : 2.6) : part === 'limb' ? 0.7 : 1;
    const dmg = amount * mul;
    this.hp -= dmg; this.flinch = Math.min(1, this.flinch + dmg / (this.T.boss ? 400 : 60));
    bloodBurst(point, dir, part === 'head' ? 26 : 14, false);
    if (Math.random() < 0.35) decal(point.x + rand(-0.5, 0.5), point.z + rand(-0.5, 0.2) - 0.4, rand(0.5, 1.1));
    // helmet pops off after heavy head damage
    if (this.helmet && this.helmet.visible && part === 'head' && this.hp < this.maxHp * 0.5) {
      this.helmet.visible = false; Snd.click(900, 0.4);
      for (let i = 0; i < 12; i++) sparkP.emit(point, V(rand(-3, 3), rand(1, 4), rand(-3, 3)), 0.4);
    }
    if (this.hp <= 0) { this.die(part === 'head', dir); return true; }
    // dismember arms on heavy limb hits
    if (part === 'limb' && dmg > 25 && Math.random() < 0.3 && !this.T.boss) {
      const arm = point.x < this.root.position.x ? this.armL : this.armR;
      if (arm.visible) { arm.visible = false; this.armsLost++; bloodBurst(arm.getWorldPosition(V(0, 0, 0)), dir, 30, true); const st = new THREE.Mesh(G.stump, GORE); st.position.copy(arm.position); this.upper.add(st); }
    }
    return false;
  }
  die(headshot, dir) {
    this.dead = true; this.state = 'dead'; this.deadT = 0;
    this.fallDir = Math.random() < 0.8 ? -1 : 1;
    for (const p of this.parts) { const i = hittables.indexOf(p); if (i >= 0) hittables.splice(i, 1); }
    const hp = this.head.getWorldPosition(V(0, 0, 0));
    if (headshot && !this.T.boss) {
      this.head.visible = false;
      bloodBurst(hp, dir, 70, true);
      const st = new THREE.Mesh(G.stump, GORE); st.position.set(0, 0.72, 0); this.upper.add(st);
      Snd.splat(0.9);
    }
    decal(this.root.position.x, this.root.position.z - 0.8 * this.T.scale, rand(1.2, 2) * this.T.scale);
    if (this.T.explode) this.explode();
    Game.onKill(this, headshot);
  }
  explode() {
    const p = this.root.position.clone(); p.y = 1;
    Snd.boom(0.8); Snd.splat(1);
    for (let i = 0; i < 70; i++) goreP.emit(p, V(rand(-5, 5), rand(1, 7), rand(-5, 5)), rand(1, 2));
    for (let i = 0; i < 120; i++) bloodP.emit(p, V(rand(-6, 6), rand(1, 8), rand(-6, 6)), rand(0.8, 1.6));
    spriteFx(bloodMistTex, p, 1, 5, 0.9, { opacity: 0.85 });
    spriteFx(smokeTex, p, 1, 4, 1.6, { opacity: 0.5, rise: 0.6 });
    decal(p.x, p.z, 3.2);
    this.root.visible = false;
    for (const z of zombies) {
      if (z === this || z.dead) continue;
      const d = z.root.position.distanceTo(this.root.position);
      if (d < 3.5) z.damage(160 * (1 - d / 3.5) + 20, 'body', z.root.position.clone().setY(1.2), V(0, 0, -1));
    }
    if (this.root.position.z > -3) Game.hitBarricade(32);
    shake(0.25);
  }
  update(dt) {
    const r = this.root, T = this.T;
    if (this.dead) {
      this.deadT += dt;
      const k = Math.min(1, this.deadT / 0.7);
      const ease = k * k;
      r.rotation.x = this.fallDir * ease * 1.45;
      this.upper.rotation.x = lerp(this.upper.rotation.x, 0, dt * 5);
      this.legL.rotation.x = lerp(this.legL.rotation.x, 0.2, dt * 5); this.legR.rotation.x = lerp(this.legR.rotation.x, -0.1, dt * 5);
      if (k < 1) r.position.z -= dt * (this.fallDir < 0 ? 0.8 : -0.3);
      if (this.deadT > 6) r.position.y -= dt * 0.25;
      if (this.deadT > 10) { scene.remove(r); return false; }
      return true;
    }
    this.flinch = Math.max(0, this.flinch - dt * 3);
    const flinchSlow = 1 - this.flinch * 0.85;
    this.groanT -= dt;
    if (this.groanT <= 0) {
      this.groanT = rand(3, 8);
      const dist = Math.max(3, -r.position.z);
      Snd.groan(r.position.x / 8, clamp(2.5 / dist, 0.02, 0.35) * (T.boss ? 2 : 1), T.pitch);
    }
    if (this.state === 'walk') {
      const sp = this.speed * flinchSlow;
      this.t += dt * sp * this.gait / T.speed;
      r.position.z += sp * dt;
      r.position.x += clamp(this.targetX - r.position.x, -1, 1) * dt * 0.4;
      r.rotation.y = Math.atan2(this.targetX - r.position.x, 4) * 0.4 + Math.sin(this.t * 0.5) * 0.08;
      const sw = Math.sin(this.t);
      this.legL.rotation.x = sw * (this.type === 'runner' ? 0.9 : 0.45);
      this.legR.rotation.x = -sw * (this.type === 'runner' ? 0.9 : 0.45);
      this.upper.rotation.x = this.lean + Math.abs(sw) * 0.05 + this.flinch * -0.4;
      this.upper.rotation.z = Math.sin(this.t) * 0.06;
      r.position.y = Math.abs(Math.cos(this.t)) * 0.04;
      this.armL.rotation.x = -1.35 + this.armOff[0] + Math.sin(this.t * 0.7) * 0.15;
      this.armR.rotation.x = -1.35 + this.armOff[1] + Math.sin(this.t * 0.7 + 2) * 0.15;
      if (this.type === 'runner') { this.armL.rotation.x = -0.6 - sw * 0.8; this.armR.rotation.x = -0.6 + sw * 0.8; }
      this.neck.rotation.z = this.headTilt + Math.sin(this.t * 0.3) * 0.1;
      if (r.position.z >= this.stopZ) {
        r.position.z = this.stopZ; this.state = 'attack';
        if (this.T.explode) { this.hp = 0; this.die(false, V(0, 0, 1)); return true; }
      }
    } else if (this.state === 'attack') {
      this.t += dt * 6;
      this.atkT -= dt;
      const sw = Math.sin(this.t);
      this.armL.rotation.x = -1.6 + sw * 0.7; this.armR.rotation.x = -1.6 - sw * 0.7;
      this.upper.rotation.x = 0.2 + Math.max(0, sw) * 0.15;
      this.legL.rotation.x = lerp(this.legL.rotation.x, 0, dt * 4); this.legR.rotation.x = lerp(this.legR.rotation.x, 0, dt * 4);
      if (this.atkT <= 0) {
        this.atkT = T.atk * rand(0.85, 1.15);
        const dmg = T.dmg * (this.armsLost >= 2 ? 0.3 : this.armsLost ? 0.65 : 1);
        Game.hitBarricade(dmg);
        Snd.thud(T.boss ? 1.2 : T.scale > 1.2 ? 0.9 : 0.45);
        if (T.scale > 1.2) shake(T.boss ? 0.35 : 0.15);
        const p = V(r.position.x + rand(-0.4, 0.4), rand(0.6, 1.4), -0.45);
        for (let i = 0; i < 6; i++) dustP.emit(p, V(rand(-1, 1), rand(0, 2), rand(0.5, 2)), 0.6);
      }
    }
    return true;
  }
}

// separation between living zombies
function separate(dt) {
  for (let i = 0; i < zombies.length; i++) {
    const a = zombies[i]; if (a.dead) continue;
    for (let j = i + 1; j < zombies.length; j++) {
      const b = zombies[j]; if (b.dead) continue;
      const dx = b.root.position.x - a.root.position.x, dz = b.root.position.z - a.root.position.z;
      const min = 0.38 * (a.T.scale + b.T.scale);
      const d2 = dx * dx + dz * dz;
      if (d2 < min * min && d2 > 1e-6) {
        const d = Math.sqrt(d2), push = (min - d) * 0.5;
        const nx = dx / d, nz = dz / d;
        a.root.position.x -= nx * push; b.root.position.x += nx * push;
        if (a.state === 'walk') a.root.position.z -= nz * push * 0.5;
        if (b.state === 'walk') b.root.position.z += nz * push * 0.5;
        a.root.position.x = clamp(a.root.position.x, -6.6, 6.6); b.root.position.x = clamp(b.root.position.x, -6.6, 6.6);
      }
    }
  }
}

/* ================= GRENADES ================= */
const grenades = [];
const grenGeo = new THREE.SphereGeometry(0.07, 10, 8);
const grenMat = std({ color: 0x2f3a22, roughness: 0.6, metalness: 0.3 });
function throwGrenade(target) {
  const m = new THREE.Mesh(grenGeo, grenMat); m.castShadow = true; scene.add(m);
  const start = camera.localToWorld(V(0.3, -0.1, -0.4));
  grenades.push({ m, start, target, t: 0, dur: 0.6 + target.distanceTo(start) * 0.018 });
  Snd.click(600, 0.2);
}
function explodeAt(p) {
  Snd.boom(1.5); shake(0.55);
  boomLight.position.set(p.x, 2, p.z); boomLight.intensity = 400;
  spriteFx(fireTex, V(p.x, 1, p.z), 1, 7, 0.45, { additive: true });
  spriteFx(fireTex, V(p.x + 0.5, 0.6, p.z), 0.5, 4.5, 0.35, { additive: true });
  for (let i = 0; i < 4; i++) spriteFx(smokeTex, V(p.x + rand(-1, 1), rand(0.5, 1.5), p.z + rand(-1, 1)), 1.5, rand(5, 8), rand(2, 3), { opacity: 0.6, rise: rand(0.6, 1.2) });
  for (let i = 0; i < 80; i++) sparkP.emit(V(p.x, 0.4, p.z), V(rand(-10, 10), rand(2, 12), rand(-10, 10)), rand(0.4, 1));
  for (let i = 0; i < 60; i++) dustP.emit(V(p.x, 0.3, p.z), V(rand(-6, 6), rand(1, 6), rand(-6, 6)), rand(0.6, 1.4));
  decal(p.x, p.z, 4, 'scorch');
  for (const z of zombies.slice()) {
    if (z.dead) continue;
    const d = Math.hypot(z.root.position.x - p.x, z.root.position.z - p.z);
    if (d < 5.5) {
      const dir = z.root.position.clone().sub(p).setY(0.5).normalize();
      const killed = z.damage(Game.grenadeDmg() * (1 - d / 6.5), 'body', z.root.position.clone().setY(1), dir);
      if (killed) { z.fallDir = dir.z < 0 ? -1 : 1; bloodBurst(z.root.position.clone().setY(1), dir, 40, true); }
    }
  }
}
function updateGrenades(dt) {
  for (let i = grenades.length - 1; i >= 0; i--) {
    const g = grenades[i]; g.t += dt; const k = Math.min(1, g.t / g.dur);
    g.m.position.lerpVectors(g.start, g.target, k);
    g.m.position.y += Math.sin(k * Math.PI) * (2 + g.dur * 3);
    g.m.rotation.x += dt * 12;
    if (k >= 1) { scene.remove(g.m); grenades.splice(i, 1); explodeAt(g.target); }
  }
}

/* ================= CAMERA SHAKE / INPUT ================= */
let shakeAmt = 0;
function shake(a) { shakeAmt = Math.min(1, shakeAmt + a); }
const look = { yaw: 0, pitch: -0.13, recoil: 0 };
const input = { firing: false };
const SENS = () => 2.6 / Math.max(innerWidth, 600);
function bindLook(el, onDown, onUp) {
  const ids = new Map();
  el.addEventListener('pointerdown', e => {
    e.preventDefault(); Snd.init(); el.setPointerCapture(e.pointerId);
    ids.set(e.pointerId, [e.clientX, e.clientY]); onDown && onDown();
  });
  el.addEventListener('pointermove', e => {
    const p = ids.get(e.pointerId); if (!p) return;
    const s = SENS();
    look.yaw -= (e.clientX - p[0]) * s; look.pitch -= (e.clientY - p[1]) * s;
    look.yaw = clamp(look.yaw, -0.85, 0.85); look.pitch = clamp(look.pitch, -0.5, 0.3);
    p[0] = e.clientX; p[1] = e.clientY;
  });
  const up = e => { if (ids.delete(e.pointerId) && onUp && ids.size === 0) onUp(); };
  el.addEventListener('pointerup', up); el.addEventListener('pointercancel', up); el.addEventListener('lostpointercapture', up);
}
bindLook($('lookPad'));
bindLook($('fireBtn'), () => { input.firing = true; input.queued = true; $('fireBtn').classList.add('on'); }, () => { input.firing = false; $('fireBtn').classList.remove('on'); });
const tap = (id, fn) => $(id).addEventListener('pointerdown', e => { e.preventDefault(); e.stopPropagation(); Snd.init(); fn(); });
tap('reloadBtn', () => Game.reload());
tap('grenBtn', () => Game.grenade());
tap('swapBtn', () => Game.swap());
tap('pauseBtn', () => Game.pause());
// desktop helpers
let mouseDown = false;
canvas.addEventListener('mousedown', () => { mouseDown = true; });
addEventListener('mouseup', () => { mouseDown = false; });
addEventListener('keydown', e => {
  if (e.code === 'KeyR') Game.reload(); if (e.code === 'KeyG') Game.grenade(); if (e.code === 'KeyQ') Game.swap();
  if (e.code === 'Space') input.firing = true; if (e.code === 'Escape') Game.pause();
});
addEventListener('keyup', e => { if (e.code === 'Space') input.firing = false; });

/* ================= GAME ================= */
const SAVE_KEY = 'oluhat_save_v1', BEST_KEY = 'oluhat_best';
const ray = new THREE.Raycaster();
const tmpV = V(0, 0, 0), tmpV2 = V(0, 0, 0);

const Game = {
  state: 'menu', wave: 1, money: 0, kills: 0, heads: 0,
  owned: { pistol: true, shotgun: false, rifle: false },
  lvl: { pistol: [0, 0], shotgun: [0, 0], rifle: [0, 0] },
  ammo: { pistol: 12, shotgun: 6, rifle: 30 },
  weapon: 'pistol', fireT: 0, reloadT: 0, swapT: 0,
  grenades: 3, bHp: 500, bMax: 500, bLvl: 0,
  queue: [], spawnT: 0, waveKills: 0, waveTotal: 0, boss: null,
  freshState() {
    return { wave: 1, money: 0, kills: 0, heads: 0, owned: { pistol: true, shotgun: false, rifle: false }, lvl: { pistol: [0, 0], shotgun: [0, 0], rifle: [0, 0] }, grenades: 3, bLvl: 0, bHp: 500, weapon: 'pistol' };
  },
  load(s) {
    Object.assign(this, JSON.parse(JSON.stringify(s)));
    this.bMax = 500 + this.bLvl * 150; this.bHp = Math.min(this.bHp, this.bMax);
    ORDER.forEach(k => this.ammo[k] = this.magSize(k));
  },
  snapshot() { const { wave, money, kills, heads, owned, lvl, grenades, bLvl, bHp, weapon } = this; return JSON.parse(JSON.stringify({ wave, money, kills, heads, owned, lvl, grenades, bLvl, bHp, weapon })); },
  save() { localStorage.setItem(SAVE_KEY, JSON.stringify(this.snapshot())); },
  magSize(k) { return Math.round(WEAPONS[k].mag * (1 + 0.25 * this.lvl[k][1])); },
  dmgOf(k) { return WEAPONS[k].dmg * (1 + 0.2 * this.lvl[k][0]); },
  grenadeDmg() { return 320 + this.wave * 15; },

  start(fromSave) {
    clearWorld();
    if (fromSave) this.load(JSON.parse(localStorage.getItem(SAVE_KEY)));
    else { this.load(this.freshState()); this.save(); }
    this.waveStartState = this.snapshot();
    showOnly('hud');
    this.equip(this.weapon, true);
    this.beginWave();
  },
  retry() { clearWorld(); this.load(this.waveStartState); showOnly('hud'); this.equip(this.weapon, true); this.beginWave(); },
  beginWave() {
    const n = this.wave;
    const total = 6 + Math.floor(n * 3.3);
    const q = [];
    for (let i = 0; i < total; i++) {
      const r = Math.random();
      if (n >= 6 && r < Math.min(0.12, 0.015 * n)) q.push('brute');
      else if (n >= 4 && r < Math.min(0.25, 0.03 * n) + 0.12) q.push('bloater');
      else if (n >= 2 && r < Math.min(0.5, 0.06 * n) + 0.3) q.push('runner');
      else q.push('walker');
    }
    if (n % 5 === 0) q.push('boss');
    if (n === 3) q.splice(q.length - 1, 0, 'brute');
    this.queue = q; this.waveTotal = q.length; this.waveKills = 0;
    this.spawnT = 2.5;
    this.state = 'play';
    banner(n % 5 === 0 ? `DALGA ${n} · KASAP GELİYOR` : `DALGA ${n}`);
    Snd.sting();
    this.updateHud(true);
  },
  spawnInterval() { return Math.max(0.45, 2.4 - this.wave * 0.12) * rand(0.6, 1.4); },
  update(dt) {
    if (this.state !== 'play') return;
    // spawn
    this.spawnT -= dt;
    const alive = zombies.filter(z => !z.dead).length;
    if (this.queue.length && this.spawnT <= 0 && alive < (isMobile ? 22 : 30)) {
      const type = this.queue.shift();
      const z = new Zombie(type, this.wave); zombies.push(z);
      if (type === 'boss') { this.boss = z; $('bossWrap').classList.remove('hidden'); Snd.groan(0, 0.6, 0.4); shake(0.3); }
      this.spawnT = this.spawnInterval();
      if (Math.random() < 0.25 && this.queue.length) this.spawnT *= 0.25; // small packs
    }
    // weapon
    const W = WEAPONS[this.weapon];
    this.fireT -= dt;
    if (this.swapT > 0) this.swapT -= dt;
    if (this.reloadT > 0) {
      this.reloadT -= dt;
      $('reloadFill').style.width = (100 * (1 - this.reloadT / W.reload)) + '%';
      if (this.reloadT <= 0) { this.ammo[this.weapon] = this.magSize(this.weapon); Snd.click(1200, 0.3); $('reloadBar').style.opacity = 0; this.updateHud(); }
    }
    if ((input.firing || mouseDown || input.queued) && this.fireT <= 0 && this.reloadT <= 0 && this.swapT <= 0) {
      input.queued = false;
      if (this.ammo[this.weapon] > 0) this.fire(); else this.reload();
    }
    if (this.bHp <= 0) this.gameOver();
    else if (!this.queue.length && alive === 0 && this.state === 'play') this.waveCleared();
  },
  fire() {
    const W = WEAPONS[this.weapon];
    this.fireT = W.rate; this.ammo[this.weapon]--;
    Snd.shot(W.snd);
    look.recoil += W.kick; shake(W.shake);
    gunKick = 1;
    const gm = gunModels[this.weapon];
    gm.userData.flash.visible = true; gm.userData.flash.material.rotation = Math.random() * 6.28; flashT = 0.05;
    muzzleLight.position.copy(GUN_POS).add(gm.userData.muzzle); muzzleLight.intensity = W.pellets > 1 ? 60 : 35;
    const muzzleW = gm.localToWorld(gm.userData.muzzle.clone());
    let anyHit = false, head = false;
    for (let p = 0; p < W.pellets; p++) {
      const sx = rand(-1, 1) * W.spread, sy = rand(-1, 1) * W.spread;
      ray.setFromCamera({ x: sx, y: sy }, camera);
      const hits = ray.intersectObjects(hittables.concat(solids), false);
      const h = hits.find(x => x.object.visible && (!x.object.userData.z || !x.object.userData.z.dead));
      const end = h ? h.point : ray.ray.at(80, V(0, 0, 0));
      if (p < 2) tracer(muzzleW, end);
      if (!h) continue;
      if (h.object.userData.z) {
        const z = h.object.userData.z, part = h.object.userData.part;
        const dist = h.distance;
        const falloff = W.pellets > 1 ? clamp(1.3 - dist / 30, 0.35, 1.2) : 1;
        z.damage(this.dmgOf(this.weapon) * falloff, part, h.point, ray.ray.direction.clone().negate().multiplyScalar(-0.3).setY(0.2));
        anyHit = true; if (part === 'head') head = true;
      } else {
        for (let i = 0; i < 5; i++) sparkP.emit(h.point, V(rand(-2, 2), rand(0.5, 3), rand(-2, 2)), rand(0.1, 0.3));
        for (let i = 0; i < 3; i++) dustP.emit(h.point, V(rand(-0.5, 0.5), rand(0.3, 1), rand(-0.5, 0.5)), rand(0.4, 0.8));
      }
    }
    if (anyHit) { hitMarker(head); Snd.splat(0.35); }
    this.updateHud();
  },
  reload() {
    if (this.state !== 'play' || this.reloadT > 0 || this.ammo[this.weapon] >= this.magSize(this.weapon)) return;
    this.reloadT = WEAPONS[this.weapon].reload; Snd.click(700, 0.3);
    $('reloadBar').style.opacity = 1;
  },
  swap() {
    if (this.state !== 'play') return;
    const own = ORDER.filter(k => this.owned[k]); if (own.length < 2) { popup('Dükkandan silah al'); return; }
    this.equip(own[(own.indexOf(this.weapon) + 1) % own.length]);
  },
  equip(k, instant) {
    ORDER.forEach(o => gunModels[o].visible = o === k);
    this.weapon = k; this.reloadT = 0; $('reloadBar').style.opacity = 0;
    this.swapT = instant ? 0 : 0.35; swapAnim = instant ? 0 : 1;
    $('cross').style.setProperty('--g', (8 + WEAPONS[k].spread * 300) + 'px');
    if (!instant) Snd.click(900, 0.25);
    this.updateHud();
  },
  grenade() {
    if (this.state !== 'play') return;
    if (this.grenades <= 0) { popup('El bombası yok'); return; }
    ray.setFromCamera({ x: 0, y: 0 }, camera);
    const d = ray.ray.direction;
    let t = d.y < -0.01 ? -ray.ray.origin.y / d.y : 40;
    t = clamp(t, 6, 45);
    const target = ray.ray.at(t, V(0, 0, 0)); target.y = 0;
    target.x = clamp(target.x, -6.8, 6.8); target.z = Math.min(target.z, -5);
    this.grenades--; throwGrenade(target); this.updateHud();
  },
  hitBarricade(d) {
    if (this.state !== 'play') return;
    this.bHp = Math.max(0, this.bHp - d);
    vignetteT = 0.35;
    this.updateHud();
  },
  onKill(z, head) {
    this.kills++; this.waveKills++; if (head) this.heads++;
    const m = Math.round(z.T.money * (head ? 1.5 : 1) * (1 + this.wave * 0.04));
    this.money += m;
    if (head) popup('KAFADAN! +$' + m);
    if (z === this.boss) { this.boss = null; $('bossWrap').classList.add('hidden'); banner('KASAP ÖLDÜ'); shake(0.6); Snd.boom(1); }
    this.updateHud();
  },
  waveCleared() {
    this.state = 'shop';
    const bonus = 50 + this.wave * 25;
    this.money += bonus;
    this.wave++;
    banner('DALGA TEMİZLENDİ');
    this.save();
    setTimeout(() => { if (this.state === 'shop') openShop(bonus); }, 1800);
  },
  gameOver() {
    this.state = 'over';
    const best = Math.max(+localStorage.getItem(BEST_KEY) || 0, this.wave);
    localStorage.setItem(BEST_KEY, best);
    Snd.sting(); shake(0.8);
    planks.forEach(p => p.visible = false);
    setTimeout(() => {
      $('overStats').innerHTML = `DALGA ${this.wave} · ${this.kills} LEŞ · ${this.heads} KAFADAN<br><span style="font-size:15px;letter-spacing:3px">EN İYİ: DALGA ${best}</span>`;
      showOnly('over');
    }, 1400);
  },
  pause() {
    if (this.state === 'play') { this.state = 'paused'; showOnly('pause', true); }
    else if (this.state === 'paused') { this.state = 'play'; showOnly('hud'); }
  },
  _h: {},
  updateHud(force) {
    const set = (id, v) => { if (force || this._h[id] !== v) { this._h[id] = v; $(id).textContent = v; } };
    set('waveTxt', 'DALGA ' + this.wave);
    set('leftTxt', 'Kalan: ' + Math.max(0, this.waveTotal - this.waveKills));
    set('moneyTxt', '$ ' + this.money);
    set('killTxt', this.kills + ' leş');
    set('weaponName', WEAPONS[this.weapon].name);
    set('ammoTxt', this.ammo[this.weapon] + ' / ' + this.magSize(this.weapon));
    set('grenCount', String(this.grenades));
    set('hptext', Math.ceil(this.bHp) + ' / ' + this.bMax);
    const r = this.bHp / this.bMax;
    $('hpfill').style.width = (r * 100) + '%';
    $('hpfill').style.background = r > 0.5 ? 'linear-gradient(#d9a23a,#8a5a12)' : r > 0.25 ? 'linear-gradient(#e07020,#803010)' : 'linear-gradient(#f03030,#801010)';
    $('lowhp').style.opacity = r < 0.25 && this.state === 'play' ? 1 : 0;
    const vis = Math.ceil(r * planks.length);
    planks.forEach((p, i) => p.visible = i < vis);
  },
};

function clearWorld() {
  for (const z of zombies) scene.remove(z.root);
  zombies.length = 0; hittables.length = 0; Game.boss = null;
  $('bossWrap').classList.add('hidden');
  for (const g of grenades) scene.remove(g.m); grenades.length = 0;
}

/* ================= UI ================= */
function showOnly(id, keepHud) {
  ['menu', 'pause', 'shop', 'over'].forEach(o => $(o).classList.toggle('hidden', o !== id));
  $('hud').classList.toggle('hidden', !(id === 'hud' || keepHud));
  input.firing = false; mouseDown = false; $('fireBtn').classList.remove('on');
}
let popT = 0, bannerT = 0, vignetteT = 0, hitT = 0;
function popup(t) { $('popup').textContent = t; $('popup').style.opacity = 1; popT = 1.1; }
function banner(t) { $('banner').textContent = t; $('banner').style.opacity = 1; bannerT = 2.4; }
function hitMarker(head) { const c = $('cross'); c.classList.remove('hit', 'head'); c.classList.add(head ? 'head' : 'hit'); hitT = 0.15; }

function openShop(bonus) {
  showOnly('shop');
  $('shopTitle').textContent = 'DALGA ' + (Game.wave - 1) + ' TEMİZLENDİ';
  $('shopSub').textContent = `Dalga bonusu +$${bonus} · Toplam ${Game.kills} leş`;
  renderShop();
}
function renderShop() {
  $('shopMoney').textContent = '$ ' + Game.money;
  const items = [];
  for (const k of ORDER) {
    const W = WEAPONS[k];
    if (!Game.owned[k]) {
      items.push({ t: W.name + ' SATIN AL', d: `${W.pellets > 1 ? W.pellets + ' saçma x ' : ''}${W.dmg} hasar · şarjör ${W.mag}`, c: W.price, f: () => { Game.owned[k] = true; Game.ammo[k] = Game.magSize(k); Game.weapon = k; } });
    } else {
      const [dl, ml] = Game.lvl[k];
      if (dl < 8) items.push({ t: `${W.name} HASAR ${dl + 1}`, d: `Hasar ${Math.round(Game.dmgOf(k))} → ${Math.round(W.dmg * (1 + 0.2 * (dl + 1)))}`, c: Math.round((180 + W.price * 0.2) * (dl + 1)), f: () => Game.lvl[k][0]++ });
      if (ml < 5) items.push({ t: `${W.name} ŞARJÖR ${ml + 1}`, d: `Şarjör ${Game.magSize(k)} → ${Math.round(W.mag * (1 + 0.25 * (ml + 1)))}`, c: Math.round((140 + W.price * 0.15) * (ml + 1)), f: () => { Game.lvl[k][1]++; Game.ammo[k] = Game.magSize(k); } });
    }
  }
  const miss = Game.bMax - Game.bHp;
  if (miss > 0) items.push({ t: 'BARİKAT TAMİRİ', d: `+${Math.ceil(miss)} sağlık (tam onarım)`, c: Math.ceil(miss * 0.5), f: () => { Game.bHp = Game.bMax; } });
  if (miss > 100) items.push({ t: 'KISMİ TAMİR', d: '+100 sağlık', c: 55, f: () => { Game.bHp = Math.min(Game.bMax, Game.bHp + 100); } });
  if (Game.bLvl < 8) items.push({ t: `BARİKAT GÜÇLENDİR ${Game.bLvl + 1}`, d: `Maks. sağlık ${Game.bMax} → ${Game.bMax + 150}`, c: 350 * (Game.bLvl + 1), f: () => { Game.bLvl++; Game.bMax += 150; Game.bHp += 150; } });
  if (Game.grenades < 9) items.push({ t: 'EL BOMBASI', d: `Elinde: ${Game.grenades} · geniş alan hasarı`, c: 120, f: () => Game.grenades++ });
  const list = $('shopList'); list.innerHTML = '';
  for (const it of items) {
    const el = document.createElement('div'); el.className = 'card';
    el.innerHTML = `<h4>${it.t}</h4><p>${it.d}</p>`;
    const b = document.createElement('button'); b.textContent = '$ ' + it.c; b.disabled = Game.money < it.c;
    b.addEventListener('click', () => { if (Game.money < it.c) return; Game.money -= it.c; it.f(); Snd.init(); Snd.cash(); Game.save(); renderShop(); });
    el.appendChild(b); list.appendChild(el);
  }
}
$('nextBtn').addEventListener('click', () => {
  Snd.init(); Game.save(); Game.waveStartState = Game.snapshot();
  showOnly('hud'); Game.equip(Game.weapon, true); Game.updateHud(true); Game.beginWave();
  // clear old corpses quickly
  for (const z of zombies) if (z.dead) z.deadT = Math.max(z.deadT, 8);
});
$('newBtn').addEventListener('click', () => { Snd.init(); Game.start(false); });
$('contBtn').addEventListener('click', () => { Snd.init(); Game.start(true); });
$('resumeBtn').addEventListener('click', () => Game.pause());
$('quitBtn').addEventListener('click', () => { clearWorld(); Game.state = 'menu'; menu(); });
$('retryBtn').addEventListener('click', () => Game.retry());
$('restartBtn').addEventListener('click', () => Game.start(false));
$('soundBtn').addEventListener('click', () => { Snd.setOn(!Snd.on); $('soundBtn').textContent = 'SES: ' + (Snd.on ? 'AÇIK' : 'KAPALI'); });
$('soundBtn').textContent = 'SES: ' + (Snd.on ? 'AÇIK' : 'KAPALI');
function menu() {
  showOnly('menu');
  const s = localStorage.getItem(SAVE_KEY);
  $('contBtn').classList.toggle('hidden', !s);
  if (s) { try { $('contBtn').textContent = 'DEVAM ET · DALGA ' + JSON.parse(s).wave; } catch (e) { } }
  const best = localStorage.getItem(BEST_KEY);
  $('bestTxt').textContent = best ? 'En iyi: Dalga ' + best : '';
}
window.__androidBack = () => {
  if (Game.state === 'play') { Game.pause(); return true; }
  if (Game.state === 'paused') { Game.pause(); return true; }
  return false;
};
document.addEventListener('visibilitychange', () => { if (document.hidden && Game.state === 'play') Game.pause(); });

/* ================= MAIN LOOP ================= */
let gunKick = 0, swapAnim = 0, flashT = 0, last = performance.now(), time = 0;
const menuCam = { t: 0 };
function frame(now) {
  requestAnimationFrame(frame);
  const dt = Math.min(0.05, (now - last) / 1000); last = now;
  step(dt);
  renderer.render(scene, camera);
}
window.__sim = (sec) => { for (let i = 0; i < sec * 30; i++) step(1 / 30); };
function step(dt) {
  const playing = Game.state === 'play' || Game.state === 'shop' || Game.state === 'over';
  if (Game.state === 'paused') dt = 0;
  time += dt;

  Game.update(dt);
  if (playing) {
    for (let i = zombies.length - 1; i >= 0; i--) if (!zombies[i].update(dt)) zombies.splice(i, 1);
    separate(dt);
    updateGrenades(dt);
  }

  // camera
  look.recoil = lerp(look.recoil, 0, Math.min(1, dt * 10));
  shakeAmt = Math.max(0, shakeAmt - dt * 1.8);
  const sh = shakeAmt * shakeAmt;
  if (Game.state === 'menu') {
    menuCam.t += dt;
    camera.position.set(Math.sin(menuCam.t * 0.1) * 2, 2.4, 2.8);
    camera.rotation.set(-0.08, Math.sin(menuCam.t * 0.13) * 0.25, 0);
  } else {
    camera.position.set(CAM_BASE.x + rand(-1, 1) * sh * 0.15, CAM_BASE.y + rand(-1, 1) * sh * 0.15 + Math.sin(time * 1.3) * 0.006, CAM_BASE.z);
    camera.rotation.set(look.pitch + look.recoil + rand(-1, 1) * sh * 0.03, look.yaw + rand(-1, 1) * sh * 0.03, rand(-1, 1) * sh * 0.02);
  }

  // gun viewmodel
  gunKick = Math.max(0, gunKick - dt * 9); swapAnim = Math.max(0, swapAnim - dt * 3);
  const gm = gunModels[Game.weapon];
  const reloading = Game.reloadT > 0 ? Math.sin(Math.PI * (1 - Game.reloadT / WEAPONS[Game.weapon].reload)) : 0;
  gm.position.set(GUN_POS.x + Math.sin(time * 1.6) * 0.004, GUN_POS.y - swapAnim * 0.3 - reloading * 0.12 + Math.sin(time * 3.2) * 0.003, GUN_POS.z + gunKick * 0.07);
  gm.rotation.set(gunKick * 0.18 - reloading * 0.6, 0.04, reloading * 0.5);
  if (flashT > 0) { flashT -= dt; if (flashT <= 0) { gm.userData.flash.visible = false; } }
  muzzleLight.intensity = Math.max(0, muzzleLight.intensity - dt * 900);

  // lights / fire
  for (const f of fires) {
    let fl = 0;
    f.sprites.forEach((s, i) => {
      const ph = (time * (1.2 + i * 0.15) + s.userData.phase) % 1;
      s.position.set(Math.sin(i * 7 + time * 3) * 0.08 * f.scale, ph * 0.7 * f.scale, Math.cos(i * 5 + time * 2.5) * 0.08 * f.scale);
      const sc = (0.75 - ph * 0.45) * f.scale * (0.8 + Math.sin(time * 13 + i) * 0.1);
      s.scale.set(sc, sc * 1.3, 1);
      s.material.opacity = Math.sin(ph * Math.PI) * 0.9;
      fl += Math.sin(time * (8 + i) + i);
    });
    if (f.light) f.light.intensity = 20 + fl * 1.5 + Math.random() * 4;
    if (Math.random() < dt * 14) emberP.emit(V(f.group.position.x + rand(-0.2, 0.2), f.group.position.y + 0.3, f.group.position.z + rand(-0.2, 0.2)), V(rand(-0.4, 0.4), rand(1, 2.4), rand(-0.4, 0.4)), rand(1, 2.2));
  }
  // flickering street lamp
  const flick = (Math.sin(time * 0.7) > 0.93 && Math.random() < 0.5) ? 0.1 : 1;
  lampLight.intensity = 45 * flick; lamp1.glow.material.opacity = 0.6 * flick; lamp1.head.material.color.setScalar(flick > 0.5 ? 0.9 : 0.2);
  boomLight.intensity = Math.max(0, boomLight.intensity - dt * 900);

  // rain
  const rp = rainPos, fall = dt * 16;
  for (let i = 0; i < RAIN_N; i++) {
    const o = i * 6;
    rp[o + 1] -= fall; rp[o + 4] -= fall;
    if (rp[o + 4] < 0) { const x = rand(-12, 12), z = rand(-45, 6), y = rand(14, 16); rp[o] = x; rp[o + 1] = y; rp[o + 2] = z; rp[o + 3] = x + 0.02; rp[o + 4] = y - 0.45; rp[o + 5] = z + 0.04; }
  }
  rainGeo.attributes.position.needsUpdate = true;

  bloodP.update(dt, 9.8, 0.5); goreP.update(dt, 9.8, 0.3); sparkP.update(dt, 9.8, 1); dustP.update(dt, -0.3, 2); emberP.update(dt, -0.4, 0.5);
  updateFx(dt);
  for (const tr of tracers) if (tr.t > 0) { tr.t -= dt; tr.l.material.opacity = Math.max(0, tr.t / 0.06) * 0.9; }

  // UI timers
  if (popT > 0) { popT -= dt; if (popT <= 0) $('popup').style.opacity = 0; }
  if (bannerT > 0) { bannerT -= dt; if (bannerT <= 0) $('banner').style.opacity = 0; }
  if (vignetteT > 0) { vignetteT -= dt; $('vignette').style.opacity = Math.min(1, vignetteT * 3); }
  if (hitT > 0) { hitT -= dt; if (hitT <= 0) $('cross').classList.remove('hit', 'head'); }
  if (Game.boss) $('bossfill').style.width = Math.max(0, Game.boss.hp / Game.boss.maxHp * 100) + '%';
}

// ambient menu zombies for atmosphere
for (let i = 0; i < 5; i++) { const z = new Zombie(pick(['walker', 'walker', 'runner']), 1); z.root.position.z = -rand(14, 40); z.speed *= 0.3; zombies.push(z); }
const menuZombieUpdate = () => { if (Game.state === 'menu') for (const z of zombies) { z.update(1 / 60 * 0.6); if (z.root.position.z > -8) z.root.position.z = -rand(30, 45); } };
setInterval(menuZombieUpdate, 16);

menu();
requestAnimationFrame(frame);
window.__game = Game;
})();
