// İki boyutlu karakter (3D çalışmazsa kullanılır). Avatar.mount(el), Avatar.set({...})
(function(){
const AV={spin:0,paused:false,lt:0,f:null,tf:.3,hs:1,ths:1,f0:null,mood:0,walk:0,walking:false,look:{skin:'#e7b08a',hair:'#2b1d14',shirt:'#e8251a',beard:false}};
const still=matchMedia('(prefers-reduced-motion: reduce)');
let el=null,avRaf=0;
function shade(hex,p){const n=parseInt(hex.slice(1),16);const c=[n>>16,n>>8&255,n&255].map(v=>Math.max(0,Math.min(255,Math.round(v+(p<0?v:255-v)*p))));return '#'+c.map(v=>v.toString(16).padStart(2,'0')).join('')}
function torso(f){
  const sw=40+12*f,cw=39+17*f,bw=33+44*f,hw=37+22*f,n=16+6*f;
  const P=(s)=>[[120+s*sw,108],[120+s*(cw+2),140],[120+s*(bw+2),178],[120+s*bw,205],[120+s*(bw-3),232],[120+s*hw,236],[120+s*hw,254]];
  const r=P(1),l=P(-1);
  return `M ${120-n},97 L ${120+n},97 Q ${r[0][0]-4},97 ${r[0][0]},${r[0][1]} C ${r[1][0]},${r[1][1]} ${r[2][0]},${r[2][1]} ${r[3][0]},${r[3][1]} C ${r[4][0]},${r[4][1]} ${r[5][0]},${r[5][1]} ${r[6][0]},${r[6][1]} L ${l[6][0]},${l[6][1]} C ${l[5][0]},${l[5][1]} ${l[4][0]},${l[4][1]} ${l[3][0]},${l[3][1]} C ${l[2][0]},${l[2][1]} ${l[1][0]},${l[1][1]} ${l[0][0]},${l[0][1]} Q ${l[0][0]+4},97 ${120-n},97 Z`;
}
function limb(w0,w1,len){return `M ${-w0},0 L ${w0},0 Q ${w0+1},${len*.5} ${w1},${len} L ${-w1},${len} Q ${-w0-1},${len*.5} ${-w0},0 Z`}
function frame(t){
  const L=AV.look,SKIN=L.skin,SHADE=shade(L.skin,-.14),HAIR=L.hair,SHIRT=L.shirt,SHORT='#1f2b3b';
  if(AV.f==null){AV.f=AV.tf;}
  AV.f+=(AV.tf-AV.f)*.08;AV.hs+=(AV.ths-AV.hs)*.08;
  const f=AV.f,walking=AV.walking,mv=!still.matches;
  // yerinde 360 derece dönüş: 9 saniyede bir tur
  const dt=AV.lt?Math.min(100,t-AV.lt):0;AV.lt=t;
  if(mv&&!AV.paused)AV.spin=(AV.spin+dt/9000*Math.PI*2)%(Math.PI*2);
  const cs=Math.cos(AV.spin),back=cs<0;
  const turn=Math.max(Math.abs(cs),.32+.22*f);
  AV.walk+=((walking?1:0)-AV.walk)*.1;
  const sw=Math.sin(t/1000*7)*AV.walk*(mv?1:0);
  const br=mv?Math.sin(t/1000*1.8)*.012:0;
  const bob=mv?Math.abs(Math.sin(t/1000*7))*-4*AV.walk:0;
  const hw=37+22*f,tw=14+13*f,sh=40+12*f,aw=11+9*f,cw=39+17*f;
  const legX=Math.max(tw-2,hw-tw-1);
  const armOut=(5+12*f)*Math.PI/180;
  const legLen=150,armLen=112;
  const blink=mv&&(t%4200)<130;
  const hr=29+3*f,fx=30+8*f;
  const smile=AV.mood>0?10:AV.mood<0?-3:5;
  const sx=turn,sy=AV.hs;
  const g=(x,y,a,inner)=>`<g transform="translate(${x.toFixed(1)},${y}) rotate(${a.toFixed(1)})">${inner}</g>`;
  const deg=r=>r*180/Math.PI;
  const leg=s=>g(120+s*legX,248,s*sw*20,
    `<path d="${limb(tw*.82,tw*.5,legLen)}" fill="${SKIN}"/>`+
    `<path d="${limb(tw+1,tw*.9,58)}" fill="${SHORT}"/>`+
    `<ellipse cx="${s*5}" cy="${legLen+4}" rx="${tw*.6+9}" ry="9" fill="#f4f4f2" stroke="#1c1c1c" stroke-width="2"/>`);
  const arm=s=>g(120+s*(sh-aw*.15),110,-s*deg(armOut)-s*sw*24,
    `<path d="${limb(aw,aw*.7,armLen)}" fill="${SKIN}"/>`+
    `<path d="${limb(aw+2,aw+1,34)}" fill="${SHIRT}"/>`+
    `<circle cx="0" cy="${armLen}" r="${aw*.85+2}" fill="${SKIN}"/>`);
  const ghost=AV.f0!=null?`<path d="${torso(AV.f0)}" fill="none" stroke="currentColor" stroke-width="2" stroke-dasharray="5 5" opacity=".45"/>`:'';
  const svg=`<ellipse cx="120" cy="${414}" rx="${(60+30*f)*(.55+.45*turn)}" ry="7" fill="currentColor" opacity=".18"/>`+
  `<g transform="translate(120,416) scale(${sx},${sy.toFixed(3)}) translate(-120,${-416+bob})">`+
   ghost+leg(-1)+leg(1)+
   `<g transform="translate(120,175) scale(${1+br},${1+br*.6}) translate(-120,-175)">`+
    `<path d="${torso(f)}" fill="${SHIRT}"/>`+
    `<path d="M ${120-hw},236 L ${120+hw},236 L ${120+hw+1},258 L ${120-hw-1},258 Z" fill="${SHORT}"/>`+
    `<rect x="${120-hw}" y="231" width="${hw*2}" height="7" rx="3" fill="#121821"/>`+
    (f>.35&&!back?`<path d="M ${120-cw*.55},${200+f*8} Q 120,${214+f*14} ${120+cw*.55},${200+f*8}" fill="none" stroke="${shade(SHIRT,-.25)}" stroke-width="2" opacity="${Math.min(.8,(f-.35)*2)}"/>`:'')+
    (back?`<path d="M 106,100 Q 120,106 134,100" fill="none" stroke="${shade(SHIRT,-.25)}" stroke-width="3"/>`:`<path d="M 104,99 L 120,118 L 136,99" fill="none" stroke="${shade(SHIRT,-.25)}" stroke-width="3" stroke-linejoin="round"/>`)+
   `</g>`+arm(-1)+arm(1)+
   `<rect x="${120-(11+7*f)}" y="80" width="${(11+7*f)*2}" height="24" rx="8" fill="${SHADE}"/>`+
   `<g transform="translate(120,58)">`+
    `<ellipse cx="${-fx+1}" cy="4" rx="6" ry="9" fill="${SHADE}"/><ellipse cx="${fx-1}" cy="4" rx="6" ry="9" fill="${SHADE}"/>`+
    `<path d="M ${-fx},-2 Q ${-fx},${-hr-6} 0,${-hr-4} Q ${fx},${-hr-6} ${fx},-2 Q ${fx+2*f},${hr+6*f} 0,${hr+2+5*f} Q ${-fx-2*f},${hr+6*f} ${-fx},-2 Z" fill="${SKIN}"/>`+
    (back?`<path d="M ${-fx-1},-2 Q ${-fx},${-hr-12} 0,${-hr-9} Q ${fx},${-hr-12} ${fx+1},-2 Q ${fx},${hr-6} 0,${hr-2+3*f} Q ${-fx},${hr-6} ${-fx-1},-2 Z" fill="${HAIR}"/>`:``+
    `<path d="M ${-fx-1},-4 Q ${-fx+2},${-hr-12} 0,${-hr-9} Q ${fx-2},${-hr-12} ${fx+1},-4 Q ${fx-6},${-hr+2} ${fx*.3},${-hr+6} Q 0,${-hr+2} ${-fx*.4},${-hr+8} Q ${-fx+4},${-hr+6} ${-fx-1},-4 Z" fill="${HAIR}"/>`+
    `<path d="M -16,-9 l 10,-1 M 6,-10 l 10,1" stroke="${HAIR}" stroke-width="3" stroke-linecap="round"/>`+
    (blink?`<path d="M -16,0 h 9 M 7,0 h 9" stroke="#1c1c1c" stroke-width="2.5" stroke-linecap="round"/>`:`<ellipse cx="-11" cy="0" rx="3.6" ry="4.4" fill="#1c1c1c"/><ellipse cx="11" cy="0" rx="3.6" ry="4.4" fill="#1c1c1c"/>`)+
    (L.beard?`<path d="M ${-fx+3},2 Q ${-fx+4},${hr+8+5*f} 0,${hr+6+6*f} Q ${fx-4},${hr+8+5*f} ${fx-3},2 Q ${fx-10},${16+f*3} 0,${22+f*3} Q ${-fx+10},${16+f*3} ${-fx+3},2 Z" fill="${HAIR}" opacity=".9"/>`:'')+
    `<path d="M -2,6 Q 0,13 3,11" fill="none" stroke="${SHADE}" stroke-width="2.5" stroke-linecap="round"/>`+
    `<path d="M -10,${18+f*3} Q 0,${18+f*3+smile} 10,${18+f*3}" fill="none" stroke="#7a2e1e" stroke-width="3" stroke-linecap="round"/>`+
    (f>.25?`<ellipse cx="-19" cy="13" rx="${4+5*f}" ry="${3+3*f}" fill="#e88d7a" opacity=".55"/><ellipse cx="19" cy="13" rx="${4+5*f}" ry="${3+3*f}" fill="#e88d7a" opacity=".55"/>`:'')+
    (f>.5?`<path d="M -14,${hr+2*f} Q 0,${hr+10*f} 14,${hr+2*f}" fill="none" stroke="${SHADE}" stroke-width="2.5" stroke-linecap="round"/>`:'')
    )+
   `</g>`+
  `</g>`;
  el.innerHTML=svg;
  const settled=(AV.paused||!mv)&&Math.abs(AV.tf-AV.f)<.001&&Math.abs(AV.ths-AV.hs)<.001&&AV.walk<.005;
  if(settled||!el.isConnected){avRaf=0;AV.lt=0;return}
  avRaf=requestAnimationFrame(frame);
}
function kick(){if(el&&!avRaf)avRaf=requestAnimationFrame(frame)}
still.addEventListener?.('change',kick);
window.Avatar2D={
  mount(container){el=document.createElementNS('http://www.w3.org/2000/svg','svg');el.setAttribute('viewBox','0 0 240 420');el.setAttribute('role','img');el.setAttribute('aria-label','Kilona göre şekli değişen erkek karakter');el.classList.add('av2d');container.replaceChildren(el);AV.lt=0;kick();},
  set(o){if(o.f!=null)AV.tf=o.f;if(o.hs!=null)AV.ths=o.hs;if('f0' in o)AV.f0=o.f0;if(o.mood!=null)AV.mood=o.mood;if(o.walking!=null)AV.walking=o.walking;if(o.look)AV.look=Object.assign({},AV.look,o.look);if(o.paused!=null)AV.paused=o.paused;kick()},
  toggle(){AV.paused=!AV.paused;kick();return AV.paused}
};
})();
