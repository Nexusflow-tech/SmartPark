'use strict';
const $ = id => document.getElementById(id);
const all = selector => [...document.querySelectorAll(selector)];
const paths = {
 globe:'M22 12A10 10 0 1 1 2 12a10 10 0 1 1 20 0M2 12h20M12 2C6 7 6 17 12 22C18 17 18 7 12 2',
 down:'M5 9l7 7 7-7',external:'M5 19 19 5M6 5h13v13',menu:'M3 6h18M3 12h18M3 18h18',
 arrow:'M3 12h18m-7-7 7 7-7 7',play:'M6 4Q6 2 8 3L21 11Q22 12 21 13L8 21Q6 22 6 20Z',
 layers:'M2 7l10-5 10 5-10 5zM2 12l10 5 10-5M2 17l10 5 10-5',
 park:'M6 2h12q4 0 4 4v12q0 4-4 4H6q-4 0-4-4V6q0-4 4-4M10 17V7h3a3 3 0 0 1 0 6h-3',
 route:'M5 16V5m-3 3 3-3 3 3M5 16a3 3 0 1 0 0 6 3 3 0 1 0 0-6M8 19h6q5 0 5-5V3m-4 4 4-4 4 4',
 check:'M12 2 3 6v6q0 6 9 10 9-4 9-10V6ZM8 12l3 3 5-6',
 clock:'M22 12A10 10 0 1 1 2 12a10 10 0 1 1 20 0M12 6v6l4 2',
 undo:'M3 4v6h6M3 10a9 9 0 1 1 1 7',
 car:'M3 11 6 5h12l3 6v7H3ZM3 11h18M6 14h2m8 0h2M5 18v2m14-2v2',
 download:'M12 2v13m-5-5 5 5 5-5M3 15v6h18v-6'
};
const icon = name => name==='github'
 ? '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M12 .7a11.6 11.6 0 0 0-3.7 22.6c.6.1.8-.3.8-.6v-2.2c-3.3.7-4-1.4-4-1.4-.5-1.4-1.3-1.7-1.3-1.7-1-.7.1-.7.1-.7 1.2.1 1.8 1.2 1.8 1.2 1 1.8 2.7 1.3 3.4 1 .1-.8.4-1.3.8-1.6-2.6-.3-5.4-1.3-5.4-5.8 0-1.3.5-2.4 1.2-3.2-.1-.3-.5-1.5.1-3.2 0 0 1-.3 3.3 1.2a11 11 0 0 1 6 0c2.2-1.5 3.2-1.2 3.2-1.2.7 1.7.3 2.9.2 3.2.7.8 1.2 1.9 1.2 3.2 0 4.5-2.8 5.5-5.5 5.8.5.4.9 1.1.9 2.2v3.2c0 .3.2.7.8.6A11.6 11.6 0 0 0 12 .7Z"/></svg>'
 : '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="'+paths[name]+'"/></svg>';
all('[data-icon]').forEach(i=>{i.innerHTML=icon(i.dataset.icon);i.setAttribute('aria-hidden','true')});
let english=false;
try { english=localStorage.getItem('smartpark-lang')==='en' } catch {}
const tr=(a,b)=>english?b:a;
const labels=all('[data-en]');
labels.forEach(el=>el.dataset.tr=el.textContent);
function menu(on){$('nav').classList.toggle('open',on);$('menu').setAttribute('aria-expanded',on)}
$('menu').onclick=()=>menu(!$('nav').classList.contains('open'));
document.addEventListener('click',e=>{if(!e.target.closest('#menu'))menu(false)});
document.addEventListener('keydown',e=>{if(e.key==='Escape')menu(false)});
function currentSection(){
 const nav=all('nav a');
 const active=window.innerHeight+window.scrollY>=document.documentElement.scrollHeight-4?nav.at(-1):
 nav.filter(a=>document.querySelector(a.hash).getBoundingClientRect().top<170).at(-1);
 nav.forEach(a=>a.classList.toggle('current',a===active));
}
window.addEventListener('scroll',currentSection,{passive:true});
currentSection();

