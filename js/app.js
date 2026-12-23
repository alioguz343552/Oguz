// Kilo takibi: uygulamanın ana kodu.
{
const KEY='kilo-takibi-v1';
const KCAL_KG=7700;
const STEP_GOAL=10000;
const F=window.Foods;
const NA=window.AndroidSteps||null;           // Android uygulamasının köprüsü (tarayıcıda yok)
const has=fn=>NA&&typeof NA[fn]==='function';

const SKINS=['#f3cfb3','#e7b08a','#c98e68','#a26a45','#6e4429'];
const HAIRS=['#2b1d14','#5a3a22','#9a6b3b','#d9b26a','#8d8d8d'];
const SHIRTS=['#e8251a','#1769c2','#0f7a3d','#f2b400','#2b2f36','#f4f4f2'];
const MEALS={kahvalti:'Kahvaltı',ogle:'Öğle',aksam:'Akşam',ara:'Ara öğün'};

let S={profile:{},weights:[],days:{},custom:{}};
let db=null,uid=null;
let cur=today();
let timer=null;

/* ---------- helpers ---------- */
function today(){return ymd(new Date())}
function ymd(d){return d.getFullYear()+'-'+String(d.getMonth()+1).padStart(2,'0')+'-'+String(d.getDate()).padStart(2,'0')}
function parse(s){const [y,m,d]=s.split('-').map(Number);return new Date(y,m-1,d)}
function shift(s,n){const d=parse(s);d.setDate(d.getDate()+n);return ymd(d)}
const $=id=>document.getElementById(id);
const esc=s=>String(s).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const fmtG=g=>g>=1000?fmt(g/1000,2)+' kg':fmt(Math.max(0,Math.round(g)))+' g';
const fmt=(n,d=0)=>(+n).toLocaleString('tr-TR',{maximumFractionDigits:d,minimumFractionDigits:d});
const sgn=(n,d=1,u=' kg')=>(n>0?'+':n<0?'−':'')+fmt(Math.abs(n),d)+u;
const day=k=>{const d=S.days[k]||(S.days[k]={foods:[],walks:[]});d.foods||(d.foods=[]);d.walks||(d.walks=[]);return d};
const nowHM=()=>new Date().toLocaleTimeString('tr-TR',{hour:'2-digit',minute:'2-digit'});
function toast(msg){const t=$('toast');t.textContent=msg;t.hidden=false;clearTimeout(toast.t);toast.t=setTimeout(()=>t.hidden=true,2600)}
function ask(title,msg,yes='Evet'){
  return new Promise(res=>{
    $('cfT').textContent=title;$('cfMsg').textContent=msg;$('cfYes').textContent=yes;$('confirm').hidden=false;$('cfYes').focus();
    const done=v=>{$('confirm').hidden=true;$('cfYes').onclick=$('cfNo').onclick=null;res(v)};
    $('cfYes').onclick=()=>done(true);$('cfNo').onclick=()=>done(false);
  });
}

/* ---------- storage: Claude db when available, else this device ---------- */
function loadLocal(){try{const r=localStorage.getItem(KEY);if(r)S=Object.assign(S,JSON.parse(r))}catch(e){}S.custom=S.custom||{};S.profile=S.profile||{}}
function saveLocal(){try{localStorage.setItem(KEY,JSON.stringify(S))}catch(e){}}
const pending={};
function persist(what){
  saveLocal();
  if(!db||!uid)return;
  clearTimeout(pending[what]);
  pending[what]=setTimeout(()=>{
    const base='data/users/'+uid+'/';
    const p=what==='meta'?db.doc(base+'meta').set({profile:S.profile,weights:S.weights,custom:S.custom||{}})
      :db.doc(base+'d'+what).set(S.days[what]||{foods:[],walks:[]});
    p.catch(()=>{});
  },400);
}
function persistAll(){persist('meta');Object.keys(S.days).forEach(persist)}
async function connect(){
  try{
    if(!window.claude?.use)return;
    const [d,u]=await Promise.all([claude.use('db'),claude.use('user')]);
    if(!d||!u)return;
    const id=await u.id();if(!id)return;
    db=d;uid=id;
    const snap=await db.collection('data/users/'+uid).get();
    if(snap.metadata?.fromCache&&!snap.docs.length)return;
    if(!snap.docs.length){persistAll();return}
    for(const s of snap.docs){
      const v=s.data();
      if(s.id==='meta'){S.profile=Object.assign({},v.profile);S.weights=[...(v.weights||[])];S.custom=Object.assign({},v.custom)}
      else if(s.id[0]==='d')S.days[s.id.slice(1)]=JSON.parse(JSON.stringify(v));
    }
    saveLocal();fillProfile();render();maybeOnboard();
  }catch(e){}
}

/* ---------- calculations ---------- */
function weightOn(k){let w=null;for(const x of S.weights){if(x.d<=k)w=x.kg}return w??S.weights[0]?.kg??null}
function bmr(kg){const p=S.profile;if(!kg||!p.cm||!p.age)return null;return 10*kg+6.25*p.cm-5*p.age+(p.sex==='k'?-161:5)}
function walkKcal(w,kg){const st=(w.st||0)*kg*0.00057;if(w.km>0)return Math.max(0.5*kg*w.km,st);return Math.max((Math.max(0,(w.met||3.8)-1))*kg*(w.min/60),st)}
function stepKcal(n,kg){return n*kg*0.00057}
function dailyTarget(kg){
  const b=bmr(kg);if(b==null)return null;
  const tdee=b*(+S.profile.act||1.2),g=+S.profile.goal,rate=+S.profile.rate||.5;
  if(!g||Math.abs(g-kg)<.3)return {tdee,target:tdee,mode:'koru'};
  const delta=rate*KCAL_KG/7;
  const floor=S.profile.sex==='k'?1200:1500;
  return g<kg?{tdee,target:Math.max(floor,tdee-delta),mode:'ver'}:{tdee,target:tdee+delta,mode:'al'};
}
function calc(k){
  const kg=weightOn(k),b=bmr(kg),d=day(k);
  const eat=d.foods.reduce((a,f)=>a+f.kcal,0);
  const steps=d.steps||0;
  const walk=kg?Math.max(d.walks.reduce((a,w)=>a+walkKcal(w,kg),0),stepKcal(steps,kg)):0;
  if(b==null)return {eat,walk,steps,ok:false};
  const t=dailyTarget(kg);
  let frac=1;if(k===today()){const n=new Date();frac=(n.getHours()*60+n.getMinutes())/1440}
  const base=t.tdee*frac,net=eat-base-walk;
  return {eat,walk,steps,base,tdee:t.tdee,target:t.target,mode:t.mode,net,g:net/KCAL_KG*1000,ok:true};
}
// Son 7 günün ortalamasıyla 30 gün sonraki tahmini kilo
function projection(){
  const kg=weightOn(today());if(!kg||bmr(kg)==null)return null;
  let sum=0,n=0;
  for(let i=1;i<=7;i++){const k=shift(today(),-i),d=S.days[k];if(d&&d.foods&&d.foods.length){const c=calc(k);sum+=c.net;n++}}
  const t=dailyTarget(kg);
  const perDay=n>=2?sum/n:(t.target-t.tdee);
  return {kg:kg+perDay*30/KCAL_KG,basis:n>=2?'son '+n+' günün ortalamasına':'kalori hedefine'};
}
const water=k=>day(k).water||0;
function waterGoal(){const kg=weightOn(today())||75;return Math.max(8,Math.min(14,Math.round(kg*0.033/0.25)))}

/* ---------- views ---------- */
const VIEWS=['bugun','yemek','hareket','gecmis','profil'];
function show(v){
  if(!VIEWS.includes(v))v='bugun';
  for(const x of VIEWS)$('v-'+x).hidden=x!==v;
  document.querySelectorAll('.tabs a').forEach(a=>{if(a.dataset.v===v)a.setAttribute('aria-current','page');else a.removeAttribute('aria-current')});
  $('vtitle').textContent=$('v-'+v).dataset.title;
  $('daynav').hidden=v==='gecmis'||v==='profil';
  if(v==='gecmis')drawChart();
  window.scrollTo(0,0);
}
addEventListener('hashchange',()=>show(location.hash.slice(1)));
document.querySelectorAll('[data-go]').forEach(b=>b.addEventListener('click',()=>{location.hash=b.dataset.go}));

/* ---------- render ---------- */
function render(){
  const isToday=cur===today();
  $('dlabel').textContent=isToday?'Bugün':parse(cur).toLocaleDateString('tr-TR',{day:'numeric',month:'long',weekday:'short'});
  $('next').disabled=isToday;
  const c=calc(cur);
  renderToday(c,isToday);renderFood(c);renderMove(c);renderHistory();
  avatarUpdate(c);
  nativeSummary(c);
}
function renderToday(c,isToday){
  $('hlab').textContent=isToday?'Bugün şu ana kadar tahmini değişim':'O gün tahmini değişim';
  if(c.ok){
    const g=Math.round(c.g);
    $('hbig').textContent=(g>0?'+':g<0?'−':'')+(Math.abs(g)>=1000?fmt(Math.abs(g)/1000,2)+' kg':fmt(Math.abs(g))+' g');
    $('hbig').className='big'+(g>0?' gain':'');
    $('hsub').textContent=g>0?`Harcadığından ${fmt(c.net)} kcal fazla yedin.`:g<0?`Yediğinden ${fmt(-c.net)} kcal fazla harcadın.`:'Dengedesin.';
    const left=c.target+c.walk-c.eat;
    $('tgtInfo').textContent=`hedef ${fmt(c.target)} kcal`+(c.mode==='ver'?' · kilo vermek için':c.mode==='al'?' · kilo almak için':'');
    $('tEat').textContent=fmt(c.eat);$('tMove').textContent=fmt(c.walk);
    $('tLeft').textContent=fmt(Math.abs(left));$('tLeft').className=left<0?'neg':'';
    $('tLeftL').textContent=left<0?'hedefi aştın':'kalan';
    const pc=Math.min(100,c.eat/Math.max(1,c.target+c.walk)*100);
    $('mEat').style.width=pc+'%';$('mEat').className=left<0?'over':'';
  }else{
    $('hbig').textContent='–';$('hbig').className='big';$('hsub').textContent='Profilini doldur, hesap başlasın.';
    $('tgtInfo').textContent='';['tEat','tMove','tLeft'].forEach(i=>$(i).textContent='–');
  }
  heroStats(c);
  // steps tile
  const pc=Math.min(100,(c.steps||0)/STEP_GOAL*100);
  $('qSteps').textContent=fmt(c.steps||0);$('qStepBar').style.width=pc+'%';$('qStepBar').className=pc>=100?'done':'';
  $('qStepSub').textContent=pc>=100?'hedefe ulaştın':'hedef '+fmt(STEP_GOAL);
  // water tile
  const w=water(cur),wg=waterGoal();
  $('qWater').textContent=`${w} / ${wg}`;
  $('glasses').innerHTML=Array.from({length:Math.max(wg,w)},(_,i)=>`<i class="${i<w?'on':''}"></i>`).join('');
  $('wMinus').disabled=!w;
  // weigh-in
  const tw=S.weights.find(x=>x.d===cur);
  $('weighCard').querySelector('h2').textContent=tw?(isToday?'Bugünkü tartın':'O günkü tartı'):(isToday?'Bugün tartıldın mı?':'O gün tartıldın mı?');
  if(document.activeElement!==$('qw'))$('qw').value=tw?tw.kg:'';
  $('qwMsg').textContent=tw?`${fmt(tw.kg,1)} kg kayıtlı. Değiştirip yeniden kaydedebilirsin.`:'Sabah aç karnına tartılmak en doğru sonucu verir.';
}

/* ---------- character ---------- */
let Avatar=window.Avatar2D,avMode='now';
const bf=bmi=>Math.min(1,Math.max(0,(bmi-19)/(38-19)));
function avatarUpdate(c){
  const base=weightOn(cur),cm=S.profile.cm;
  if(!base||!cm){Avatar.set({f:.3,hs:1,f0:null,mood:0,walking:!!timer,look:S.profile.look||{}});$('avl').innerHTML='<b>Sen</b>Profilini doldur';return}
  const m=(cm/100)**2,first=S.weights[0]?.kg;
  const est=base+(c.ok?c.g/1000:0);
  let show=est,label;
  if(avMode==='start'&&first){show=first;label=`başlangıç · ${parse(S.weights[0].d).toLocaleDateString('tr-TR',{day:'numeric',month:'long'})}`}
  else if(avMode==='future'){const p=projection();if(p){show=p.kg;label=`30 gün sonra, ${p.basis} göre`}}
  if(!label)label=(c.ok&&Math.abs(c.g)>=1?'tahmini, ':'')+fmt(cm)+' cm'+(S.weights.length>1&&first?' · başlangıca göre '+sgn(est-first):'');
  Avatar.set({f:bf(show/m),hs:Math.min(1.06,Math.max(.84,cm/185)),f0:avMode!=='start'&&first&&Math.abs(first-show)>=.3?bf(first/m):null,
    mood:c.ok?(c.g<0?1:c.g>150?-1:0):0,walking:!!timer,look:S.profile.look||{}});
  $('avl').innerHTML=`<b>${fmt(show,1)} kg</b>${esc(label)}`;
}
// next to the character: today's distance, weight lost so far, today's route
function heroStats(c){
  const d=day(cur),cm=S.profile.cm||175,live=timer&&cur===today();
  const walkKm=d.walks.reduce((a,w)=>a+(w.km||0),0)+(live&&timer.gps?timer.km:0);
  const stepKm=(c.steps||0)*cm*0.415/100000,km=Math.max(walkKm,stepKm);
  $('hsKm').textContent=(km<1?fmt(Math.round(km*1000))+' m':fmt(km,km<10?2:1)+' km');
  $('hsKmSub').textContent=[c.steps?fmt(c.steps)+' adım':'',d.walks.length&&!live?d.walks.length+' yürüyüş':'',live?'bu yürüyüş ≈ '+fmtG(liveWalk().g):''].filter(Boolean).join(' · ')||'henüz yürümedin';
  const base=weightOn(cur),first=S.weights[0]?.kg;
  if(base){
    const est=base+(c.ok?c.g/1000:0),lost=first!=null?first-est:0;
    $('hsKgL').textContent=lost<-0.05?'Aldığın kilo':'Verdiğin kilo';
    $('hsKg').textContent=fmt(Math.abs(lost),Math.abs(lost)<10?1:0)+' kg';
    $('hsKg').className=lost>=0.05?'good':lost<-0.05?'gain':'';
    const g=c.ok?Math.round(c.g):0;
    const mg=c.walk?c.walk/KCAL_KG*1000:0;
    $('hsKgSub').textContent='başlangıçtan beri'+(c.ok&&g?` · ${cur===today()?'bugün':'o gün'} ${g>0?'+':'−'}${Math.abs(g)>=1000?fmt(Math.abs(g)/1000,2)+' kg':fmt(Math.abs(g))+' g'}`:'')+(mg>=1?`, hareketin payı −${fmtG(mg)}`:'');
  }else{$('hsKgL').textContent='Verdiğin kilo';$('hsKg').textContent='–';$('hsKg').className='';$('hsKgSub').textContent='kilonu gir'}
  drawRoute(d,live);
}
function dayRoutes(d,live){
  const routes=d.walks.filter(w=>w.r&&w.r.length>1).map(w=>({r:w.r,live:false,t:w.t,min:w.min}));
  if(live&&timer.route&&timer.route.length)routes.push({r:timer.route,live:true});
  return routes;
}
function routeMeters(routes){let m=0;for(const x of routes)for(let i=1;i<x.r.length;i++)m+=haversine({lat:x.r[i-1][0],lon:x.r[i-1][1]},{lat:x.r[i][0],lon:x.r[i][1]})*1000;return m}
const fmtM=m=>m>=1000?fmt(m/1000,1)+' km':fmt(Math.round(m))+' m';
// street map (OpenStreetMap tiles, Web Mercator) with the routes drawn on top
function drawMap(el,routes,live,big){
  const W=el.clientWidth||100,H=el.clientHeight||W;
  if(!routes.length){
    el.innerHTML=`<svg viewBox="0 0 ${W} ${H}"><path class="grid" d="M${W/3} 0V${H}M${W*2/3} 0V${H}M0 ${H/3}H${W}M0 ${H*2/3}H${W}"/><text class="none" x="${W/2}" y="${H/2-4}" text-anchor="middle">${live?'konum':'rota'}</text><text class="none" x="${W/2}" y="${H/2+10}" text-anchor="middle">${live?'bekleniyor…':'yok'}</text></svg>`;
    return;
  }
  const merc=(p,z)=>{const n=256*2**z,la=p[0]*Math.PI/180;return[(p[1]+180)/360*n,(1-Math.log(Math.tan(la)+1/Math.cos(la))/Math.PI)/2*n]};
  const all=routes.flatMap(x=>x.r);
  let z=big?18:17;
  for(;z>2;z--){const ps=all.map(p=>merc(p,z)),xs=ps.map(p=>p[0]),ys=ps.map(p=>p[1]);
    if(Math.max(...xs)-Math.min(...xs)<=W*.8&&Math.max(...ys)-Math.min(...ys)<=H*.8)break}
  const ps=all.map(p=>merc(p,z)),xs=ps.map(p=>p[0]),ys=ps.map(p=>p[1]);
  const ox=(Math.min(...xs)+Math.max(...xs))/2-W/2,oy=(Math.min(...ys)+Math.max(...ys))/2-H/2,n=2**z;
  let h='';
  for(let ty=Math.floor(oy/256);ty<=Math.floor((oy+H)/256);ty++)for(let tx=Math.floor(ox/256);tx<=Math.floor((ox+W)/256);tx++){
    if(ty<0||ty>=n)continue;const x=((tx%n)+n)%n;
    h+=`<img class="tl" alt="" loading="lazy" decoding="async" src="https://tile.openstreetmap.org/${z}/${x}/${ty}.png" style="left:${(tx*256-ox).toFixed(1)}px;top:${(ty*256-oy).toFixed(1)}px">`;
  }
  const P=p=>{const q=merc(p,z);return (q[0]-ox).toFixed(1)+','+(q[1]-oy).toFixed(1)};
  let sv='';
  routes.forEach((x,i)=>{
    const last=i===routes.length-1,pts=x.r.map(P).join(' ');
    sv+=`<polyline class="rt halo" points="${pts}"/><polyline class="rt${last?'':' old'}" points="${pts}"/>`;
  });
  const lr=routes[routes.length-1].r,[sx,sy]=P(lr[0]).split(','),[ex,ey]=P(lr[lr.length-1]).split(','),r=big?7:4;
  sv+=`<circle class="st" cx="${sx}" cy="${sy}" r="${r}"/><circle class="en${routes[routes.length-1].live?' live':''}" cx="${ex}" cy="${ey}" r="${r+1}"/>`;
  el.innerHTML=h+`<svg viewBox="0 0 ${W} ${H}">${sv}</svg>`+(big?'':'<span class="cr">© OSM</span>');
  el.querySelectorAll('img').forEach(i=>i.onerror=()=>i.remove()); // offline: just the plain background
}
function drawRoute(d,live){
  const routes=dayRoutes(d,live);
  drawMap($('hmap'),routes,live,false);
  $('hrouteCap').textContent=!routes.length?(live?'GPS aranıyor':'Yürüyüşü başlat'):(live?'Canlı':routes.length>1?routes.length+' rota':'Rota')+' · '+fmtM(routeMeters(routes));
  if(!$('mapSheet').hidden)openMap(true);
}
function openMap(refresh){
  const live=!!(timer&&cur===today()),routes=dayRoutes(day(cur),live);
  if(!routes.length&&!refresh){location.hash='#hareket';return}
  $('mapSheet').hidden=false;
  const when=cur===today()?'Bugün':parse(cur).toLocaleDateString('tr-TR',{day:'numeric',month:'long'});
  $('mpInfo').textContent=`${when} · ${routes.length} yürüyüş · ${fmtM(routeMeters(routes))}`+(live?' · şu an yürüyorsun':'')+(routes.length>1?' · kırmızı: son yürüyüş':'');
  drawMap($('bigmap'),routes,live,true);
  if(!refresh)$('mpClose').focus();
}
$('hroute').addEventListener('click',()=>openMap(false));
$('mpClose').addEventListener('click',()=>{$('mapSheet').hidden=true;$('hroute').focus()});
$('mapSheet').addEventListener('click',e=>{if(e.target===$('mapSheet'))$('mapSheet').hidden=true});
addEventListener('keydown',e=>{if(e.key==='Escape'&&!$('mapSheet').hidden)$('mapSheet').hidden=true});
$('avmode').addEventListener('click',e=>{
  const b=e.target.closest('[data-m]');if(!b)return;avMode=b.dataset.m;
  $('avmode').querySelectorAll('button').forEach(x=>x.setAttribute('aria-pressed',x===b));
  render();
});

/* ---------- food ---------- */
function mealAt(t){const h=t?+t.split(':')[0]:new Date().getHours();return h>=5&&h<11?'kahvalti':h>=11&&h<15?'ogle':h>=18&&h<22?'aksam':'ara'}
const mealNow=()=>mealAt('');
let meal=mealNow(),fkManual=false;
function setMeal(m){meal=m;$('meal').querySelectorAll('button').forEach(b=>b.setAttribute('aria-pressed',b.dataset.meal===m))}
$('meal').addEventListener('click',e=>{const b=e.target.closest('[data-meal]');if(b)setMeal(b.dataset.meal)});
function addFood(name,kcal){day(cur).foods.push({name,kcal,meal,t:cur===today()?nowHM():''});persist(cur);render()}
function renderFood(c){
  const d=day(cur);
  $('meals').innerHTML=Object.entries(MEALS).map(([m,label])=>{
    const items=d.foods.map((f,i)=>({f,i})).filter(x=>(x.f.meal||mealAt(x.f.t))===m);
    const sum=items.reduce((a,x)=>a+x.f.kcal,0);
    return `<div class="card mealcard"><h2>${label}<span>${fmt(sum)} kcal</span></h2>`+
      (items.length?`<ul>${items.map(({f,i})=>`<li><span class="n">${esc(f.name)}</span><span class="mut">${esc(f.t||'')}</span><span class="k">${fmt(f.kcal)}</span><button class="x" data-f="${i}" aria-label="${esc(f.name)} sil">×</button></li>`).join('')}</ul>`:`<div class="empty">Henüz bir şey yok.</div>`)+`</div>`;
  }).join('');
  $('ftot').textContent=fmt(c.eat)+' kcal'+(c.ok?` / hedef ${fmt(c.target+c.walk)}`:'');
}
const POPULAR=['simit','ekmek','yumurta','beyaz peynir','çay','türk kahvesi','mercimek çorbası','pilav','tavuk göğsü','kuru fasulye','ayran','elma','muz','döner dürüm','baklava'];
function previewFoods(){
  const txt=$('fn').value,items=F.splitFoods(txt).map(x=>F.calories(x,S.custom)).filter(Boolean);
  const typing=document.activeElement===$('fn')&&!/[,;\s]$/.test(txt);
  $('fprev').innerHTML=items.map((it,i)=>it.kcal==null
    ?(typing&&i===items.length-1?`<div class="mut"><span>${esc(it.label)}…</span><span>yazmaya devam et ya da aşağıdan seç</span></div>`:`<div class="no"><span>${esc(it.label)}</span><span>tanınmadı, kalorisini yaz</span></div>`)
    :`<div><span>${esc(it.label)}${it.food&&F.norm(it.food)!==F.norm(it.label)?` <span class="mut">(${esc(it.food)}${it.grams?', ≈'+fmt(it.grams)+' g':''})</span>`:''}</span><b>${fmt(it.kcal)} kcal</b></div>`).join('')
    +(items.length>1&&items.every(i=>i.kcal!=null)?`<div><span>Toplam</span><b>${fmt(items.reduce((a,i)=>a+i.kcal,0))} kcal</b></div>`:'');
  if(!fkManual){const ok=items.length&&items.every(i=>i.kcal!=null);$('fk').value=ok?items.reduce((a,i)=>a+i.kcal,0):''}
  renderChips(txt);
}
function renderChips(txt){
  const segs=F.splitFoods(txt),last=F.norm(segs.at(-1)||'').replace(/[\d.,\/]+/g,' ').trim();
  let list;
  if(!last)list=POPULAR.map(n=>F.FOOD_DB.find(f=>f.name===n)).filter(Boolean);
  else{
    const words=last.split(' ').filter(x=>x.length>1);
    const hit=n=>words.some(w=>n.split(' ').some(x=>x.startsWith(w)));
    list=F.FOOD_DB.map(f=>({f,sc:hit(f.names[0])?2:f.names.some(hit)?1:0})).filter(x=>x.sc).sort((a,b)=>b.sc-a.sc).slice(0,8).map(x=>x.f);
  }
  $('chips').innerHTML=list.map(f=>`<button type="button" data-q="${esc(f.name)}">${esc(f.name)} <span class="mut">1 ${esc(f.ul)}</span> ${fmt(Math.round(f.p*f.k/100))}</button>`).join('');
}
$('fn').addEventListener('input',previewFoods);
$('fk').addEventListener('input',()=>{fkManual=$('fk').value!==''});
$('fform').addEventListener('submit',e=>{
  e.preventDefault();
  const txt=$('fn').value.trim();if(!txt){$('fn').focus();return}
  const items=F.splitFoods(txt).map(x=>F.calories(x,S.custom)).filter(Boolean);
  if(fkManual&&$('fk').value!==''){
    const k=+$('fk').value;
    if(items.length===1&&items[0].kcal==null){
      const key=F.learnKey(txt),q=F.parseQty(F.norm(txt)).q;
      if(key){S.custom[key]={name:key,kcal:Math.round(k/q)};persist('meta')}
    }
    addFood(txt,k);
  }else{
    const ok=items.filter(i=>i.kcal!=null),no=items.filter(i=>i.kcal==null);
    ok.forEach(i=>day(cur).foods.push({name:i.label,kcal:i.kcal,meal,t:cur===today()?nowHM():''}));
    if(ok.length){persist(cur);render();toast(ok.length+' yemek eklendi')}
    if(no.length){$('fn').value=no.map(i=>i.label).join(', ');fkManual=false;previewFoods();$('fk').focus();return}
  }
  $('fn').value='';$('fk').value='';fkManual=false;previewFoods();
});
$('chips').addEventListener('click',e=>{
  const b=e.target.closest('[data-q]');if(!b)return;
  const name=b.dataset.q,segs=F.splitFoods($('fn').value);
  if(!segs.length){const it=F.calories(name,S.custom);addFood(name,it.kcal);toast(name+' eklendi');previewFoods();return}
  const lead=(segs.at(-1).match(/^\s*[\d.,\/]+\s*/)||[''])[0];
  segs[segs.length-1]=lead+name;$('fn').value=segs.join(', ');previewFoods();$('fn').focus();
});
$('meals').addEventListener('click',e=>{const b=e.target.closest('[data-f]');if(b){day(cur).foods.splice(+b.dataset.f,1);persist(cur);render()}});

/* ---------- movement ---------- */
function renderMove(c){
  const d=day(cur),kg=weightOn(cur)||70,cm=S.profile.cm||175,n=c.steps||0;
  $('stN').textContent=fmt(n);
  $('stSub').textContent=`adım · ${fmt(n*cm*0.415/100000,1)} km · ${fmt(stepKcal(n,kg))} kcal`;
  const pc=Math.min(100,n/STEP_GOAL*100);
  $('stBar').style.width=pc+'%';$('stBar').className=pc>=100?'done':'';$('stP').setAttribute('aria-valuenow',Math.round(pc));
  let info,btn='';
  if(NA){
    if(!NA.available())info='Bu telefonda adım sensörü yok. Yürüyüşleri aşağıdan kaydet.';
    else if(!NA.permitted()){info='Adımları saymak için "Fiziksel aktivite" izni gerekiyor.';btn='İzin ver'}
    else if(NA.batteryOk&&!NA.batteryOk()){info='Adımların her gün doğru güne yazılması için telefonun bu uygulamayı arka planda uyutmaması gerekiyor.';btn='Pil kısıtlamasını kaldır'}
    else info=`Adımlar her gün kendiliğinden sayılır ve o güne yazılır, uygulama kapalıyken de. Hedef ${fmt(STEP_GOAL)} adım.`;
  }else if(motion.on)info=motion.seen?'Adımlar kendiliğinden sayılıyor. Uygulama açık kalmalı.':'Adım sensörü bekleniyor…';
  else info=motion.fail||'Adım sensörü açılıyor…';
  $('stInfo').textContent=info;$('stBtn').hidden=!btn;$('stBtn').textContent=btn;
  $('wlist').innerHTML=d.walks.length?d.walks.map((x,i)=>`<li><span class="n">${fmt(x.min)} dk${x.km?' · '+fmt(x.km,1)+' km':''}</span><span class="mut">${esc(x.t||'')}</span><span class="k">${fmt(walkKcal(x,kg))} kcal · ≈ ${fmtG(walkKcal(x,kg)/KCAL_KG*1000)}</span><button class="x" data-w="${i}" aria-label="Yürüyüşü sil">×</button></li>`).join(''):'<li class="mut">Henüz yürüyüş yok.</li>';
  $('wtot').textContent=fmt(c.walk)+' kcal';
}
$('wlist').addEventListener('click',e=>{const b=e.target.closest('[data-w]');if(b){day(cur).walks.splice(+b.dataset.w,1);persist(cur);render()}});
$('wform').addEventListener('submit',e=>{
  e.preventDefault();
  const m=+$('wm').value,km=+$('wk').value||0;if(!(m>0)){$('wm').focus();return}
  day(cur).walks.push({min:m,km,met:+$('wp').value,t:cur===today()?nowHM():''});
  $('wm').value='';$('wk').value='';persist(cur);render();
});
// steps from the phone sensor (Android app) or motion sensor (browser)
function syncNative(){
  if(!NA)return;
  try{
    const h=JSON.parse(NA.history()||'{}');let ch=false;
    for(const [k,v] of Object.entries(h)){const d=day(k);if(d.steps!==v){d.steps=v;ch=true;persist(k)}}
    if(ch)render();
  }catch(e){}
}
const motion={on:false,seen:false,fail:'',f:9.8,peak:false,lastT:0,dirty:false};
function onMotion(e){
  const a=e.accelerationIncludingGravity;if(!a||a.x==null)return;
  motion.seen=true;motion.f+=(Math.hypot(a.x,a.y,a.z)-motion.f)*.25;
  const t=e.timeStamp||performance.now();
  if(!motion.peak&&motion.f>11.2&&t-motion.lastT>280){motion.peak=true;motion.lastT=t;const d=day(today());d.steps=(d.steps||0)+1;motion.dirty=true}
  else if(motion.peak&&motion.f<9.6)motion.peak=false;
}
function listenMotion(){addEventListener('devicemotion',onMotion);motion.on=true;motion.fail='';render();return new Promise(r=>setTimeout(()=>r(motion.seen),2000))}
async function startMotion(){
  if(motion.on)return;
  if(typeof DeviceMotionEvent==='undefined'){motion.fail='Bu cihazda hareket sensörü yok.';render();return}
  if(await listenMotion())return;
  removeEventListener('devicemotion',onMotion);motion.on=false;
  if(typeof DeviceMotionEvent.requestPermission==='function'){
    let ok;try{ok=await DeviceMotionEvent.requestPermission()}catch(e){ok=null}
    if(ok==='granted'&&await listenMotion())return;
    removeEventListener('devicemotion',onMotion);motion.on=false;
    if(ok==null){motion.fail='Ekrana ilk dokunuşta adım sayacı açılır.';render();addEventListener('pointerdown',()=>startMotion(),{once:true});return}
  }
  motion.fail='Bu ekranda adım sensörüne erişilemiyor. Telefon uygulamasında adımlar kendiliğinden sayılır.';render();
}
setInterval(()=>{if(motion.dirty){motion.dirty=false;persist(today());if(cur===today())render()}},1500);
$('stFixForm').addEventListener('submit',e=>{
  e.preventDefault();
  const n=Math.round(+$('stFixN').value);if(!($('stFixN').value!==''&&n>=0&&n<=100000)){$('stFixN').focus();return}
  day(cur).steps=n;persist(cur);
  if(NA&&NA.setSteps)try{NA.setSteps(cur,n)}catch(e){}
  $('stFix').open=false;$('stFixN').value='';render();toast('Adım sayısı düzeltildi');
});
$('stBtn').addEventListener('click',()=>{if(!NA)return;if(NA.permitted()&&NA.askBattery)NA.askBattery();else NA.requestPermission();setTimeout(render,1500);setTimeout(render,6000)});
document.addEventListener('visibilitychange',()=>{if(!document.hidden&&NA)render()});
if(NA){setInterval(syncNative,3000);document.addEventListener('visibilitychange',syncNative)}

// live walk: stopwatch, plus GPS distance where allowed
const TK=KEY+'-walk';
function haversine(a,b){const R=6371,r=x=>x*Math.PI/180,dl=r(b.lat-a.lat),dn=r(b.lon-a.lon);const h=Math.sin(dl/2)**2+Math.cos(r(a.lat))*Math.cos(r(b.lat))*Math.sin(dn/2)**2;return 2*R*Math.asin(Math.sqrt(h))}
// route: a point every ~8 m, at most 600 points (every other one is dropped when full)
function addRoutePoint(t,pt){
  const r=t.route||(t.route=[]),p=[+pt.lat.toFixed(5),+pt.lon.toFixed(5)],l=r[r.length-1];
  if(l&&haversine({lat:l[0],lon:l[1]},pt)<0.008)return;
  r.push(p);if(r.length>600)t.route=r.filter((_,i)=>i%2===0||i===r.length-1);
}
// phone app: a native service keeps recording the route with the screen off
const NT=!!(NA&&NA.canTrack);
function startWalk(saved){
  timer=saved||{start:Date.now(),km:0,last:null,gps:false,route:[],st0:day(today()).steps||0};
  try{localStorage.setItem(TK,JSON.stringify(timer))}catch(e){}
  if(NT){
    try{NA.startTrack(!saved)}catch(e){}
    timer.poll=setInterval(pullTrack,2000);
  }else if(navigator.geolocation){
    try{
      timer.watch=navigator.geolocation.watchPosition(p=>{
        if(!timer||p.coords.accuracy>40)return;
        const pt={lat:p.coords.latitude,lon:p.coords.longitude};
        if(timer.last){const d=haversine(timer.last,pt);if(d>0.005&&d<0.5)timer.km+=d}
        timer.last=pt;timer.gps=true;
        addRoutePoint(timer,pt);if(cur===today())heroStats(calc(cur));
        saveTimer();
      },()=>{},{enableHighAccuracy:true,maximumAge:5000});
    }catch(e){}
  }
  $('tbtn').textContent='Bitir ve kaydet';$('tbtn').className='pri';
  timer.iv=setInterval(tick,1000);tick();render();
}
function saveTimer(){try{localStorage.setItem(TK,JSON.stringify({...timer,watch:undefined,iv:undefined,poll:undefined}))}catch(e){}}
function pullTrack(){
  if(!timer)return;
  let t;try{t=JSON.parse(NA.trackState())}catch(e){return}
  if(!t||!t.start)return;
  const n=(t.route||[]).length,changed=n!==(timer.route||[]).length;
  timer.km=t.km||0;timer.route=t.route||[];timer.gps=!!t.gps;
  if(changed){saveTimer();if(cur===today())heroStats(calc(cur))}
}
// calories and grams of fat this walk burned so far
function liveWalk(){
  const s=(Date.now()-timer.start)/1000,kg=weightOn(today())||70;
  const st=Math.max(0,(day(today()).steps||0)-(timer.st0||0));
  const kcal=Math.max(timer.gps&&timer.km>0?0.5*kg*timer.km:2.8*kg*s/3600,stepKcal(st,kg));
  return {s,kcal,g:kcal/KCAL_KG*1000,st};
}
function tick(){
  if(!timer)return;
  const w=liveWalk(),s=Math.floor(w.s);
  $('tclock').textContent=String(Math.floor(s/60)).padStart(2,'0')+':'+String(s%60).padStart(2,'0');
  $('tinfo').textContent=(timer.gps?fmt(timer.km,2)+' km · ':'')+'~'+fmt(w.kcal)+' kcal · bu yürüyüşle ≈ '+fmtG(w.g)+' yağ yaktın';
  if(cur===today()&&s%5===0)heroStats(calc(cur));
}
function stopWalk(){
  clearInterval(timer.iv);clearInterval(timer.poll);
  if(timer.watch!=null)try{navigator.geolocation.clearWatch(timer.watch)}catch(e){}
  if(NT){try{const t=JSON.parse(NA.stopTrack());if(t&&t.start){timer.km=t.km||0;timer.route=t.route||[];timer.gps=!!t.gps}}catch(e){}}
  const lw=liveWalk();
  const min=Math.max(1,Math.round((Date.now()-timer.start)/60000)),k=today();
  const w={min,km:timer.gps?+timer.km.toFixed(2):0,met:3.8,t:new Date(timer.start).toLocaleTimeString('tr-TR',{hour:'2-digit',minute:'2-digit'})};
  if(lw.st)w.st=lw.st;
  if(timer.route&&timer.route.length>1)w.r=timer.route;
  day(k).walks.push(w);
  timer=null;try{localStorage.removeItem(TK)}catch(e){}
  $('tbtn').textContent='Yürüyüşü başlat';$('tbtn').className='rec';
  const kg=weightOn(k)||70,kcal=walkKcal(w,kg);
  $('tclock').textContent='00:00';$('tinfo').textContent=`${min} dakikalık yürüyüş kaydedildi${w.km?', '+fmt(w.km,1)+' km':''}: ~${fmt(kcal)} kcal, ≈ ${fmtG(kcal/KCAL_KG*1000)} yağ yaktın.`;
  cur=k;persist(k);render();
}
$('tbtn').addEventListener('click',()=>timer?stopWalk():startWalk());

/* ---------- water & weigh-in ---------- */
$('wPlus').addEventListener('click',()=>{const d=day(cur);d.water=(d.water||0)+1;persist(cur);render();if(d.water===waterGoal())toast('Günlük su hedefine ulaştın')});
$('wMinus').addEventListener('click',()=>{const d=day(cur);d.water=Math.max(0,(d.water||0)-1);persist(cur);render()});
function saveWeight(k,kg){
  S.weights=S.weights.filter(x=>x.d!==k);S.weights.push({d:k,kg});S.weights.sort((a,b)=>a.d<b.d?-1:1);
  persist('meta');
}
$('qwForm').addEventListener('submit',e=>{
  e.preventDefault();
  const kg=+$('qw').value;if(!(kg>20&&kg<400)){$('qwMsg').textContent='Geçerli bir kilo gir.';return}
  const prev=weightOn(shift(cur,-1));
  saveWeight(cur,kg);$('qw').blur();render();
  toast(prev?`Kaydedildi: dünden ${sgn(kg-prev)}`:'Kaydedildi');
});

/* ---------- history ---------- */
function renderHistory(){
  const w=weightOn(today()),g=+S.profile.goal;
  $('sW').textContent=w?fmt(w,1)+' kg':'–';
  $('sT').textContent=S.weights.length>1?sgn(S.weights.at(-1).kg-S.weights[0].kg):'–';
  $('sG').textContent=w&&g?fmt(Math.abs(w-g),1)+' kg':'–';
  // week
  const days=Array.from({length:7},(_,i)=>shift(today(),i-6));
  const vals=days.map(k=>{const c=calc(k);return {k,eat:c.eat,tgt:c.ok?c.target+c.walk:null,steps:c.steps||0}});
  const max=Math.max(1,...vals.map(v=>Math.max(v.eat,v.tgt||0)));
  $('week').innerHTML=vals.map(v=>`<div class="d"><b>${v.eat?fmt(v.eat/1000,1)+'k':'–'}</b><div class="col"><i class="${v.tgt&&v.eat>v.tgt?'over':''}" style="height:${v.eat/max*100}%"></i>${v.tgt?`<s style="bottom:${v.tgt/max*100}%"></s>`:''}</div>${parse(v.k).toLocaleDateString('tr-TR',{weekday:'short'})}</div>`).join('');
  const logged=vals.filter(v=>v.eat);
  const steps=vals.reduce((a,v)=>a+v.steps,0);
  const p=projection();
  $('weekNote').textContent=(logged.length?`Kalori girdiğin ${logged.length} günde ortalama ${fmt(logged.reduce((a,v)=>a+v.eat,0)/logged.length)} kcal yedin. `:'Bu hafta yemek kaydı yok. ')+
    `Haftalık toplam ${fmt(steps)} adım.`+(p?` Böyle devam edersen 30 gün sonra yaklaşık ${fmt(p.kg,1)} kg olursun.`:'')+' Kesikli çizgi günlük hedefin.';
  // movement per day: steps, distance and calories burned by moving
  const cm=S.profile.cm||175;
  $('weekMove').innerHTML='<tr><th>Gün</th><th>Adım</th><th>Mesafe</th><th>Yakılan</th></tr>'+days.slice().reverse().map(k=>{
    const c=calc(k),d=day(k),km=Math.max(d.walks.reduce((a,w)=>a+(w.km||0),0),(c.steps||0)*cm*0.415/100000);
    const nm=k===today()?'Bugün':parse(k).toLocaleDateString('tr-TR',{weekday:'short',day:'numeric',month:'short'});
    return `<tr><td>${nm}</td><td>${c.steps?fmt(c.steps):'–'}</td><td>${km?fmtM(km*1000):'–'}</td><td>${c.walk?fmt(c.walk)+' kcal':'–'}</td></tr>`;
  }).join('');
  if(!$('v-gecmis').hidden)drawChart();
}
function drawChart(){
  const svg=$('chart'),W=svg.clientWidth||320,H=190,P=30;
  const pts=S.weights.slice(-90);
  if(pts.length<2){svg.innerHTML=`<text x="${W/2}" y="${H/2}" text-anchor="middle" fill="currentColor" opacity=".6" font-size="14">İki farklı günde tartılınca grafik çıkar.</text>`;$('chartNote').textContent='';return}
  const g=+S.profile.goal;
  const t0=parse(pts[0].d).getTime(),t1=parse(pts.at(-1).d).getTime();
  const ks=pts.map(p=>p.kg).concat(g?[g]:[]),lo=Math.min(...ks)-.5,hi=Math.max(...ks)+.5;
  const X=p=>P+(parse(p.d).getTime()-t0)/Math.max(t1-t0,1)*(W-P*2),Y=v=>14+(hi-v)/(hi-lo)*(H-44);
  const line=pts.map((p,i)=>(i?'L':'M')+X(p).toFixed(1)+','+Y(p.kg).toFixed(1)).join('');
  const last=pts.at(-1),d=s=>parse(s).toLocaleDateString('tr-TR',{day:'numeric',month:'short'});
  svg.innerHTML=(g?`<line x1="${P}" x2="${W-P}" y1="${Y(g)}" y2="${Y(g)}" stroke="#0f7a3d" stroke-width="2" stroke-dasharray="6 5"/><text x="${W-P}" y="${Y(g)-6}" text-anchor="end" font-size="13" fill="#0f7a3d">hedef ${fmt(g,1)}</text>`:'')+
    `<path d="${line}" fill="none" stroke="currentColor" stroke-width="2.5"/>`+
    pts.map(p=>`<circle cx="${X(p)}" cy="${Y(p.kg)}" r="3.5" fill="currentColor"/>`).join('')+
    `<circle cx="${X(last)}" cy="${Y(last.kg)}" r="6" fill="#e8251a"/>`+
    `<text x="${P}" y="${H-6}" font-size="13" fill="currentColor" opacity=".7">${d(pts[0].d)}</text>`+
    `<text x="${W-P}" y="${H-6}" font-size="13" text-anchor="end" fill="currentColor" opacity=".7">${d(last.d)} · ${fmt(last.kg,1)} kg</text>`;
  $('chartNote').textContent=`${pts.length} tartı kaydı.`;
}
new ResizeObserver(()=>{if(!$('v-gecmis').hidden)drawChart()}).observe($('chart'));

/* ---------- profile ---------- */
function swatches(el,list,cur,onPick){
  el.innerHTML=list.map(c=>`<button type="button" style="background:${c}" data-c="${c}" aria-label="Renk ${c}" aria-pressed="${c===cur}"></button>`).join('');
  el.onclick=e=>{const b=e.target.closest('[data-c]');if(!b)return;el.querySelectorAll('button').forEach(x=>x.setAttribute('aria-pressed',x===b));onPick(b.dataset.c)};
}
function look(){return Object.assign({skin:SKINS[1],hair:HAIRS[0],shirt:SHIRTS[0],beard:false},S.profile.look)}
function setLook(k,v){S.profile.look=Object.assign(look(),{[k]:v});persist('meta');render()}
function fillProfile(){
  const p=S.profile;
  $('ph').value=p.cm??'';$('pa').value=p.age??'';$('ps').value=p.sex||'e';$('pl').value=p.act||'1.2';
  $('pg').value=p.goal??'';$('pr').value=p.rate||'0.5';
  const L=look();
  swatches($('lkSkin'),SKINS,L.skin,c=>setLook('skin',c));
  swatches($('lkHair'),HAIRS,L.hair,c=>setLook('hair',c));
  swatches($('lkShirt'),SHIRTS,L.shirt,c=>setLook('shirt',c));
  $('lkBeard').checked=!!L.beard;
  goalInfo();fillReminders();
}
function goalInfo(){
  const kg=weightOn(today()),t=kg&&dailyTarget(kg),g=+S.profile.goal;
  $('goalInfo').textContent=!t?'Kilo, boy ve yaşın girilince hedef hesaplanır.':
    t.mode==='koru'?`Günlük ${fmt(t.target)} kcal ile kilonu korursun.`:
    `Günlük hedefin ${fmt(t.target)} kcal. Bu hızla ${fmt(Math.abs(kg-g),1)} kg yaklaşık ${fmt(Math.ceil(Math.abs(kg-g)/(+S.profile.rate||.5)))} haftada ${t.mode==='ver'?'verilir':'alınır'}.`;
}
$('lkBeard').addEventListener('change',()=>setLook('beard',$('lkBeard').checked));
[['ph','cm'],['pa','age'],['ps','sex'],['pl','act'],['pg','goal'],['pr','rate']].forEach(([id,k])=>$(id).addEventListener('change',()=>{
  const v=$(id).value;S.profile[k]=['sex','act','rate'].includes(k)?v:(+v||null);persist('meta');goalInfo();render();
}));

/* ---------- reminders (Android app) ---------- */
function fillReminders(){
  if(!has('setReminders'))return;
  $('remCard').hidden=false;
  const r=Object.assign({w:false,wt:'08:00',su:false},S.profile.rem);
  $('remW').checked=r.w;$('remWt').value=r.wt;$('remSu').checked=r.su;
}
function saveReminders(){
  S.profile.rem={w:$('remW').checked,wt:$('remWt').value||'08:00',su:$('remSu').checked};persist('meta');
  try{NA.setReminders(JSON.stringify(S.profile.rem));$('remMsg').textContent=S.profile.rem.w||S.profile.rem.su?'Hatırlatmalar kuruldu.':'Hatırlatmalar kapalı.'}catch(e){$('remMsg').textContent='Hatırlatma kurulamadı.'}
}
['remW','remWt','remSu'].forEach(id=>$(id).addEventListener('change',saveReminders));

/* ---------- backup ---------- */
function backupText(){return JSON.stringify({app:'kilo-takibi',v:1,saved:new Date().toISOString(),data:S})}
const backupName=()=>'kilo-takibi-yedek-'+today()+'.json';
$('bkSave').addEventListener('click',()=>{
  const txt=backupText();
  if(has('exportBackup')){NA.exportBackup(txt,backupName());$('bkMsg').textContent='Kaydedilecek yeri seç.';return}
  try{
    const a=document.createElement('a');a.href=URL.createObjectURL(new Blob([txt],{type:'application/json'}));a.download=backupName();
    document.body.append(a);a.click();a.remove();
    $('bkMsg').textContent='Yedek dosyası indirildi. İndirme olmadıysa "Yedeği kopyala"yı kullan.';
  }catch(e){$('bkMsg').textContent='Bu ekranda dosya kaydedilemiyor, "Yedeği kopyala"yı kullan.'}
});
$('bkCopy').addEventListener('click',async()=>{
  try{await navigator.clipboard.writeText(backupText());$('bkMsg').textContent='Yedek kopyalandı. Kendine mesaj olarak gönderip saklayabilirsin.'}
  catch(e){$('bkPaste').open=true;$('bkText').value=backupText();$('bkText').select();$('bkMsg').textContent='Kopyalanamadı: metin aşağıda, seçip kendin kopyala.'}
});
$('bkLoad').addEventListener('click',()=>$('bkFile').click());
$('bkFile').addEventListener('change',async()=>{const f=$('bkFile').files[0];if(f)restore(await f.text());$('bkFile').value=''});
$('bkPasteGo').addEventListener('click',()=>restore($('bkText').value));
// Android: the app hands a chosen file's text back here
window.kiloRestore=txt=>restore(txt);
window.kiloBackupSaved=ok=>{$('bkMsg').textContent=ok?'Yedek dosyası kaydedildi.':'Yedek kaydedilemedi.'};
async function restore(txt){
  let o;try{o=JSON.parse(txt)}catch(e){$('bkMsg').textContent='Bu bir yedek dosyası değil.';toast('Bu bir yedek dosyası değil.');return}
  const d=o&&o.app==='kilo-takibi'?o.data:null;
  if(!d||!d.days||!Array.isArray(d.weights)){$('bkMsg').textContent='Bu bir Kilo takibi yedeği değil.';toast('Bu bir Kilo takibi yedeği değil.');return}
  const n=Object.keys(d.days).length;
  if(!await ask('Yedek geri yüklensin mi?',`${o.saved?new Date(o.saved).toLocaleDateString('tr-TR')+' tarihli ':''}yedekte ${d.weights.length} tartı ve ${n} günlük kayıt var. Şu anki kayıtların bununla değişecek.`,'Geri yükle'))return;
  S={profile:d.profile||{},weights:d.weights,days:d.days,custom:d.custom||{}};
  persistAll();fillProfile();render();$('onb').hidden=true;
  $('bkMsg').textContent='Yedek geri yüklendi.';toast('Yedek geri yüklendi');
}

/* ---------- onboarding ---------- */
let ostep=0;
function maybeOnboard(){
  if(S.profile.cm&&S.weights.length)return;
  $('oW').value=weightOn(today())||'';$('oH').value=S.profile.cm||'';$('oA').value=S.profile.age||'';$('oS').value=S.profile.sex||'e';
  const L=look();
  swatches($('oSkin'),SKINS,L.skin,c=>setLook('skin',c));
  swatches($('oHair'),HAIRS,L.hair,c=>setLook('hair',c));
  $('oBeard').onchange=()=>setLook('beard',$('oBeard').checked);
  ostep=0;onbShow();$('onb').hidden=false;
}
function onbShow(){
  document.querySelectorAll('.ostep').forEach(s=>s.hidden=+s.dataset.s!==ostep);
  $('onbDots').querySelectorAll('i').forEach((d,i)=>d.classList.toggle('on',i<=ostep));
  $('onbBack').hidden=!ostep;$('onbNext').textContent=ostep===2?'Başla':'Devam';$('onbErr').textContent='';
  if(ostep===1){const kg=+$('oW').value;if(!$('oG').value)$('oG').value=Math.round(Math.min(kg,(+$('oH').value/100)**2*24.5));oInfo()}
}
function oInfo(){
  const kg=+$('oW').value,g=+$('oG').value,cm=+$('oH').value,bmi=kg/((cm/100)**2);
  $('oInfo').textContent=g&&cm?`Şu anki vücut kitle indeksin ${fmt(bmi,1)}. Hedef kilonda ${fmt(g/((cm/100)**2),1)} olur (sağlıklı aralık 18,5–25).`:'';
}
['oG','oR'].forEach(id=>$(id).addEventListener('input',oInfo));
$('onbBack').addEventListener('click',()=>{ostep--;onbShow()});
$('onbRestore').addEventListener('click',()=>$('bkFile').click());
$('onbNext').addEventListener('click',()=>{
  if(ostep===0){
    const kg=+$('oW').value,cm=+$('oH').value,age=+$('oA').value;
    if(!(kg>20&&kg<400)||!(cm>100&&cm<250)||!(age>9&&age<111)){$('onbErr').textContent='Kilo, boy ve yaşını gir.';return}
    S.profile.cm=cm;S.profile.age=age;S.profile.sex=$('oS').value;saveWeight(today(),kg);
  }
  if(ostep===1){S.profile.goal=+$('oG').value||null;S.profile.rate=$('oR').value;S.profile.act=$('oL').value}
  if(ostep===2){$('onb').hidden=true;persist('meta');fillProfile();render();toast('Hazırsın! İlk yemeğini Yemek sekmesinden ekle.');return}
  persist('meta');ostep++;onbShow();render();
});

/* ---------- Android widget summary ---------- */
let lastSum='';
function nativeSummary(){
  if(!has('setSummary'))return;
  const c=calc(today());
  const s=JSON.stringify({g:c.ok?Math.round(c.g):null,eat:Math.round(c.eat),left:c.ok?Math.round(c.target+c.walk-c.eat):null,water:water(today()),wg:waterGoal()});
  if(s!==lastSum){lastSum=s;try{NA.setSummary(s)}catch(e){}}
}

/* ---------- start ---------- */
$('prev').addEventListener('click',()=>{cur=shift(cur,-1);render()});
$('next').addEventListener('click',()=>{if(cur<today()){cur=shift(cur,1);render()}});
let lastToday=today();
setInterval(()=>{if(document.hidden)return;const t=today();if(t!==lastToday){if(cur===lastToday)cur=t;lastToday=t}render()},60000);

loadLocal();
const stage=$('stage');
if(window.Avatar3D&&window.Avatar3D.mount(stage))Avatar=window.Avatar3D;else Avatar.mount(stage);
setMeal(meal);fillProfile();render();show(location.hash.slice(1));previewFoods();
try{const w=JSON.parse(localStorage.getItem(TK)||'null');if(w?.start)startWalk({...w,last:null})}catch(e){}
syncNative();
if(!NA)startMotion();
maybeOnboard();
connect();
if('serviceWorker' in navigator&&(location.protocol==='https:'||location.hostname==='localhost')&&!window.claude&&!NA)navigator.serviceWorker.register('sw.js').catch(()=>{});
}
