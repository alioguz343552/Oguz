// Yemek kalori listesi ve "2 dilim ekmek" gibi yazıları çözen kod.
// Kullanım: Foods.calories("2 dilim ekmek", ogrenilenler) → {label, kcal, food, grams}
(function(){
let CUSTOM={};
/* --- food calories: built-in list (kcal per 100 g), default unit and its grams --- */
// name|other names|kcal per 100 g|default unit|grams of default unit|other units
const FOOD_DB=`
ekmek|beyaz ekmek,francala,somun ekmek|265|dilim|25|adet:250,somun:250
tam buğday ekmeği|tam buğday,kepekli ekmek,esmer ekmek|247|dilim|25|adet:250
çavdar ekmeği|çavdar|259|dilim|25|
lavaş|lavas,tortilla,yufka ekmeği|290|adet|60|
bazlama|bazlama ekmeği|260|adet|120|
pide ekmeği|ramazan pidesi|270|dilim|50|adet:350
simit|gevrek|290|adet|110|
poğaça|pogaca,peynirli poğaça|380|adet|70|
açma|acma|400|adet|80|
su böreği|börek,borek|280|dilim|150|porsiyon:150
kol böreği|ıspanaklı börek,patatesli börek|300|dilim|120|
sigara böreği|sigara boregi|300|adet|30|
gözleme|gozleme|250|adet|220|
lahmacun|lahmacun|230|adet|150|
kıymalı pide|pide,kaşarlı pide,karışık pide|240|adet|300|dilim:60
yumurta|haşlanmış yumurta,rafadan yumurta,haşlama yumurta|155|adet|50|
sahanda yumurta|yağda yumurta,yumurta kızartması,tavada yumurta|200|adet|55|porsiyon:110
omlet|peynirli omlet|170|porsiyon|120|
menemen|menemen|110|porsiyon|250|tabak:250
beyaz peynir|peynir,ezine peyniri,feta|300|dilim|30|
kaşar peyniri|kaşar,kasar|370|dilim|25|
lor peyniri|lor|100|kaşık|20|
tulum peyniri|tulum|350|dilim|30|
labne|krem peynir|230|kaşık|20|
siyah zeytin|zeytin,gemlik zeytini|290|adet|4|
yeşil zeytin|yesil zeytin,çizik zeytin|145|adet|5|
bal|süzme bal,petek bal|304|kaşık|20|
reçel|recel,marmelat|270|kaşık|20|
tereyağı|tereyagi,tereyağ|717|kaşık|10|
margarin|margarin|720|kaşık|10|
tahin|tahin|595|kaşık|15|
pekmez|üzüm pekmezi,keçiboynuzu pekmezi|290|kaşık|20|
tahin pekmez|tahinli pekmez|450|kaşık|30|
fındık kreması|nutella,çikolatalı krema,sürülebilir çikolata|540|kaşık|15|
kaymak|kaymak|420|kaşık|20|
sucuk|sucuk|450|dilim|10|porsiyon:60
salam|salam|300|dilim|10|
sosis|sosis|270|adet|40|
pastırma|pastirma|250|dilim|10|
domates|domates|18|adet|120|
salatalık|salatalik,hıyar|15|adet|150|
yeşil biber|biber,sivri biber|20|adet|30|
süt|tam yağlı süt,inek sütü|64|bardak|200|
yarım yağlı süt|light süt,yarım yağlı|46|bardak|200|
yoğurt|yogurt,süzme yoğurt|61|kase|150|kaşık:20
ayran|ayran|37|bardak|200|kutu:200,şişe:300
kefir|kefir|60|bardak|200|
çay|siyah çay,demli çay,şekersiz çay|1|bardak|100|
şekerli çay|çay şekerli,şekerli cay|21|bardak|100|
hünkar beğendi|hunkar begendi|160|porsiyon|300|tabak:300
ali nazik|ali nazik kebabı|170|porsiyon|300|
tas kebabı|tas kebabi|150|porsiyon|300|
hamsili pilav|hamsi pilavı|200|porsiyon|250|
patatesli yumurta|patates yumurta|180|porsiyon|200|
kuymak|mıhlama|300|porsiyon|200|
sucuklu yumurta|sucuk yumurta,sucuklu omlet|250|porsiyon|150|tabak:150
kısır|kisir|150|kase|150|porsiyon:150,kaşık:30
mercimek köftesi|mercimek koftesi|160|adet|30|porsiyon:180
kabak çiçeği dolması|kabak cicegi|130|adet|30|
patlıcan kızartması|patlican kizartmasi,kızartma|180|porsiyon|200|
pilav üstü tavuk|tavuklu pilav|170|tabak|350|porsiyon:350
etli yemek|et yemeği,kavurma,et sote|220|porsiyon|200|
tavuk sote|tavuk yemeği|150|porsiyon|250|
fırında tavuk|tavuk kızartma|200|porsiyon|200|
waffle|waffle|290|adet|250|
krep|krep|230|adet|80|
pankek|pancake|230|adet|50|
sahlep|sahlep|95|bardak|200|
protein bar|protein bar|380|adet|60|
şeker|küp şeker,toz şeker|400|adet|5|kaşık:12
türk kahvesi|orta şekerli kahve,orta kahve,kahve|50|fincan|60|
sade türk kahvesi|sade kahve,şekersiz kahve|10|fincan|60|
şekerli türk kahvesi|şekerli kahve|85|fincan|60|
filtre kahve|americano,sade filtre kahve|2|kupa|250|bardak:250
sütlü kahve|latte,kafe latte|55|kupa|300|bardak:300
cappuccino|kapuçino,kapucino|40|kupa|250|bardak:250
hazır kahve|3ü1 arada,3 ü 1 arada,nescafe,neskafe|390|paket|18|
sıcak çikolata|sıcak çikolata|85|kupa|250|
salep|salep|95|bardak|200|kupa:250
meyve suyu|portakal suyu,vişne suyu,şeftali suyu|45|bardak|200|kutu:200,litre:1000
kola|coca cola,pepsi,gazlı içecek|42|kutu|330|bardak:200,şişe:500,litre:1000
diyet kola|light kola,zero kola,şekersiz kola|1|kutu|330|bardak:200
gazoz|gazoz,sprite,fanta|40|kutu|330|bardak:200
soda|maden suyu|0|şişe|200|
su|içme suyu|0|bardak|200|şişe:500,litre:1000
bira|bira|43|şişe|500|kutu:500,bardak:330
şarap|sarap,kırmızı şarap,beyaz şarap|85|kadeh|150|
rakı|raki|250|kadeh|50|duble:100,tek:50
mercimek çorbası|mercimek çorbasi,mercimek|70|kase|250|tabak:300
ezogelin çorbası|ezogelin|65|kase|250|tabak:300
tarhana çorbası|tarhana|50|kase|250|tabak:300
yayla çorbası|yayla|55|kase|250|tabak:300
domates çorbası|domates corbasi|50|kase|250|tabak:300
tavuk çorbası|tavuk suyu çorba,şehriye çorbası|45|kase|250|tabak:300
işkembe çorbası|işkembe,iskembe|70|kase|250|tabak:300
sebze çorbası|sebze corbasi|35|kase|250|tabak:300
düğün çorbası|düğün corbasi|70|kase|250|tabak:300
çorba|corba|55|kase|250|tabak:300
pilav|pirinç pilavı,pirinc pilavi,pirinç|160|tabak|200|kaşık:20,porsiyon:200
bulgur pilavı|bulgur|130|tabak|200|kaşık:20,porsiyon:200
makarna|spagetti,penne,erişte|158|tabak|220|kaşık:25,porsiyon:220
mantı|manti,kayseri mantısı|190|tabak|300|porsiyon:300
kuru fasulye|fasulye,etli kuru fasulye|110|tabak|250|kaşık:30,porsiyon:250
nohut|nohut yemeği,etli nohut|120|tabak|250|kaşık:30,porsiyon:250
barbunya|barbunya pilaki|115|tabak|200|
karnıyarık|karniyarik|130|porsiyon|250|tabak:250,adet:200
imam bayıldı|imambayıldı|110|porsiyon|250|adet:200
patlıcan musakka|musakka|140|tabak|250|porsiyon:250
türlü|türlü yemeği,sebze yemeği|80|tabak|250|
taze fasulye|zeytinyağlı fasulye,fasulye yemeği|70|tabak|200|
bezelye|bezelye yemeği|90|tabak|200|
ıspanak|ispanak,ıspanak yemeği|60|tabak|200|
pırasa|pirasa|70|tabak|200|
kabak yemeği|kabak|55|tabak|200|
patates yemeği|patates oturtma|100|tabak|250|
yaprak sarma|sarma,zeytinyağlı sarma,yaprak dolma|150|adet|25|porsiyon:200
biber dolması|dolma,etli dolma|120|adet|120|
mücver|mucver|180|adet|60|
çiğ köfte|cig kofte|160|adet|30|dürüm:300
köfte|ızgara köfte,kasap köfte,inegöl köfte,izmir köfte|230|adet|30|porsiyon:180
tavuk göğsü|ızgara tavuk,haşlanmış tavuk,tavuk|165|porsiyon|150|
tavuk but|but,tavuk baget,baget|210|adet|120|porsiyon:200
tavuk kanat|kanat|240|adet|35|porsiyon:250
tavuk şiş|tavuk sis,şiş tavuk|160|porsiyon|200|
tavuk döner|tavuk doner|220|porsiyon|150|
et döner|döner,doner|260|porsiyon|150|
döner dürüm|dürüm,et dürüm|240|adet|250|
tavuk dürüm|tavuk dürum|220|adet|250|
döner ekmek arası|yarım ekmek döner,ekmek arası döner|250|adet|280|
iskender|iskender kebap|190|porsiyon|350|
adana kebap|adana,urfa kebap,kebap|280|porsiyon|200|
şiş kebap|şiş,kuzu şiş|220|porsiyon|200|
tantuni|tantuni|240|adet|200|
kokoreç|kokorec|260|porsiyon|200|adet:400
biftek|bonfile,dana et,et|250|porsiyon|150|
kuzu pirzola|pirzola|290|adet|60|porsiyon:180
kıyma|kiyma|250|kaşık|25|porsiyon:150
balık|ızgara balık,levrek,çipura|150|porsiyon|200|
hamsi|hamsi tava|250|porsiyon|200|
somon|somon balığı|208|porsiyon|150|
ton balığı|ton baligi|190|kutu|80|
midye dolma|midye|200|adet|20|
hamburger|burger|250|adet|220|
cheeseburger|peynirli burger|270|adet|230|
pizza|pizza|266|dilim|110|adet:450
tost|kaşarlı tost,karışık tost|300|adet|120|
sandviç|sandvic|250|adet|150|
kumpir|kumpir|160|adet|400|
patates kızartması|patates kizartmasi,kızarmış patates,cips patates|312|porsiyon|120|
haşlanmış patates|patates,fırın patates|90|adet|150|
cips|cips,chips,patates cipsi|540|paket|70|avuç:25
çoban salata|coban salata,salata|45|kase|200|tabak:250
yeşil salata|marul,mevsim salata|25|kase|150|tabak:200
cacık|cacik|50|kase|200|
humus|humus|170|kaşık|30|porsiyon:100
zeytinyağı|zeytinyagi,sıvı yağ,yağ|884|kaşık|10|
baklava|fıstıklı baklava,cevizli baklava|430|dilim|40|porsiyon:160
künefe|kunefe|350|porsiyon|150|
sütlaç|sutlac,fırın sütlaç|130|kase|200|
kazandibi|kazandibi|150|porsiyon|150|
muhallebi|muhallebi,puding|120|kase|150|
revani|revani|300|dilim|80|
tulumba tatlısı|tulumba|380|adet|30|
lokma|lokma tatlısı|350|adet|15|
aşure|asure|130|kase|200|
dondurma|dondurma|210|top|50|külah:120,kase:150
çikolata|sütlü çikolata,bitter çikolata,gofret|540|adet|40|kare:6,paket:80
kek|kek|380|dilim|60|
pasta|yaş pasta,doğum günü pastası|350|dilim|100|
kurabiye|kurabiye|480|adet|15|
bisküvi|biskuvi,kraker|450|adet|8|paket:100
lokum|türk lokumu|350|adet|15|
helva|tahin helvası,irmik helvası|500|dilim|50|kaşık:25
elma|elma|52|adet|150|
muz|muz|89|adet|120|
portakal|portakal|47|adet|150|
mandalina|mandalina|53|adet|80|
armut|armut|57|adet|170|
üzüm|uzum|69|kase|150|salkım:200
karpuz|karpuz|30|dilim|300|
kavun|kavun|34|dilim|250|
çilek|cilek|32|kase|150|adet:12
kiraz|kiraz,vişne|63|kase|150|adet:8
şeftali|seftali|39|adet|150|
kayısı|kayisi|48|adet|40|
erik|erik|46|adet|30|
incir|incir|74|adet|50|
nar|nar|83|adet|250|
kivi|kivi|61|adet|75|
avokado|avokado|160|adet|150|
hurma|hurma|280|adet|8|
kuru kayısı|kuru kayisi|240|adet|8|
kuru üzüm|kuru uzum|300|avuç|30|kaşık:10
ceviz|ceviz içi|654|avuç|30|adet:5
fındık|findik|628|avuç|30|adet:1.5
badem|badem|579|avuç|30|adet:1.2
yer fıstığı|fıstık,fistik|567|avuç|30|
antep fıstığı|antep fistigi|560|avuç|30|
ay çekirdeği|çekirdek,cekirdek|584|avuç|30|paket:100
leblebi|leblebi|380|avuç|30|
yulaf ezmesi|yulaf|380|kaşık|10|kase:40
müsli|granola,mısır gevreği,corn flakes|380|kase|40|
`.trim().split('\n').map(l=>{
  const [name,al,k,u,p,un]=l.split('|');
  const units={};(un||'').split(',').filter(Boolean).forEach(x=>{const [a,b]=x.split(':');units[norm(a)]=+b});
  return {name,names:[name,...al.split(',')].map(norm),k:+k,u:norm(u),ul:u,p:+p,units};
});
function norm(s){return String(s).toLocaleLowerCase('tr-TR').replace(/[çğıöşüâî]/g,c=>({ç:'c',ğ:'g',ı:'i',ö:'o',ş:'s',ü:'u',â:'a',î:'i'}[c])).replace(/[^a-z0-9.,\s]/g,' ').replace(/\s+/g,' ').trim()}
// grams of a unit when the food doesn't name it
const UNITS={g:1,gr:1,gram:1,kg:1000,kilo:1000,ml:1,lt:1000,litre:1000,'yemek kasik':15,'tatli kasik':8,'cay kasik':4,kasik:15,'su bardagi':200,'cay bardagi':100,bardak:200,fincan:60,kupa:250,kase:250,tabak:250,avuc:30,kutu:330,sise:500,top:50,kare:6,kadeh:150,dilim:30};
const UNIT_KEYS=[...new Set(Object.keys(UNITS).concat(['adet','tane','porsiyon','paket','dilim','salkim','kulah','duble','tek','durum','yarim','ceyrek','somun']))].sort((a,b)=>b.length-a.length);
const NUMW={bir:1,iki:2,uc:3,dort:4,bes:5,alti:6,yedi:7,sekiz:8,dokuz:9,on:10,yarim:.5,ceyrek:.25};
// word matches when it starts with the food word, allowing Turkish endings (ekmek → ekmeği)
const wm=(t,a)=>a.length<=3?(t===a||t.startsWith(a)&&t.length<=a.length+3):t.startsWith(a)||(a.length>=4&&t.length>=a.length&&t.startsWith(a.slice(0,-1)));
function findFood(text){
  const tw=text.split(' ');let best=null;
  const cands=Object.entries(CUSTOM).map(([n,v])=>({name:v.name,names:[n],kcal:v.kcal,custom:true})).concat(FOOD_DB);
  for(const f of cands)for(const n of f.names){
    const aw=n.split(' ');
    for(let i=0;i+aw.length<=tw.length;i++){
      if(aw.every((a,j)=>wm(tw[i+j],a))){
        const sc=n.length+(f.custom?100:0)+(i===0?.5:0);
        if(!best||sc>best.sc)best={f,sc,i,len:aw.length};
      }
    }
  }
  return best;
}
// "2 dilim ekmek" → {label, kcal}; null when the food is not known
function foodCalories(seg){
  const text=norm(seg);if(!text)return null;
  const m=findFood(text);if(!m)return {label:seg.trim(),kcal:null};
  const f=m.f;
  const rest=text.split(' ').filter((_,i)=>i<m.i||i>=m.i+m.len).join(' ');
  if(f.custom){
    const q=parseQty(rest).q;
    return {label:seg.trim(),kcal:Math.round(f.kcal*q),food:f.name};
  }
  const {q,unit,mult}=parseQty(rest);
  let grams;
  if(unit&&['g','gr','gram','kg','kilo','ml','lt','litre'].includes(unit))grams=q*UNITS[unit];
  else if(unit&&f.units[unit]!=null)grams=q*f.units[unit];
  else if(!unit||unit===f.u||['adet','porsiyon'].includes(unit))grams=q*f.p;
  else grams=q*(UNITS[unit]||f.p);
  grams*=mult;
  return {label:seg.trim(),kcal:Math.round(grams*f.k/100),food:f.name,grams:Math.round(grams)};
}
const UNIT_LIST=UNIT_KEYS.map(u=>u.split(' '));
function parseQty(rest){
  let q=null,unit=null,mult=1;
  let w=rest.replace(/(\d),(\d)/g,'$1.$2').replace(/(\d)([a-z])/g,'$1 $2').split(' ').filter(Boolean);
  const ni=w.findIndex(x=>/^\d+(\.\d+)?(\/\d+)?$/.test(x));
  if(ni>=0){const [x,y]=w[ni].split('/');q=y?+x/+y:+x;w.splice(ni,1)}
  const bi=w.findIndex(x=>x==='bucuk');if(bi>=0){q=(q||1)+.5;w.splice(bi,1)}
  // unit: whole word for short ones (g, kg, ml), Turkish endings allowed for others (bardağı, kaşığı)
  outer:for(const uw of UNIT_LIST){
    for(let i=0;i+uw.length<=w.length;i++){
      if(uw.every((u,j)=>u.length<=3?w[i+j]===u:wm(w[i+j],u))){unit=uw.join(' ');w.splice(i,uw.length);break outer}
    }
  }
  if(unit==='tane')unit='adet';
  if(unit==='yarim'||unit==='ceyrek'){q=(q??1)*(unit==='yarim'?.5:.25);unit='adet'}
  if(q==null)for(const x of w)if(NUMW[x]!=null){q=NUMW[x];break}
  if(w.includes('buyuk'))mult=1.3;else if(w.includes('kucuk'))mult=.7;
  return {q:q??1,unit,mult};
}
const splitFoods=t=>t.split(/\s*[,;+\n]\s*|\s+ve\s+|\s+ile\s+/i).map(x=>x.trim()).filter(Boolean);

window.Foods={
  FOOD_DB,norm,parseQty,splitFoods,NUMW,UNIT_LIST,wm,
  calories(seg,custom){CUSTOM=custom||{};return foodCalories(seg)},
  // öğrenilen yemeğin anahtarı: miktar ve ölçü kelimeleri çıkarılır ("1 tabak hünkar beğendi" → "hunkar begendi")
  learnKey(txt){
    const n=norm(txt);
    return n.replace(/(\d),(\d)/g,'$1.$2').split(' ').filter(x=>!/^[\d.\/]+$/.test(x)&&NUMW[x]==null&&!['bucuk','buyuk','kucuk','orta'].includes(x)&&!UNIT_LIST.some(u=>u.length===1&&(u[0].length<=3?x===u[0]:wm(x,u[0])))).join(' ');
  }
};
})();
