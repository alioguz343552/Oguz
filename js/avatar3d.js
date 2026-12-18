// 3D karakter (three.js). Avatar3D.mount(el) WebGL yoksa false döner; o zaman 2D karakter kullanılır.
// Vücut iki hal arasında yumuşak geçer: zayıf (f=0) ve kilolu (f=1). Göbek öne doğru çıkar.
(function(){
if(!window.THREE)return;
const T=THREE;
const still=matchMedia('(prefers-reduced-motion: reduce)');
const st={f:.3,tf:.3,hs:1,ths:1,f0:null,mood:0,walking:false,walk:0,spin:0,drag:null,lastDrag:0,lt:0,ph:0,
  look:{skin:'#e7b08a',hair:'#2b1d14',shirt:'#e8251a',beard:false}};
let R,scene,cam,el,raf=0,ro,parts={};

/* ----- body shapes ----- */
// torso profile: [height, slim radius, heavy radius, belly push forward when heavy]
const TORSO=[[0.98,.155,.225,0],[1.02,.150,.245,.02],[1.08,.148,.270,.06],[1.14,.152,.285,.09],[1.20,.160,.280,.08],[1.27,.172,.265,.05],[1.34,.182,.250,.02],[1.40,.188,.240,0],[1.45,.170,.215,0],[1.49,.110,.140,0],[1.51,.060,.085,0]];
const HEAD=[[-.135,.000,.000,0],[-.128,.030,.060,0],[-.112,.062,.098,.02],[-.085,.083,.112,.01],[-.05,.094,.116,0],[-.01,.099,.115,0],[.03,.101,.111,0],[.07,.095,.102,0],[.10,.077,.082,0],[.12,.046,.049,0],[.132,.000,.000,0]];
const HIPS=[[0.735,.000,.000,0],[0.74,.150,.215,0],[0.79,.168,.235,0],[0.86,.172,.250,0],[0.94,.165,.245,.01],[1.00,.156,.232,.02]];
function bodyGeo(prof,heavy,depth){
  const pts=prof.map(p=>new T.Vector2(heavy?p[2]:p[1],p[0]));
  const g=new T.LatheGeometry(pts,40);
  const pos=g.attributes.position;
  for(let i=0;i<pos.count;i++){
    const x=pos.getX(i),y=pos.getY(i),z=pos.getZ(i);
    // flatten front-to-back, then push the belly forward
    let nz=z*depth;
    if(z>0){
      let push=0;for(let j=0;j<prof.length-1;j++){const a=prof[j],b=prof[j+1];if(y>=a[0]&&y<=b[0]){const t=(y-a[0])/(b[0]-a[0]);push=(a[3]+(b[3]-a[3])*t)*(heavy?1:0)}}
      nz+=push*(z/Math.max(.001,Math.hypot(x,z)))**2;
    }
    pos.setZ(i,nz);
  }
  g.computeVertexNormals();
  return g;
}
function morphBody(prof,d0,d1){
  const g=bodyGeo(prof,false,d0),h=bodyGeo(prof,true,d1);
  g.morphAttributes.position=[h.attributes.position];
  g.morphAttributes.normal=[h.attributes.normal];
  return g;
}

/* ----- materials ----- */
const mat=c=>new T.MeshStandardMaterial({color:c,roughness:.75,metalness:0});
const M={};
function makeMaterials(){
  M.skin=mat(st.look.skin);M.hair=mat(st.look.hair);M.shirt=mat(st.look.shirt);
  M.shorts=mat('#1f2b3b');M.shoe=mat('#f4f4f2');M.sole=mat('#2a2a2a');M.eye=mat('#1c1c1c');M.white=mat('#ffffff');
  M.mouth=mat('#7a2e1e');M.cheek=new T.MeshStandardMaterial({color:'#e88d7a',transparent:true,opacity:.0,roughness:.9});
  M.ghost=new T.MeshBasicMaterial({color:'#ffffff',transparent:true,opacity:.14,depthWrite:false});
}
function setLook(l){
  Object.assign(st.look,l);
  if(!M.skin)return;
  M.skin.color.set(st.look.skin);M.hair.color.set(st.look.hair);M.shirt.color.set(st.look.shirt);
  if(parts.beard)parts.beard.visible=!!st.look.beard;
  if(H.mSkin){H.mSkin.color.set(st.look.skin);H.mHair.color.set(st.look.hair);H.mShirt.color.set(st.look.shirt)}
  if(H.beard)H.beard.visible=!!st.look.beard;
}

/* ----- build the man ----- */
function capsule(r,len,m){const g=new T.CapsuleGeometry(r,len,6,16);const x=new T.Mesh(g,m);return x}
function build(){
  makeMaterials();
  const man=new T.Group();parts.man=man;
  // torso (shirt) and hips (shorts) with slim→heavy morph
  parts.torso=new T.Mesh(morphBody(TORSO,.66,.86),M.shirt);
  parts.hips=new T.Mesh(morphBody(HIPS,.70,.86),M.shorts);
  parts.ghost=new T.Mesh(parts.torso.geometry,M.ghost);parts.ghost.scale.set(1.002,1.002,1.002);
  man.add(parts.torso,parts.hips,parts.ghost);
  // collar line
  parts.collar=new T.Mesh(new T.TorusGeometry(.068,.012,8,24),M.shirt);parts.collar.rotation.x=Math.PI/2;parts.collar.position.y=1.5;man.add(parts.collar);
  // neck
  parts.neck=new T.Mesh(new T.CylinderGeometry(.055,.062,.12,20),M.skin);parts.neck.position.y=1.55;man.add(parts.neck);
  // head
  const head=new T.Group();head.position.y=1.68;parts.head=head;man.add(head);
  parts.skull=new T.Mesh(morphBody(HEAD,.98,1),M.skin);head.add(parts.skull);
  // face features sit on a group that moves forward as the face gets fuller
  const face=new T.Group();parts.face=face;head.add(face);
  // hair: cap over the top and back
  const hairG=new T.SphereGeometry(.112,32,20,0,Math.PI*2,0,Math.PI*.52);
  parts.hairTop=new T.Mesh(hairG,M.hair);parts.hairTop.scale.set(.97,1.12,1.06);parts.hairTop.position.y=.012;parts.hairTop.rotation.x=-.32;head.add(parts.hairTop);
  parts.hairBack=new T.Mesh(new T.SphereGeometry(.104,24,16,Math.PI*.15,Math.PI*.7,Math.PI*.3,Math.PI*.45),M.hair);parts.hairBack.rotation.y=Math.PI;parts.hairBack.scale.set(1,1.1,1.05);head.add(parts.hairBack);
  // ears
  parts.ears=[];for(const s of[-1,1]){const e=new T.Mesh(new T.SphereGeometry(.024,12,10),M.skin);e.scale.set(.55,1,.8);e.position.set(s*.098,-.005,0);head.add(e);parts.ears.push(e)}
  // eyes
  parts.eyes=[];
  for(const s of[-1,1]){
    const w=new T.Mesh(new T.SphereGeometry(.018,16,12),M.white);w.position.set(s*.038,.015,.088);w.scale.set(1,1,.5);face.add(w);
    const p=new T.Mesh(new T.SphereGeometry(.011,12,10),M.eye);p.position.set(s*.038,.014,.097);face.add(p);
    const b=new T.Mesh(new T.BoxGeometry(.04,.008,.01),M.hair);b.position.set(s*.04,.048,.09);b.rotation.z=s*-.12;face.add(b);
    parts.eyes.push(w,p);
  }
  // nose
  const nose=new T.Mesh(new T.SphereGeometry(.018,12,10),M.skin);nose.scale.set(.8,1,1.2);nose.position.set(0,-.02,.1);face.add(nose);
  // cheeks (show when heavier)
  parts.cheeks=[];
  for(const s of[-1,1]){const c=new T.Mesh(new T.SphereGeometry(.03,14,10),M.cheek);c.scale.set(.9,.6,.25);c.position.set(s*.062,-.03,.076);face.add(c);parts.cheeks.push(c)}
  // mouth: an arc that smiles or frowns
  parts.mouth=new T.Mesh(new T.TorusGeometry(.03,.0055,8,20,Math.PI),M.mouth);parts.mouth.position.set(0,-.058,.096);face.add(parts.mouth);
  // beard
  parts.beard=new T.Mesh(new T.SphereGeometry(.1,28,18,0,Math.PI*2,Math.PI*.5,Math.PI*.42),M.hair);
  parts.beard.scale.set(1.02,1.1,1.08);parts.beard.position.set(0,-.02,.006);parts.beard.visible=!!st.look.beard;head.add(parts.beard);

  // arms: shoulder → elbow → hand
  parts.arms=[];
  for(const s of[-1,1]){
    const sh=new T.Group();sh.position.set(s*.2,1.43,0);man.add(sh);
    const sleeve=capsule(1,1,M.shirt);sleeve.position.y=-.06;sh.add(sleeve);
    const up=capsule(1,1,M.skin);up.position.y=-.15;sh.add(up);
    const elbow=new T.Group();elbow.position.y=-.3;sh.add(elbow);
    const fore=capsule(1,1,M.skin);fore.position.y=-.13;elbow.add(fore);
    const hand=new T.Mesh(new T.SphereGeometry(.045,16,12),M.skin);hand.scale.set(.8,1.15,.6);hand.position.y=-.29;elbow.add(hand);
    parts.arms.push({s,sh,sleeve,up,elbow,fore,hand});
  }
  // legs: hip → knee → foot
  parts.legs=[];
  for(const s of[-1,1]){
    const hip=new T.Group();hip.position.set(s*.09,.86,0);man.add(hip);
    const thigh=capsule(1,1,M.skin);thigh.position.y=-.2;hip.add(thigh);
    const short=new T.Mesh(new T.CylinderGeometry(1,.92,1,20),M.shorts);short.position.y=-.1;hip.add(short);
    const knee=new T.Group();knee.position.y=-.41;hip.add(knee);
    const shin=capsule(1,1,M.skin);shin.position.y=-.19;knee.add(shin);
    const foot=new T.Group();foot.position.y=-.4;knee.add(foot);
    const shoe=new T.Mesh(new T.CapsuleGeometry(.05,.13,6,14),M.shoe);shoe.rotation.x=Math.PI/2;shoe.position.set(0,-.02,.05);shoe.scale.set(1.05,1,.75);foot.add(shoe);
    const sole=new T.Mesh(new T.BoxGeometry(.1,.018,.24),M.sole);sole.position.set(0,-.058,.05);foot.add(sole);
    parts.legs.push({s,hip,thigh,short,knee,shin,foot});
  }
  // soft round shadow on the floor
  const cv=document.createElement('canvas');cv.width=cv.height=128;const cx=cv.getContext('2d');
  const gr=cx.createRadialGradient(64,64,4,64,64,62);gr.addColorStop(0,'rgba(0,0,0,.55)');gr.addColorStop(1,'rgba(0,0,0,0)');cx.fillStyle=gr;cx.fillRect(0,0,128,128);
  parts.shadow=new T.Mesh(new T.PlaneGeometry(1,1),new T.MeshBasicMaterial({map:new T.CanvasTexture(cv),transparent:true,depthWrite:false}));
  parts.shadow.rotation.x=-Math.PI/2;parts.shadow.position.y=.002;
  scene.add(parts.shadow);
  scene.add(man);
}

/* ----- per-frame shape and motion ----- */
function shape(f,t){
  const p=parts;
  p.torso.morphTargetInfluences[0]=f;p.hips.morphTargetInfluences[0]=f;
  p.ghost.visible=st.f0!=null;if(st.f0!=null)p.ghost.morphTargetInfluences[0]=st.f0;
  const br=still.matches?0:Math.sin(t*1.8)*.012;
  p.torso.scale.set(1+br,1,1+br*1.4);
  p.neck.scale.set(1+.45*f,1,1+.45*f);
  p.collar.scale.set(1+.45*f,1+.45*f,1);
  p.skull.morphTargetInfluences[0]=f;
  p.face.position.z=.022*f;p.face.scale.set(1+.08*f,1,1);
  p.ears.forEach((e,i)=>e.position.x=(i?1:-1)*(.098+.017*f));
  p.hairTop.scale.set(.97+.08*f,1.12,1.06+.06*f);p.hairBack.scale.set(1+.1*f,1.1,1.05+.08*f);
  M.cheek.opacity=Math.max(0,Math.min(.5,(f-.2)*1.2));
  p.cheeks.forEach((c,i)=>c.position.x=(i?1:-1)*(.06+.006*f));
  const shx=.195+.07*f;
  for(const a of p.arms){
    a.sh.position.x=a.s*shx;
    const ur=.044+.03*f,fr=.036+.022*f;
    a.up.scale.set(ur,ur,ur);a.up.geometry=capGeo(.24/ur);
    a.fore.scale.set(fr,fr,fr);a.fore.geometry=capGeo(.22/fr);
    const sr=ur+.014;a.sleeve.scale.set(sr,sr,sr);a.sleeve.geometry=capGeo(.07/sr);
    a.hand.scale.set(.8+.2*f,1.15,.6+.2*f);
  }
  for(const l of p.legs){
    l.hip.position.x=l.s*(.085+.055*f);
    const tr=.072+.05*f,cr=.052+.03*f;
    l.thigh.scale.set(tr,tr,tr);l.thigh.geometry=capGeo(.36/tr);
    l.shin.scale.set(cr,cr,cr);l.shin.geometry=capGeo(.34/cr);
    l.short.scale.set(tr+.014,.16,tr+.014);
  }
  p.shadow.scale.set(.7+.35*f,.45+.25*f,1);
}
// capsule geometries cached by length/radius ratio (so a scaled capsule keeps round ends)
const capCache=new Map();
function capGeo(ratio){const k=Math.round(ratio*4)/4;if(!capCache.has(k))capCache.set(k,new T.CapsuleGeometry(1,k,6,16));return capCache.get(k)}

function motion(t,dt){
  const p=parts,mv=!still.matches;
  st.walk+=((st.walking&&mv?1:0)-st.walk)*Math.min(1,dt*4);
  st.ph+=dt*7*st.walk;
  const w=st.walk,ph=st.ph,f=st.f;
  for(const l of p.legs){
    const ph2=ph+(l.s>0?Math.PI:0);
    l.hip.rotation.x=Math.sin(ph2)*.45*w;
    l.knee.rotation.x=Math.max(0,Math.sin(ph2+1.4))*.85*w;
    l.foot.rotation.x=-Math.sin(ph2)*.2*w;
  }
  for(const a of p.arms){
    const ph2=ph+(a.s>0?0:Math.PI);
    a.sh.rotation.x=Math.sin(ph2)*.4*w;
    a.sh.rotation.z=a.s*(.06+.28*f);
    a.elbow.rotation.x=-(.12+.35*w*(.5+.5*Math.sin(ph2)));
  }
  p.man.position.y=Math.abs(Math.sin(ph))*.025*w;
  p.head.rotation.y=mv?Math.sin(t*.5)*.08:0;
  // blink every few seconds
  const blink=mv&&(t%4.2)<.12;
  p.eyes.forEach(e=>e.scale.y=blink?.12:1);
  // mouth: smile / neutral / frown
  const m=st.mood;
  p.mouth.rotation.z=m<0?0:Math.PI;
  p.mouth.position.y=m<0?-.072:-.052;
  p.mouth.scale.set(m>0?1.25:m<0?.8:.95,m>0?1.1:m<0?.6:.55,1);
}


/* ----- realistic man (MakeHuman CC0 model in models/man.*) ----- */
// Loaded after the simple figure is on screen; the simple figure stays if loading fails.
const H={};
const BASE=(document.currentScript&&document.currentScript.src)||location.href;
function loadHuman(){
  const u=n=>new URL('../models/'+n,BASE).href;
  Promise.all([fetch(u('man.json')).then(r=>{if(!r.ok)throw 0;return r.json()}),fetch(u('man.bin')).then(r=>{if(!r.ok)throw 0;return r.arrayBuffer()})
      // some hosts do not serve .bin files: the same bytes as base64 text
      .catch(()=>fetch(u('man.b64.txt')).then(r=>{if(!r.ok)throw 0;return r.text()}).then(t=>Uint8Array.from(atob(t.trim()),c=>c.charCodeAt(0)).buffer))])
    .then(([meta,buf])=>{buildHuman(meta,buf,u);kick()}).catch(()=>{});
}
function geoFrom(meta,m,buf){
  const g=new T.BufferGeometry(),n=m.count;
  const pos=new Float32Array(buf,m.pos,n*3);
  g.setAttribute('position',new T.BufferAttribute(pos,3));
  if(m.rgba!=null)g.setAttribute('color',new T.BufferAttribute(new Uint8Array(buf,m.rgba,n*4),4,true));
  if(m.uv!=null)g.setAttribute('uv',new T.BufferAttribute(new Float32Array(buf,m.uv,n*2),2));
  g.setAttribute('skinIndex',new T.Uint16BufferAttribute(new Uint8Array(buf,m.skinIndex,n*4),4));
  g.setAttribute('skinWeight',new T.BufferAttribute(new Uint8Array(buf,m.skinWeight,n*4),4,true));
  g.setIndex(new T.BufferAttribute(m.index32?new Uint32Array(buf,m.index,m.indexCount):new Uint16Array(buf,m.index,m.indexCount),1));
  m.groups.forEach((gr,i)=>g.addGroup(gr.start,gr.count,i));
  g.computeVertexNormals();
  const baseN=g.attributes.normal.array;
  g.morphAttributes.position=[];g.morphAttributes.normal=[];
  for(const k of meta.morphs){
    const q=new Int16Array(buf,m[k],n*3),d=new Float32Array(n*3);
    for(let i=0;i<d.length;i++)d[i]=q[i]*meta.deltaScale;
    // normals of the morphed shape, stored as a difference too
    const t=new T.BufferGeometry(),abs=new Float32Array(n*3);
    for(let i=0;i<abs.length;i++)abs[i]=pos[i]+d[i];
    t.setAttribute('position',new T.BufferAttribute(abs,3));t.setIndex(g.index);t.computeVertexNormals();
    const tn=t.attributes.normal.array,dn=new Float32Array(n*3);
    for(let i=0;i<dn.length;i++)dn[i]=tn[i]-baseN[i];
    g.morphAttributes.position.push(new T.BufferAttribute(d,3));
    g.morphAttributes.normal.push(new T.BufferAttribute(dn,3));
  }
  g.morphTargetsRelative=true;
  return g;
}
function buildHuman(meta,buf,u){
  const root=new T.Group();
  const bones=meta.bones.map(b=>{const o=new T.Bone();o.name=b.name;return o});
  meta.bones.forEach((b,i)=>{
    const p=b.parent>=0?meta.bones[b.parent].head:[0,0,0];
    bones[i].position.set(b.head[0]-p[0],b.head[1]-p[1],b.head[2]-p[2]);
    if(b.parent>=0)bones[b.parent].add(bones[i]);
  });
  const skel=new T.Skeleton(bones);
  root.add(bones[0]);
  root.position.y=meta.footY!=null?-meta.footY:.85;
  root.updateMatrixWorld(true);
  const B=n=>bones[meta.bones.findIndex(b=>b.name===n)];
  H.b={head:B('head'),neck:B('neck01'),spine:B('spine03'),chest:B('spine01'),root:B('root')};
  H.arms=[1,-1].map(s=>{const k=s>0?'L':'R';return{s,up:B('upperarm01.'+k),low:B('lowerarm01.'+k),clav:B('clavicle.'+k)}});
  H.legs=[1,-1].map(s=>{const k=s>0?'L':'R';return{s,up:B('upperleg01.'+k),low:B('lowerleg01.'+k),foot:B('foot.'+k)}});
  const phys=(c,r,sh)=>new T.MeshPhysicalMaterial({color:c,roughness:r,metalness:0,sheen:sh||0,sheenRoughness:.8,sheenColor:new T.Color('#ffffff')});
  H.mSkin=new T.MeshPhysicalMaterial({color:st.look.skin,roughness:.58,metalness:0,clearcoat:.08,clearcoatRoughness:.6,sheen:.35,sheenRoughness:.5,sheenColor:new T.Color('#ffd9c4')});
  H.mShirt=phys(st.look.shirt,.9,.2);H.mShorts=phys('#1f2b3b',.85,.25);H.mShoe=phys('#f2f2ef',.55);
  H.mHair=new T.MeshStandardMaterial({color:st.look.hair,roughness:.9,metalness:0,vertexColors:true,transparent:true,depthWrite:false});
  H.mShoe.vertexColors=true;
  H.mGhost=M.ghost;
  const tex=new T.TextureLoader().load(u('eye.jpg'),kick);tex.colorSpace=T.SRGBColorSpace;
  H.mEye=new T.MeshPhysicalMaterial({map:tex,roughness:.15,clearcoat:1,clearcoatRoughness:.05});
  const mk=(name,mats)=>{
    const g=geoFrom(meta,meta.meshes[name],buf);
    const m=new T.SkinnedMesh(g,mats);m.frustumCulled=false;root.add(m);m.updateMatrixWorld(true);m.bind(skel);return m;
  };
  H.body=mk('body',H.mSkin);H.shirt=mk('shirt',H.mShirt);H.shorts=mk('shorts',H.mShorts);H.shoes=mk('shoes',H.mShoe);
  H.ghost=new T.SkinnedMesh(H.shirt.geometry,M.ghost);H.ghost.frustumCulled=false;root.add(H.ghost);H.ghost.updateMatrixWorld(true);H.ghost.bind(skel);H.ghost.visible=false;
  H.hair=mk('hair',H.mHair);H.hair.renderOrder=2;H.brows=mk('brows',H.mHair);H.beard=mk('beard',H.mHair);H.beard.renderOrder=1;H.eyes=mk('eyes',H.mEye);
  H.beard.visible=!!st.look.beard;
  H.meshes=[H.body,H.shirt,H.shorts,H.shoes,H.hair,H.brows,H.beard,H.eyes];
  H.root=root;
  parts.man.visible=false;
  parts.man.parent.add(root);
  H.ready=true;
  setLook({});resize();
}
function mix(f){const bmi=19+19*f;return[Math.min(1,Math.max(0,(23.5-bmi)/5)),Math.min(1,Math.max(0,(bmi-23.5)/15))]}
function humanShape(f,t){
  // f 0..1 is BMI 19…38. The model's average shape is about BMI 23.5.
  const [thin,heavy]=mix(f);
  const sm=st.mood>0?.9:0,fr=st.mood<0?.8:0;
  for(const m of H.meshes){const i=m.morphTargetInfluences;i[0]=thin;i[1]=heavy;i[2]=sm;i[3]=fr}
  H.ghost.visible=st.f0!=null;
  if(st.f0!=null){const i=H.ghost.morphTargetInfluences;[i[0],i[1]]=mix(st.f0);i[2]=i[3]=0}
  parts.shadow.scale.set(.7+.35*f,.45+.25*f,1);
}
function humanMotion(t,dt){
  const mv=!still.matches,w=st.walk,ph=st.ph,f=st.f;
  const br=mv?Math.sin(t*1.8):0;
  H.b.chest.rotation.x=br*.012;H.b.chest.scale.set(1+br*.006,1,1+br*.01);
  for(const a of H.arms){
    const ph2=ph+(a.s>0?0:Math.PI);
    // from the A-pose down to the sides; a heavier body keeps them a bit out
    a.up.rotation.set(Math.sin(ph2)*.45*w,0,-a.s*(.68-.2*f));
    a.low.rotation.set(.32-.35*w*(.5+.5*Math.sin(ph2)),0,a.s*.22);
  }
  for(const l of H.legs){
    const ph2=ph+(l.s>0?Math.PI:0);
    l.up.rotation.set(-Math.sin(ph2)*.42*w,0,-l.s*.05*(1-f));
    l.low.rotation.x=Math.max(0,Math.sin(ph2+1.4))*.8*w;
    l.foot.rotation.x=Math.sin(ph2)*.15*w;
  }
  H.root.position.y=.85+Math.abs(Math.sin(ph))*.02*w;
  H.b.head.rotation.y=mv?Math.sin(t*.5)*.1:0;
  H.b.head.rotation.x=mv?Math.sin(t*.37)*.03:0;
  H.b.spine.rotation.y=Math.sin(ph)*.08*w;
}

function frame(now){
  raf=0;
  if(!el||!el.isConnected)return;
  const t=now/1000,dt=st.lt?Math.min(.1,t-st.lt):0;st.lt=t;
  st.f+=(st.tf-st.f)*Math.min(1,dt*3);st.hs+=(st.ths-st.hs)*Math.min(1,dt*3);
  // turn: on its own 360° every 9 s, or follow the finger
  if(!st.drag&&!still.matches&&t-st.lastDrag>2)st.spin+=dt*Math.PI*2/9;
  const top=H.ready?H.root:parts.man;
  top.rotation.y=st.spin;top.scale.setScalar(st.hs);
  if(H.ready){motion(t,dt);humanShape(st.f,t);humanMotion(t,dt)}else{shape(st.f,t);motion(t,dt)}
  R.render(scene,cam);
  const busy=!still.matches||Math.abs(st.tf-st.f)>.001||Math.abs(st.ths-st.hs)>.001||st.drag;
  if(busy&&!document.hidden&&el.offsetParent!==null)raf=requestAnimationFrame(frame);
}
function kick(){if(el&&!raf){st.lt=0;raf=requestAnimationFrame(frame)}}

function resize(){
  const w=el.clientWidth,h=el.clientHeight;if(!w||!h)return;
  R.setSize(w,h,false);cam.aspect=w/h;
  // keep the whole man in view on narrow and wide screens
  const need=H.ready?2.02:2.25,fov=30*Math.PI/180;
  let dist=need/2/Math.tan(fov/2);
  if(cam.aspect<.62)dist*=.62/cam.aspect;
  cam.position.set(0,1.0,dist);cam.lookAt(0,.9,0);cam.updateProjectionMatrix();
  kick();
}

window.Avatar3D={
  mount(container){
    try{
      R=new T.WebGLRenderer({antialias:true,alpha:true,powerPreference:'low-power'});
    }catch(e){return false}
    if(!R.getContext())return false;
    el=container;
    R.setPixelRatio(Math.min(devicePixelRatio||1,2));
    R.outputColorSpace=T.SRGBColorSpace;
    scene=new T.Scene();
    cam=new T.PerspectiveCamera(30,1,.1,50);
    scene.add(new T.HemisphereLight(0xffffff,0x8a7a6a,1.6));
    const key=new T.DirectionalLight(0xffffff,2.2);key.position.set(2,3,4);scene.add(key);
    const rim=new T.DirectionalLight(0xbcd4ff,1.4);rim.position.set(-3,2,-3);scene.add(rim);
    build();shape(st.f,0);
    container.replaceChildren(R.domElement);
    R.domElement.setAttribute('role','img');R.domElement.setAttribute('aria-label','Kilona göre şekli değişen 3D erkek karakter');
    // drag with a finger or the mouse to turn him
    const c=R.domElement;
    c.addEventListener('pointerdown',e=>{st.drag={x:e.clientX,spin:st.spin};c.setPointerCapture(e.pointerId);kick()});
    c.addEventListener('pointermove',e=>{if(st.drag){st.spin=st.drag.spin+(e.clientX-st.drag.x)/90;kick()}});
    const up=()=>{if(st.drag){st.drag=null;st.lastDrag=performance.now()/1000;kick()}};
    c.addEventListener('pointerup',up);c.addEventListener('pointercancel',up);
    ro=new ResizeObserver(resize);ro.observe(container);
    document.addEventListener('visibilitychange',kick);
    addEventListener('hashchange',()=>setTimeout(kick,50));
    still.addEventListener?.('change',kick);
    resize();
    loadHuman();
    return true;
  },
  set(o){
    if(o.f!=null)st.tf=o.f;if(o.hs!=null)st.ths=o.hs;if('f0' in o)st.f0=o.f0;if(o.mood!=null)st.mood=o.mood;
    if(o.walking!=null)st.walking=o.walking;if(o.look)setLook(o.look);
    kick();
  },
  view(a){st.spin=a;st.lastDrag=performance.now()/1000+8;kick()},
  toggle(){return false}
};
})();