const colors=['#55e5bf','#dfeafa','#619dfc','#fcaa44','#b7a2ef','#fd706c'];
let serial=0;
function car(size,color){
 const id='paint'+serial++, length=[88,100,108][size];
 return `<svg aria-hidden="true" class="auto" viewBox="0 0 56 112" xmlns="http://www.w3.org/2000/svg">
 <defs><linearGradient id="${id}"><stop stop-color="#0f1827"/><stop offset=".1" stop-color="${color}"/><stop offset=".28" stop-color="white" stop-opacity=".78"/><stop offset=".39" stop-color="${color}"/><stop offset=".8" stop-color="${color}"/><stop offset="1" stop-color="#121e30"/></linearGradient></defs>
 <g transform="translate(0 ${(112-length)/2}) scale(1 ${length/100})">
 <path d="M5 32V17M51 32V17M5 83V68M51 83V68" stroke="#070d16" stroke-width="6"/>
 <rect x="5" width="46" height="100" rx="${size===2?9:14}" fill="${color}"/>
 <rect x="5" width="46" height="100" rx="13" fill="url(#${id})"/>
 <path fill="#122538" d="M8 24Q28 15 48 24L47 80Q28 91 9 80Z"/>
 <path fill="#41596b" d="M10 26Q28 18 46 26L41 38H15Z"/>
 <path fill="#d4f8ff55" d="M14 25L21 23L33 37H25Z"/>
 <rect x="14" y="39" rx="5" width="28" height="34" fill="url(#${id})"/>
 ${size===2?'<rect x="17" y="42" width="22" height="26" rx="3" fill="#21374a"/>':''}
 <path d="M1 33h8m38 0h8" stroke="${color}" stroke-width="5"/>
 <path d="M9 10l10-5m18 0 10 5" stroke="#fff" stroke-width="4"/>
 <path d="M9 92l10 3m18 0 10-3" stroke="#f43f52" stroke-width="4"/></g></svg>`;
}
const pad=n=>String(n).padStart(2,'0');
const clock=n=>pad(Math.floor(n/60)%24)+':'+pad(n%60);
const capacity=i=>i%10<2?0:i%10<8?1:2;
const nameOf=i=>(Math.floor(i/10)+1)+'-'+pad(i%10+1);
const sizeOf=n=>tr(['Küçük','Standart','Büyük'][n],['Small','Standard','Large'][n]);
const fee=(duration,size)=>200+25*Math.max(0,Math.ceil(duration/60)-1)+(size===2?50:0);
function choose(list,size,first){
 const candidates=list.filter(slot=>!slot.busy&&slot.size>=size);
 if(first)return candidates[0]?.id;
 return candidates.sort((a,b)=>a.size-b.size)[0]?.id;
}
let slots,minute,floor,selected,notice,sequence,animation;
function reset(){
 slots=Array(30).fill(null);floor=0;minute=540;selected=null;sequence=1;
 [[0,'35KLM35',0,3],[3,'34DEN44',1,2],[8,'06XYZ06',2,4],[9,'16BUS16',2,0]].forEach(([i,plate,size,color],j)=>{
  slots[i]={plate,size,color:colors[color],start:minute-15*(j+1)}
 });
 $('plate').value='34 ABC 123';$('size').value='1';$('strategy').selectedIndex=0;
 notice=null;render()
}
function info(){
 $('clock').textContent=(minute>=1440?'+'+Math.floor(minute/1440)+'d ':'')+clock(minute);
 const v=slots[selected];
 $('exit').hidden=!v;
 $('notice').classList.toggle('error',!!notice?.error);
 if(v){
  const d=minute-v.start;
  $('notice').textContent=[v.plate,nameOf(selected),sizeOf(v.size),tr('Giriş ','Entry ')+clock(v.start),d+tr(' dk',' min'),fee(d,v.size)+' TL'].join('  ·  ');
 }else $('notice').textContent=notice?tr(...notice.text):tr('Araç girişi yap veya çıkış için dolu bir yer seç.','Park a vehicle or select an occupied space to check out.');
}
function render(){
 if(animation){animation.cancel();animation=null}
 $('lot').querySelector('.moving')?.remove();
 const count=slots.filter(Boolean).length;
 $('tabs').innerHTML=[0,1,2].map(f=>`<button aria-pressed="${f===floor}" class="${f===floor?'selected':''}">${tr('Kat','Floor')} ${f+1} · ${slots.slice(f*10,f*10+10).filter(Boolean).length}/10</button>`).join('');
 all('#tabs button').forEach((b,f)=>b.onclick=()=>{floor=f;selected=null;notice=null;render();$('tabs').children[f].focus({preventScroll:true})});
 $('bays').innerHTML=slots.slice(floor*10,floor*10+10).map((v,j)=>{
  const i=floor*10+j;
  return `<button class="bay ${v?'':'empty'} ${selected===i?'picked':''}" ${v?'':'disabled'} title="${nameOf(i)} · ${sizeOf(capacity(i))} · ${v?v.plate:tr('Boş','Free')}"><small>${nameOf(i)}</small>${v?car(v.size,v.color):'P'}<span>${v?v.plate:sizeOf(capacity(i))}</span></button>`
 }).join('');
 all('.bay').forEach((bay,j)=>bay.onclick=()=>{selected=floor*10+j;notice=null;render();$('bays').children[j].focus({preventScroll:true})});
 $('occupancy').textContent=tr('Tüm katlar','All floors')+' · '+count+'/30 '+tr('dolu','occupied');
 $('total').textContent=tr('Boş yer','Free spaces')+' · '+(30-count);
 info();
}
// The moving car follows a quarter turn, reversing out of a bay on departure.
function drive(index,v,entering){
 if(innerWidth<921){
  const map=$('lot').getBoundingClientRect();
  if(map.bottom>innerHeight-80 || map.top<70) $('lot').scrollIntoView({block:'center',behavior:'instant'});
 }
 if(matchMedia('(prefers-reduced-motion: reduce)').matches)return;
 const lot=$('lot'), bay=$('bays').children[index%10];
 const parked=bay.querySelector('svg');
 if(parked)parked.style.visibility='hidden';
 lot.insertAdjacentHTML('beforeend',car(v.size,v.color));
 const moving=lot.lastElementChild;
 moving.classList.add('moving');
 const w=lot.clientWidth,h=lot.clientHeight;
 const phone=matchMedia('(max-width:740px)').matches;
 const length=Math.min(bay.clientHeight*(phone ? .62 : .7),bay.clientWidth*1.28);
 moving.style.height=length+'px';
 const x=bay.offsetLeft+bay.clientWidth/2, sign=index%10<5?-1:1;
 const y=bay.offsetTop+bay.clientHeight/2-(phone?0:6.5), radius=Math.min(bay.clientWidth*.47,Math.abs(y-h/2)*.8);
 const frames=[];
 function point(cx,cy,angle,offset){frames.push({transform:`translate(-50%,-50%) translate(${cx}px,${cy}px) rotate(${angle}deg)`,offset})}
 const laneDistance=entering?x-radius+length:w+length-x+radius;
 const turnDistance=radius*Math.PI/2;
 const finalDistance=Math.abs(y-h/2)-radius;
 const distance=laneDistance+turnDistance+finalDistance;
 point(-length,h/2,90,0);
 for(let n=0;n<=30;n++){
  const a=n*Math.PI/60;
  point(x-radius+radius*Math.sin(a),h/2+sign*radius*(1-Math.cos(a)),90+sign*n*3,(laneDistance+turnDistance*n/30)/distance)
 }
 point(x,y,90+sign*90,1);
 if(!entering){
  frames[0].transform=`translate(-50%,-50%) translate(${w+length}px,${h/2}px) rotate(90deg)`;
  frames.reverse().forEach(frame=>frame.offset=1-frame.offset);
 }
 animation=moving.animate(frames,{duration:850+distance*1.6,easing:'cubic-bezier(.3,.1,.35,1)'});
 animation.onfinish=()=>{moving.remove();if(parked)parked.style.visibility='';animation=null};
}
$('entry').onsubmit=e=>{
 e.preventDefault();
 const plate=$('plate').value.replace(/\s/g,'').toUpperCase(),size=Number($('size').value);
 const fail=(...text)=>{
  selected=null;notice={error:true,text};render();
  if(innerWidth<921) $('notice').scrollIntoView({block:'center'});
  else $('plate').select();
 };
 if(!/^[A-Z0-9]{2,10}$/.test(plate))return fail('2–10 harf veya rakam gir (A–Z, 0–9).','Enter 2–10 letters or digits (A–Z, 0–9).');
 if(slots.some(v=>v?.plate===plate))return fail(plate+' zaten otoparkta.',plate+' is already parked.');
 const i=choose(slots.map((busy,id)=>({busy,id,size:capacity(id)})),size,$('strategy').selectedIndex===1);
 if(i===undefined)return fail('Bu boyuta uygun boş yer yok.','No free space fits this vehicle.');
 const v={plate,size,start:minute,color:colors[sequence++%colors.length]};
 slots[i]=v;floor=Math.floor(i/10);selected=i;notice=null;
 $('plate').value='';render();drive(i,v,true)
};
$('exit').onclick=()=>{
 const i=selected,v=slots[i];if(!v)return;
 const d=minute-v.start,sum=fee(d,v.size);
 slots[i]=null;selected=null;
 notice={text:[`${v.plate} çıkış yaptı · ${d} dk · Toplam ${sum} TL`,`${v.plate} checked out · ${d} min · Total ${sum} TL`]};
 render();drive(i,v,false)
};
$('qtr').onclick=()=>{minute+=15;info()};
$('hour').onclick=()=>{minute+=60;info()};
$('reset').onclick=reset;

