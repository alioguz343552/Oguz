// Çevrimdışı çalışma için uygulama dosyalarını önbelleğe alır.
const CACHE='kilo-takibi-v4';
const FILES=['./','index.html','css/app.css','js/foods.js','js/avatar2d.js','js/avatar3d.js','js/app.js','vendor/three.min.js','models/man.json','models/man.bin','models/eye.jpg','manifest.webmanifest','icon-192.png','icon-512.png','apple-touch-icon.png'];
self.addEventListener('install',e=>{e.waitUntil(caches.open(CACHE).then(c=>c.addAll(FILES)));self.skipWaiting()});
self.addEventListener('activate',e=>{e.waitUntil(caches.keys().then(ks=>Promise.all(ks.filter(k=>k!==CACHE).map(k=>caches.delete(k)))));self.clients.claim()});
self.addEventListener('fetch',e=>{
  if(e.request.method!=='GET')return;
  // önce ağ, olmazsa önbellek: güncellemeler hemen gelir, internet yokken de açılır
  e.respondWith(fetch(e.request).then(r=>{
    if(r.ok&&new URL(e.request.url).origin===location.origin){const c=r.clone();caches.open(CACHE).then(x=>x.put(e.request,c))}
    return r;
  }).catch(()=>caches.match(e.request).then(r=>r||caches.match('index.html'))));
});