let step=0;
function compare(){
 $('experiment').innerHTML=['First Fit','Smallest Fit'].map((label,j)=>{
  const sample=[{id:0,size:2},{id:1,size:0}];
  for(const size of [0,2].slice(0,step)){
   const id=choose(sample,size,j===0);
   if(id!==undefined)sample[id].busy={size};
  }
  return '<div class="case"><b>'+label+'</b>'+sample.map(s=>'<div>'+sizeOf(s.size)+(s.busy?car(s.busy.size,colors[s.busy.size]):'P')+'</div>').join('')+'<strong>'+sample.filter(s=>s.busy).length+'/2</strong></div>';
 }).join('');
}
$('race').onclick=()=>{
 $('race').disabled=true;step=1;compare();
 setTimeout(()=>{step=2;compare();$('race').disabled=false},1050)
};
const repo='https://github.com/burakgundus/SmartPark/blob/main/src/com/smartpark/';
let layer=0;
function architecture(){
 const layers=[
  [tr('Sunum','Presentation'),'ParkingDeskPanel','presentation/swing/',tr('Görevli plakayı ve araç boyutunu girer. Swing paneli checkIn çağrısını yapar. Kayıt tamamlanınca kat planı yenilenir ve araç hareket eder.','The attendant enters a plate and size. The Swing panel calls checkIn. Once the session is saved, the floor map refreshes and the car moves.')],
  [tr('Uygulama','Application'),'ParkingService','application/',tr('Servis aynı plakanın içeride olup olmadığını kontrol eder. Uygun yerleri ister, stratejinin seçimini doğrular ve oturumu kaydeder.','The service checks for duplicate plates, requests eligible spaces, verifies the strategy’s choice and saves the session.')],
  [tr('Alan modeli','Domain'),'ParkingLot','domain/',tr('ParkingLot dolu ve küçük kalan yerleri eler. Tahsis stratejisi kalan adaylar arasından seçer. Her oturum girişte geçerli olan tarifeyi saklar.','ParkingLot filters out occupied and undersized spaces. The strategy selects from the remaining candidates. Each session keeps the rate in effect at entry.')],
  [tr('Altyapı','Infrastructure'),'SqliteParkingSessionRepository','infrastructure/',tr('SQLite aktif oturumları kalıcı olarak saklar. Benzersiz indeksler aynı yer veya plaka için ikinci aktif kaydı önler. Sunum modunda kayıtlar bellekte kalır.','SQLite stores active sessions across restarts. Unique indexes prevent duplicate active plates or spaces. Demo mode uses in-memory storage.')]
 ];
 $('layers').innerHTML=layers.map(([name],i)=>`<button class="${i===layer?'selected':''}" aria-pressed="${i===layer}"><small>0${i+1}</small>${name}<i>${icon('arrow')}</i></button>`).join('');
 all('#layers button').forEach((el,i)=>el.onclick=()=>{layer=i;architecture();$('layers').children[i].focus({preventScroll:true})});
 const [name,cls,dir,description]=layers[layer];
 $('detail').innerHTML=`<h3>${name}</h3><code>${cls}.java</code><p>${description}</p><a class="more" href="${repo+dir+cls}.java">${tr('Kodu incele','View source')}<i>${icon('external')}</i></a>`;
}
function translate(){
 document.documentElement.lang=english?'en':'tr';
 document.title=tr('SmartPark — Akıllı otopark yönetimi','SmartPark — Smart parking management');
 labels.forEach(el=>el.textContent=english?el.dataset.en:el.dataset.tr);
 $('lang').querySelector('span').textContent=english?'EN':'TR';
 $('lang').setAttribute('aria-label',tr('Switch to English','Türkçeye geç'));
 $('patterns').innerHTML=[
 ['Builder','SmartParkSetup',tr('Saat, tarife, strateji ve kayıt yöntemini seçer. Demo saati ile kalıcı kaydın birlikte kullanılmasını engeller.','Configures the clock, rates, strategy and storage. It prevents combining the demo clock with permanent storage.')],
 ['Facade','ParkingService',tr('Swing ve konsol aynı checkIn ve checkOut metotlarını kullanır. Arayüz katmanı SQL sorgularıyla uğraşmaz.','Swing and the console call the same checkIn and checkOut methods. The interface stays independent of SQL.')],
 ['Strategy','SlotAllocationStrategy',tr('First Fit ilk uygun yeri seçer. Smallest Fit uygun yerlerin en küçüğünü seçerek büyük yerleri korur.','First Fit picks the first eligible space. Smallest Fit picks the smallest eligible space to preserve larger ones.')]
 ].map(([n,cls,d])=>`<article><b>${n}</b><code>${cls}</code><p>${d}</p></article>`).join('');
 $('bars').innerHTML=[[36500,19.43,11.3],[365000,81.08,11.17]].map(([count,...times])=>'<b>'+count.toLocaleString(document.documentElement.lang)+tr(' geçmiş kayıt',' closed sessions')+'</b>'+times.map(t=>`<div><i style="width:${t*.86}%"></i>${t.toFixed(2).replace('.',tr(',','.'))} ms</div>`).join('')).join('');
 render();compare();architecture()
}
$('lang').onclick=()=>{english=!english;try{localStorage.setItem('smartpark-lang',english?'en':'tr')}catch{} translate()};
reset();translate();
if('IntersectionObserver' in window && !matchMedia('(prefers-reduced-motion: reduce)').matches){
 const observer=new IntersectionObserver(entries=>{
  for(const entry of entries)if(entry.isIntersecting){
   observer.unobserve(entry.target);
   entry.target.classList.add('revealed');
   entry.target.animate([{opacity:.35,transform:'translateY(14px)'},{opacity:1,transform:'translateY(0)'}],{duration:480,easing:'ease-out'});
  }
 },{threshold:.07});
 all('.compare,.archgrid,#patterns,.perf,#team .wrap').forEach(el=>observer.observe(el));
}
