{
/* =========================================================
   Video muharriri — brauzerda ishlaydi, server talab qilmaydi.
   AI qismlari (Whisper, MediaPipe) ai/ papkasidagi fayllardan
   qurilmaning o'zida ishlaydi.
   ========================================================= */
const $=i=>document.getElementById(i);
const cv=$('cv'),ctx=cv.getContext('2d'),tl=$('tl'),tlin=$('tlin'),ruler=$('ruler'),props=$('props'),lib=$('lib'),stage=$('stage');
const ROWS={clips:$('tv'),ov:$('to'),texts:$('tt'),audio:$('ta')};

/* ---------- holat ---------- */
const M=new Map();          // media: id -> {id,name,type,file,url,dur,el,thumb}
const E=new Map();          // ijro elementlari: kalit -> {el,m,...audio zanjiri}
const blank=()=>({ratio:'16:9',bg:'#000000',clips:[],ov:[],texts:[],audio:[]});
let S=blank();
let sel=null,T=0,playing=false,pps=40,raf=0,t0=0,T0=0,drag=null,cdrag=null,exporting=false,rec=null,chunks=[],mime='',DL=null,AC=null,master=null,outDest=null,sample=false,tab='media',aiBusy=false,boxes=[],res=720;
const hist=[],fut=[];
const BASE={'16:9':[16,9],'9:16':[9,16],'1:1':[1,1],'4:5':[4,5],'21:9':[21,9]};
let W=1280,H=720;

const uid=()=>Math.random().toString(36).slice(2,9);
const clamp=(v,a,b)=>Math.min(b,Math.max(a,v));
const esc=s=>String(s).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const fmt=s=>{s=Math.max(0,s||0);const m=Math.floor(s/60),r=s-m*60;return String(m).padStart(2,'0')+':'+r.toFixed(1).padStart(4,'0')};
const fmtS=s=>s<60?(+s.toFixed(1))+'s':Math.floor(s/60)+':'+String(Math.round(s%60)).padStart(2,'0');
const easeOut=p=>1-Math.pow(1-p,3);
const backOut=p=>{const c=1.7;return 1+(c+1)*Math.pow(p-1,3)+c*Math.pow(p-1,2)};
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
const hex=h=>{h=String(h).replace('#','');return[0,2,4].map(i=>parseInt(h.substr(i,2),16)||0)};
const FX0={b:100,c:100,s:100,g:0,p:0,h:0,bl:0,v:0};
const PRE={'Asl':FX0,'Yorqin':{...FX0,b:108,c:112,s:140},'Kino':{...FX0,b:94,c:128,s:82,p:14,v:35},'Retro':{...FX0,b:104,c:90,s:78,p:48,v:25},'Qora-oq':{...FX0,b:102,c:125,s:0,g:100},'Sovuq':{...FX0,s:92,c:106,h:-14},'Iliq':{...FX0,b:104,s:118,p:18},'Tush':{...FX0,b:112,c:88,s:115,bl:1,v:20}};
const FONTS=['Onest','Montserrat','Bebas Neue','Oswald','Playfair Display','Lobster','Caveat','Roboto Mono'];
const TP=[
 {n:'Sarlavha',font:'Montserrat',size:10,bold:true,color:'#ffffff',st:'shadow',anim:'pop',y:.45},
 {n:'Subtitr',font:'Onest',size:5,bold:true,color:'#ffffff',st:'box',bgc:'#000000',anim:'fade',y:.86},
 {n:'Neon',font:'Lobster',size:11,bold:false,color:'#ff3df2',st:'neon',anim:'fade',y:.5},
 {n:'Kontur',font:'Bebas Neue',size:15,bold:false,color:'#ffe600',st:'outline',bgc:'#000000',anim:'slide',y:.5},
 {n:'Qo\'l yozuvi',font:'Caveat',size:11,bold:true,color:'#ffffff',st:'shadow',anim:'type',y:.5},
 {n:'Kinematik',font:'Playfair Display',size:7,bold:false,color:'#f5f0e6',st:'none',anim:'fade',y:.5},
 {n:'Plashka',font:'Oswald',size:6,bold:true,color:'#111111',st:'box',bgc:'#ffd400',anim:'slide',y:.8},
 {n:'Terminal',font:'Roboto Mono',size:5,bold:false,color:'#00ff9c',st:'none',anim:'type',y:.5},
];
const CAPST={sub:TP[1],kontur:{...TP[3],size:9,anim:'pop',y:.8},oddiy:{...TP[0],size:6,anim:'fade',y:.84,font:'Onest'}};
const FMT={pct:v=>Math.round(v)+'%',sec:v=>(+v).toFixed(1)+' s',deg:v=>Math.round(v)+'°',x100:v=>Math.round(v*100)+'%',raw:v=>(+v).toFixed(1),px:v=>(+v).toFixed(1)+' px'};

self.claude?.use?.('downloads').then(d=>{DL=d}).catch(()=>{});
/* Android ilovasida: fayllarni telefonning Download papkasiga saqlash */
if(self.AndroidBridge){DL={save:async({filename,data})=>{
 const blob=data instanceof Blob?data:new Blob([data]),id=AndroidBridge.begin(filename),CH=3*1024*1024;
 for(let o=0;o<blob.size;o+=CH){const b=new Uint8Array(await blob.slice(o,o+CH).arrayBuffer());let s='';for(let i=0;i<b.length;i+=0x8000)s+=String.fromCharCode.apply(null,b.subarray(i,i+0x8000));if(AndroidBridge.chunk(id,btoa(s))!=='ok')throw{code:'unavailable',message:'yozib bo\'lmadi'}}
 const r=AndroidBridge.end(id);if(r!=='ok')throw{code:'unavailable',message:r};return{status:'saved'}}}}

function toast(m,ms=2800){const t=$('toast');t.textContent=m;t.classList.add('show');clearTimeout(t._t);t._t=setTimeout(()=>t.classList.remove('show'),ms)}

/* ---------- tarix (undo/redo) ---------- */
function commit(){const j=JSON.stringify(S);if(hist[hist.length-1]!==j)hist.push(j);if(hist.length>200)hist.shift();fut.length=0;updUndo()}
function undo(){if(!hist.length)return;fut.push(JSON.stringify(S));S=JSON.parse(hist.pop());afterHist()}
function redo(){if(!fut.length)return;hist.push(JSON.stringify(S));S=JSON.parse(fut.pop());afterHist()}
function afterHist(){if(sel&&!S[sel.k].some(x=>x.id===sel.id))sel=null;setDims();renderAll();updUndo()}
function updUndo(){$('undo').disabled=!hist.length;$('redo').disabled=!fut.length}

/* ---------- model ---------- */
function layout(){let s=0;return S.clips.map(c=>{const len=(c.out-c.in)/c.speed;const o={...c,start:s,len};s+=len;return o})}
function vEnd(){const L=layout(),l=L[L.length-1];return l?l.start+l.len:0}
function total(){return Math.max(vEnd(),...S.ov.map(o=>o.start+o.dur),...S.texts.map(x=>x.start+x.dur),...S.audio.map(a=>a.start+(a.out-a.in)),0)}
const cur=()=>sel&&S[sel.k]&&S[sel.k].find(x=>x.id===sel.id);
const find=(k,id)=>S[k].find(x=>x.id===id);
function fix(o,k){
 if(!o)return;const m=M.get(o.mid);
 if(k==='clips'){if(m&&m.type==='video'){o.in=clamp(+o.in||0,0,m.dur-.1);o.out=clamp(+o.out||0,o.in+.1,m.dur)}else{o.in=0;o.out=clamp(+o.out||0,.2,3600)}o.sc=clamp(+o.sc||1,.1,5)}
 else if(k==='ov'){o.start=Math.max(0,+o.start||0);o.dur=Math.max(.2,+o.dur||.2);if(m&&m.type==='video'){o.in=clamp(+o.in||0,0,m.dur-.1);o.dur=Math.min(o.dur,(m.dur-o.in)/o.speed)}o.sc=clamp(+o.sc||.3,.02,3)}
 else if(k==='texts'){o.start=Math.max(0,+o.start||0);o.dur=Math.max(.2,+o.dur||.2);o.size=clamp(+o.size||5,1,40)}
 else if(k==='audio'&&m){o.in=clamp(+o.in||0,0,m.dur-.1);o.out=clamp(+o.out||0,o.in+.1,m.dur);o.start=Math.max(0,+o.start||0)}
}
function newClip(m){return{id:uid(),mid:m.id,in:0,out:m.type==='image'?4:m.dur,speed:1,vol:1,den:false,fit:m.type==='image'?'cover':'contain',zoom:m.type==='image',sc:1,x:0,y:0,rot:0,flip:false,fi:0,fo:0,tr:'none',trd:.6,fx:{...FX0},bg:'none',bgc:'#1e88e5',ck:{on:false,c:'#00ff00',t:35}}}
function newOv(m,extra){return{id:uid(),kind:'media',mid:m?m.id:null,start:T,dur:m&&m.type==='video'?Math.min(m.dur,8):4,in:0,speed:1,vol:1,x:.74,y:.28,sc:.36,rot:0,op:1,rad:6,bw:0,bc:'#ffffff',shadow:true,flip:false,anim:'pop',fx:{...FX0},bg:'none',bgc:'#1e88e5',ck:{on:false,c:'#00ff00',t:35},...extra}}
function newText(p,extra){return{id:uid(),text:'Matningiz',start:T,dur:3,size:p.size,color:p.color,font:p.font,bold:!!p.bold,st:p.st,bgc:p.bgc||'#000000',anim:p.anim,x:.5,y:p.y,cap:false,...extra}}

/* ---------- media import ---------- */
const once=(el,ev,ms=15000)=>new Promise((r,j)=>{const to=setTimeout(()=>j(new Error('timeout')),ms);el.addEventListener(ev,()=>{clearTimeout(to);r()},{once:true});el.addEventListener('error',()=>{clearTimeout(to);j(new Error('load'))},{once:true})});
const seekTo=(el,t)=>new Promise(r=>{const to=setTimeout(r,3000);el.addEventListener('seeked',()=>{clearTimeout(to);r()},{once:true});el.currentTime=t});
async function grab(el,t){await seekTo(el,t);try{const c=document.createElement('canvas');c.height=80;c.width=Math.round(80*el.videoWidth/el.videoHeight)||142;c.getContext('2d').drawImage(el,0,0,c.width,c.height);return c.toDataURL('image/jpeg',.7)}catch(e){return ''}}
async function addFiles(files,auto=true){
 const added=[];
 for(const f of files){
  const type=(f.type||'').split('/')[0];
  if(!['video','image','audio'].includes(type)){toast(f.name+' — bu fayl turi qo\'llanmaydi');continue}
  const m={id:uid(),name:f.name,type,file:f,url:URL.createObjectURL(f),dur:4,thumb:''};
  try{
   if(type==='image'){const img=new Image();img.src=m.url;await img.decode();m.el=img;m.thumb=m.url;m.w=img.naturalWidth;m.h=img.naturalHeight}
   else{
    const el=document.createElement(type);el.preload='auto';el.playsInline=true;el.src=m.url;$('hidden').appendChild(el);
    await once(el,'loadedmetadata');
    if(!isFinite(el.duration)){await new Promise(r=>{el.ontimeupdate=()=>{el.ontimeupdate=null;r()};el.currentTime=1e7});await seekTo(el,0)}
    m.dur=el.duration;m.w=el.videoWidth||16;m.h=el.videoHeight||9;
    if(type==='video'){if(el.readyState<2)await once(el,'loadeddata');m.thumb=await grab(el,Math.min(1,m.dur/3))}
    el.addEventListener('seeked',()=>{if(!playing)schedDraw()});
    E.set('m:'+m.id,{el,m});
   }
  }catch(e){toast(f.name+' — faylni ochib bo\'lmadi');continue}
  M.set(m.id,m);added.push(m);
  if(auto){commit();if(type==='audio')S.audio.push(newAudio(m,0));else S.clips.push(newClip(m))}
 }
 if(auto)renderAll();
 if(type0(added)==='audio')drawWaves();
 return added;
}
const type0=a=>a[0]&&a[0].type;
function newAudio(m,start){return{id:uid(),mid:m.id,start,in:0,out:m.dur,vol:.8,afi:0,afo:0,den:false}}
function addMedia(mid,where){
 const m=M.get(mid);if(!m)return;commit();
 if(m.type==='audio'||where==='audio'){const a=newAudio(m,T);S.audio.push(a);sel={k:'audio',id:a.id}}
 else if(where==='ov'){const o=newOv(m);S.ov.push(o);sel={k:'ov',id:o.id}}
 else{const c=newClip(m);S.clips.push(c);sel={k:'clips',id:c.id}}
 sampleOff();renderAll();
}

/* ---------- audio grafi ---------- */
function ensureAudio(){if(AC)return;try{AC=new AudioContext();master=AC.createGain();master.connect(AC.destination);outDest=AC.createMediaStreamDestination();master.connect(outDest)}catch(e){AC=null}}
function ent(key,m){let e=E.get(key);if(!e){const el=document.createElement(m.type==='audio'?'audio':'video');el.preload='auto';el.playsInline=true;el.src=m.url;$('hidden').appendChild(el);el.addEventListener('seeked',()=>{if(!playing)schedDraw()});e={el,m};E.set(key,e)}return e}
function chain(e){
 if(!AC||e.g)return;
 const s=AC.createMediaElementSource(e.el);
 e.hp=AC.createBiquadFilter();e.hp.type='highpass';e.lp=AC.createBiquadFilter();e.lp.type='lowpass';e.cp=AC.createDynamicsCompressor();e.g=AC.createGain();
 s.connect(e.hp);e.hp.connect(e.lp);e.lp.connect(e.cp);e.cp.connect(e.g);e.g.connect(master);e.den=null;setDen(e,false);
}
function setDen(e,on){if(!e.hp||e.den===on)return;e.den=on;e.hp.frequency.value=on?90:10;e.lp.frequency.value=on?7800:22000;e.cp.threshold.value=on?-30:0;e.cp.ratio.value=on?4:1;e.cp.knee.value=on?12:0}
function drive(need,e,lt,rate,vol,play,den){
 need.add(e);const el=e.el;
 if(el.playbackRate!==rate)el.playbackRate=rate;
 if(AC){chain(e);e.g.gain.value=Math.max(0,vol)*(den?1.6:1);setDen(e,!!den)}else el.volume=clamp(vol,0,1);
 if(play){if(Math.abs(el.currentTime-lt)>.3)el.currentTime=lt;if(el.paused)el.play().catch(()=>{})}
 else{if(!el.paused)el.pause();if(Math.abs(el.currentTime-lt)>.02)el.currentTime=lt}
}
function sync(t,play){
 const need=new Set(),c=activeAt(t);
 if(c){const m=M.get(c.mid);if(m&&m.type==='video'){const lt=t-c.start;let a=1;if(c.fi>0)a=Math.min(a,lt/c.fi);if(c.fo>0)a=Math.min(a,(c.len-lt)/c.fo);drive(need,ent('m:'+c.mid,m),c.in+lt*c.speed,c.speed,c.vol*clamp(a,0,1),play,c.den)}}
 for(const o of S.ov){const m=M.get(o.mid);if(!m||m.type!=='video'||t<o.start||t>=o.start+o.dur)continue;drive(need,ent('o:'+o.id,m),o.in+(t-o.start)*o.speed,o.speed,o.vol,play,false)}
 for(const a of S.audio){const m=M.get(a.mid);if(!m)continue;const p=t-a.start,lt=a.in+p,len=a.out-a.in;if(p<0||lt>=a.out)continue;let f=1;if(a.afi>0)f=Math.min(f,p/a.afi);if(a.afo>0)f=Math.min(f,(len-p)/a.afo);drive(need,ent('a:'+a.id,m),lt,1,a.vol*clamp(f,0,1),play,a.den)}
 for(const e of E.values())if(!need.has(e)&&!e.el.paused)e.el.pause();
}

/* ---------- AI: fon ajratish (MediaPipe Selfie Segmentation) ---------- */
let SEG=null,segState='off',segP=null,segLast=null,segLock=Promise.resolve();
const SEGC=new Map(),SEGT=new Map(),segBusy=new Set();
function loadSeg(){
 if(segP)return segP;
 segState='loading';aiStatus();
 const addS=src=>new Promise((res,rej)=>{const s=document.createElement('script');s.src=src;s.onload=res;s.onerror=()=>rej(new Error('Fon modeli fayli yuklanmadi'));document.head.appendChild(s)});
 segP=addS('ai/binfetch.js').then(()=>{self.installBinFetch(new URL('ai/',location.href).href)}).then(()=>new Promise((res,rej)=>{const s=document.createElement('script');s.src='ai/mp/selfie_segmentation.js';s.onload=res;s.onerror=()=>rej(new Error('Fon modeli fayli yuklanmadi'));document.head.appendChild(s)}))
 .then(async()=>{SEG=new self.SelfieSegmentation({locateFile:f=>'ai/mp/'+f});SEG.setOptions({modelSelection:1,selfieMode:false});SEG.onResults(r=>{segLast=r.segmentationMask});await SEG.initialize();segState='ready';aiStatus();if(!playing)schedDraw()})
 .catch(e=>{segState='err';segP=null;aiStatus();toast('Fon modeli ishga tushmadi: '+e.message,5000);throw e});
 return segP;
}
function segFrame(el,target){
 const run=segLock.then(async()=>{segLast=null;await SEG.send({image:el});if(!segLast)return null;const c=target||document.createElement('canvas');if(c.width!==segLast.width)c.width=segLast.width;if(c.height!==segLast.height)c.height=segLast.height;const g=c.getContext('2d');g.clearRect(0,0,c.width,c.height);g.drawImage(segLast,0,0);return c});
 segLock=run.catch(()=>{});return run;
}
function requestSeg(key,el){
 if(segState==='off'){loadSeg().catch(()=>{});return}
 if(segState!=='ready'||segBusy.has(key))return;
 const stamp=el.tagName==='IMG'?el.src:el.currentTime;
 if(!playing&&SEGT.get(key)===stamp&&SEGC.has(key))return;
 segBusy.add(key);
 segFrame(el,SEGC.get(key)).then(c=>{segBusy.delete(key);if(c){SEGC.set(key,c);SEGT.set(key,stamp);if(!playing)schedDraw()}}).catch(()=>segBusy.delete(key));
}

/* ---------- rasm qayta ishlash: fon + xromakey ---------- */
const WC=new Map(),pc=document.createElement('canvas'),px=pc.getContext('2d');
function work(key,w,h){let c=WC.get(key);if(!c){c=document.createElement('canvas');WC.set(key,c)}if(c.width!==w)c.width=w;if(c.height!==h)c.height=h;return c}
function processed(it,key,el,sw,sh){
 const needCk=it.ck&&it.ck.on,needBg=it.bg&&it.bg!=='none';
 if(!needCk&&!needBg)return el;
 const k=Math.min(1,(needCk?640:960)/Math.max(sw,sh)),w=Math.round(sw*k),h=Math.round(sh*k);
 const out=work(key,w,h),o=out.getContext('2d',{willReadFrequently:needCk});
 o.clearRect(0,0,w,h);
 const mask=needBg?(requestSeg(key,el),SEGC.get(key)):null;
 if(mask){
  if(pc.width!==w)pc.width=w;if(pc.height!==h)pc.height=h;
  px.globalCompositeOperation='source-over';px.clearRect(0,0,w,h);px.drawImage(mask,0,0,w,h);px.globalCompositeOperation='source-in';px.drawImage(el,0,0,w,h);px.globalCompositeOperation='source-over';
  if(it.bg==='blur'){o.filter=`blur(${Math.round(w/60)}px)`;o.drawImage(el,-w*.03,-h*.03,w*1.06,h*1.06);o.filter='none'}
  else if(it.bg==='color'){o.fillStyle=it.bgc||'#1e88e5';o.fillRect(0,0,w,h)}
  o.drawImage(pc,0,0);
 }else o.drawImage(el,0,0,w,h);
 if(needCk)chroma(o,w,h,it.ck);
 return out;
}
function chroma(o,w,h,ck){
 const d=o.getImageData(0,0,w,h),p=d.data,[kr,kg,kb]=hex(ck.c),tol=ck.t*2.2,soft=tol*.35;
 const gk=kg>kr&&kg>kb,bk=kb>kr&&kb>kg;
 for(let i=0;i<p.length;i+=4){
  const dr=p[i]-kr,dg=p[i+1]-kg,db=p[i+2]-kb,dist=Math.sqrt(dr*dr+dg*dg+db*db);
  if(dist<tol)p[i+3]=0;
  else if(dist<tol+soft){p[i+3]=p[i+3]*(dist-tol)/soft;if(gk)p[i+1]=Math.min(p[i+1],Math.max(p[i],p[i+2]));else if(bk)p[i+2]=Math.min(p[i+2],Math.max(p[i],p[i+1]))}
 }
 o.putImageData(d,0,0);
}

/* ---------- chizish ---------- */
function activeAt(t){return layout().find(c=>t>=c.start&&t<c.start+c.len)}
function srcSize(m,el){return m.type==='image'?[el.naturalWidth,el.naturalHeight]:[el.videoWidth,el.videoHeight]}
function fxStr(f,extra=0){if(!f)return 'none';const bl=(f.bl||0)+extra;if(f.b===100&&f.c===100&&f.s===100&&!f.g&&!f.p&&!f.h&&bl<=0)return 'none';return `brightness(${f.b}%) contrast(${f.c}%) saturate(${f.s}%) grayscale(${f.g}%) sepia(${f.p}%) hue-rotate(${f.h}deg)${bl>0?` blur(${bl*Math.min(W,H)/720}px)`:''}`}
function rrect(x,y,w,h,r){ctx.beginPath();r=Math.max(0,Math.min(r,w/2,h/2));if(ctx.roundRect)ctx.roundRect(x,y,w,h,r);else ctx.rect(x,y,w,h)}
function vignette(v){const g=ctx.createRadialGradient(W/2,H/2,Math.min(W,H)*.3,W/2,H/2,Math.hypot(W,H)/2);g.addColorStop(0,'rgba(0,0,0,0)');g.addColorStop(1,`rgba(0,0,0,${v/100})`);ctx.fillStyle=g;ctx.fillRect(0,0,W,H)}
let drawQ=0;function schedDraw(){if(drawQ)return;drawQ=requestAnimationFrame(()=>{drawQ=0;if(!playing)draw(T)})}
function draw(t){
 boxes=[];ctx.save();ctx.globalAlpha=1;ctx.filter='none';ctx.fillStyle=S.bg||'#000';ctx.fillRect(0,0,W,H);ctx.restore();
 drawMain(t);
 for(const o of S.ov)if(t>=o.start&&t<o.start+o.dur)drawOv(o,t);
 for(const x of S.texts)if(t>=x.start&&t<x.start+x.dur)drawText(x,t);
 if(!exporting&&!playing&&sel){const b=boxes.find(b=>b.k===sel.k&&b.id===sel.id);if(b){ctx.save();ctx.strokeStyle='#ff5a36';ctx.lineWidth=Math.max(2,W/500);ctx.setLineDash([W/80,W/120]);ctx.strokeRect(b.x,b.y,b.w,b.h);ctx.restore()}}
}
function drawMain(t){
 const c=activeAt(t);if(!c)return;const m=M.get(c.mid);if(!m)return;
 const el=m.type==='image'?m.el:ent('m:'+c.mid,m).el,[sw,sh]=srcSize(m,el);
 if(!sw||!sh||(m.type==='video'&&el.readyState<2))return;
 const lt=t-c.start,img=processed(c,'m:'+c.id,el,sw,sh);
 let a=1;if(c.fi>0)a=Math.min(a,lt/c.fi);if(c.fo>0)a=Math.min(a,(c.len-lt)/c.fo);
 let tx=0,ty=0,ts=1,tr=0,flash=0,wipe=1,tb=0;
 if(c.tr&&c.tr!=='none'&&lt<c.trd){const p=lt/c.trd,e=easeOut(p);switch(c.tr){
  case 'fade':a*=p;break;case 'flash':flash=1-p;break;case 'slide':tx=(1-e)*W;break;case 'up':ty=(1-e)*H;break;
  case 'zoom':ts=1+(1-e)*.6;a*=p;break;case 'wipe':wipe=e;break;case 'spin':tr=(1-e)*Math.PI/2;ts=.4+.6*e;a*=Math.min(1,p*2);break;case 'blur':tb=(1-p)*24;break}}
 let k=c.fit==='cover'?Math.max(W/sw,H/sh):Math.min(W/sw,H/sh);
 if(c.zoom)k*=1+.12*(lt/c.len);
 k*=c.sc;const dw=sw*k,dh=sh*k,cx=W/2+c.x*W+tx,cy=H/2+c.y*H+ty;
 ctx.save();
 if(wipe<1){ctx.beginPath();ctx.rect(0,0,W*wipe,H);ctx.clip()}
 ctx.globalAlpha=clamp(a,0,1);
 if(c.fit==='blur'){const kb=Math.max(W/sw,H/sh)*1.1;ctx.filter=`blur(${Math.round(Math.min(W,H)/28)}px) brightness(70%)`;ctx.drawImage(img,(W-sw*kb)/2,(H-sh*kb)/2,sw*kb,sh*kb)}
 ctx.filter=fxStr(c.fx,tb);
 ctx.translate(cx,cy);ctx.rotate(c.rot*Math.PI/180+tr);ctx.scale((c.flip?-1:1)*ts,ts);
 ctx.drawImage(img,-dw/2,-dh/2,dw,dh);
 ctx.restore();
 if(c.fx&&c.fx.v>0)vignette(c.fx.v);
 if(flash>0){ctx.fillStyle=`rgba(255,255,255,${flash})`;ctx.fillRect(0,0,W,H)}
 boxes.push({k:'clips',id:c.id,x:Math.max(0,cx-dw/2),y:Math.max(0,cy-dh/2),w:Math.min(W,dw),h:Math.min(H,dh)});
}
function drawOv(o,t){
 const lt=t-o.start,ai=clamp(lt/.4,0,1),ao=clamp((o.dur-lt)/.3,0,1);
 let a=o.op,s=1,dy=0;
 if(o.anim==='fade')a*=ai;else if(o.anim==='pop'){s=ai<1?backOut(ai):1;a*=Math.min(1,ai*2)}else if(o.anim==='slide'){dy=(1-easeOut(ai))*H*.15;a*=ai}
 if(o.anim!=='none')a*=ao;
 const w=o.sc*W;let h,img=null;
 if(o.kind==='shape')h=w*o.ar;
 else{const m=M.get(o.mid);if(!m)return;const el=m.type==='image'?m.el:ent('o:'+o.id,m).el,[sw,sh]=srcSize(m,el);if(!sw||(m.type==='video'&&el.readyState<2))return;h=w*sh/sw;img=processed(o,'o:'+o.id,el,sw,sh)}
 const cx=o.x*W,cy=o.y*H+dy,r=(o.rad||0)/100*Math.min(w,h)/2;
 ctx.save();ctx.globalAlpha=clamp(a,0,1);ctx.translate(cx,cy);ctx.rotate((o.rot||0)*Math.PI/180);ctx.scale(s*(o.flip?-1:1),s);
 if(o.shadow){ctx.shadowColor='rgba(0,0,0,.45)';ctx.shadowBlur=Math.min(W,H)*.03;ctx.shadowOffsetY=Math.min(W,H)*.01}
 if(o.kind==='shape'){
  ctx.fillStyle=o.color;
  if(o.shape==='circle'){ctx.beginPath();ctx.ellipse(0,0,w/2,h/2,0,0,Math.PI*2);ctx.fill()}
  else if(o.shape==='frame'){ctx.shadowBlur=0;ctx.strokeStyle=o.color;ctx.lineWidth=Math.max(2,w*.03);rrect(-w/2,-h/2,w,h,r);ctx.stroke()}
  else{rrect(-w/2,-h/2,w,h,r);ctx.fill()}
 }else{
  const bg=img!==M.get(o.mid).el&&(o.bg!=='none'||(o.ck&&o.ck.on));
  if(!bg){rrect(-w/2,-h/2,w,h,r);ctx.fillStyle='#000';ctx.fill();ctx.shadowColor='transparent';ctx.save();rrect(-w/2,-h/2,w,h,r);ctx.clip()}
  ctx.filter=fxStr(o.fx);ctx.drawImage(img,-w/2,-h/2,w,h);ctx.filter='none';
  if(!bg){ctx.restore();if(o.bw>0){ctx.shadowColor='transparent';ctx.strokeStyle=o.bc;ctx.lineWidth=o.bw/100*Math.min(W,H)*.05;rrect(-w/2,-h/2,w,h,r);ctx.stroke()}}
 }
 ctx.restore();
 boxes.push({k:'ov',id:o.id,x:cx-w*s/2,y:cy-h*s/2,w:w*s,h:h*s});
}
const LF=new Set();
function ensureFont(f,b){const key=f+b;if(LF.has(key)||!document.fonts)return;LF.add(key);document.fonts.load(`${b?700:400} 40px "${f}"`).then(()=>{if(!playing)schedDraw()}).catch(()=>{})}
function drawText(x,t){
 ensureFont(x.font,x.bold);
 const lt=t-x.start,fs=x.size/100*Math.min(W,H),lh=fs*1.2;
 const full=String(x.text);let str=full;
 if(x.anim==='type'){const n=Math.ceil(full.length*clamp(lt/Math.min(1.5,x.dur*.6),0,1));str=full.slice(0,n)}
 const ai=clamp(lt/.35,0,1),ao=clamp((x.dur-lt)/.3,0,1);let a=1,s=1,dy=0;
 switch(x.anim){case 'fade':a=Math.min(ai,ao);break;case 'pop':s=ai<1?backOut(ai):1;a=Math.min(1,ai*3,ao);break;case 'slide':dy=(1-easeOut(ai))*fs*1.4;a=Math.min(ai,ao);break;case 'bounce':s=1+Math.abs(Math.sin(lt*5))*.06;a=Math.min(ai*2,ao,1);break;case 'type':a=ao;break}
 ctx.save();ctx.font=`${x.bold?700:400} ${fs}px "${x.font}", Onest, sans-serif`;ctx.textAlign='center';ctx.textBaseline='middle';
 const L=full.split('\n'),shown=str.split('\n'),mw=Math.max(1,...L.map(l=>ctx.measureText(l).width)),bh=L.length*lh,cx=x.x*W,cy=x.y*H+dy;
 ctx.translate(cx,cy);ctx.scale(s,s);ctx.globalAlpha=clamp(a,0,1);
 const y0=-bh/2+lh/2;
 if(x.st==='box'){ctx.save();ctx.globalAlpha*=.82;ctx.fillStyle=x.bgc;rrect(-mw/2-fs*.45,-bh/2-fs*.2,mw+fs*.9,bh+fs*.4,fs*.25);ctx.fill();ctx.restore()}
 shown.forEach((l,i)=>{const y=y0+i*lh;
  if(x.st==='outline'){ctx.lineWidth=fs*.16;ctx.lineJoin='round';ctx.strokeStyle=x.bgc;ctx.strokeText(l,0,y)}
  if(x.st==='shadow'){ctx.shadowColor='rgba(0,0,0,.75)';ctx.shadowBlur=fs*.22;ctx.shadowOffsetY=fs*.06}
  if(x.st==='neon'){ctx.shadowColor=x.color;ctx.shadowBlur=fs*.7;ctx.fillStyle=x.color;ctx.fillText(l,0,y);ctx.fillText(l,0,y)}
  ctx.fillStyle=x.st==='neon'?'#ffffff':x.color;ctx.fillText(l,0,y);ctx.shadowBlur=0;ctx.shadowOffsetY=0;ctx.shadowColor='transparent'});
 ctx.restore();
 boxes.push({k:'texts',id:x.id,x:cx-(mw/2+fs*.45)*s,y:cy-(bh/2+fs*.2)*s,w:(mw+fs*.9)*s,h:(bh+fs*.4)*s});
}

/* ---------- ijro ---------- */
function seek(t){T=clamp(t,0,Math.max(total(),0));sync(T,false);draw(T);updTime()}
function updTime(){$('time').innerHTML=`${fmt(T)} <span>/ ${fmt(total())}</span>`;$('ph').style.left=T*pps+'px'}
function play(){if(!total())return toast('Avval fayl qo\'shing');ensureAudio();if(AC)AC.resume().catch(()=>{});if(T>=total()-.05)T=0;playing=true;t0=performance.now();T0=T;setPlayIcon();loop()}
function pause(){playing=false;cancelAnimationFrame(raf);sync(T,false);draw(T);setPlayIcon()}
function loop(){
 T=T0+(performance.now()-t0)/1000;const tot=total();
 if(T>=tot){T=tot;pause();updTime();if(exporting)setTimeout(()=>{if(rec&&rec.state!=='inactive')rec.stop()},250);return}
 sync(T,true);draw(T);updTime();
 if(exporting){const b=document.querySelector('#mbox .prog div');if(b)b.style.width=(T/tot*100)+'%'}
 else{const x=T*pps;if(x>tl.scrollLeft+tl.clientWidth-40||x<tl.scrollLeft)tl.scrollLeft=x-40}
 raf=requestAnimationFrame(loop);
}
function setPlayIcon(){$('play').innerHTML=playing?'<svg viewBox="0 0 24 24"><path d="M6 4h4v16H6zM14 4h4v16h-4z"/></svg>':'<svg viewBox="0 0 24 24"><path d="M7 4v16l13-8z"/></svg>';$('play').setAttribute('aria-label',playing?'Pauza':'Ijro etish')}

/* ---------- kadr o'lchami ---------- */
function dimsFor(r,short){const[a,b]=BASE[r];return a>=b?[Math.round(short*a/b/2)*2,short]:[short,Math.round(short*b/a/2)*2]}
function setDims(){[W,H]=dimsFor(S.ratio,res);if(cv.width!==W||cv.height!==H){cv.width=W;cv.height=H}fitCanvas()}
function fitCanvas(){const b=stage.getBoundingClientRect(),pad=window.innerWidth<900?16:28,k=Math.min((b.width-pad)/W,(b.height-pad)/H);cv.style.width=Math.max(10,W*k)+'px';cv.style.height=Math.max(10,H*k)+'px'}
const ro=new ResizeObserver(()=>{fitCanvas();renderTimeline()});ro.observe(stage);

/* ---------- timeline ---------- */
const isSel=(k,id)=>sel&&sel.k===k&&sel.id===id;
function renderTimeline(){
 const tot=total(),width=Math.max(tl.clientWidth,(tot+6)*pps);tlin.style.width=width+'px';
 const step=[.5,1,2,5,10,15,30,60,120].find(s=>s*pps>=56)||300;let r='';
 for(let s=0;s*pps<width;s+=step)r+=`<span style="left:${s*pps}px">${fmtS(s)}</span>`;ruler.innerHTML=r;
 const dragX=(k,id)=>drag&&drag.type==='move'&&drag.k==='clips'&&k==='clips'&&drag.id===id&&drag.moved?`transform:translateX(${drag.dx}px);z-index:5;opacity:.8;`:'';
 ROWS.clips.innerHTML=layout().map(c=>{const m=M.get(c.mid)||{name:'?',thumb:''};const ic=(c.tr!=='none'?'<span class="tx" title="O\'tish">⇢</span>':'');
  return `<div class="clip v${isSel('clips',c.id)?' on':''}" data-k="clips" data-id="${c.id}" style="left:${c.start*pps}px;width:${Math.max(4,c.len*pps)}px;${dragX('clips',c.id)}${m.thumb?`background-image:url('${m.thumb}')`:''}">${ic}<b>${esc(m.name)}</b>${c.speed!==1?`<em>${c.speed}×</em>`:''}${c.bg!=='none'||c.ck.on?'<em>AI</em>':''}<i class="h" data-e="l"></i><i class="h" data-e="r"></i></div>`}).join('');
 ROWS.ov.innerHTML=S.ov.map(o=>{const m=M.get(o.mid);const nm=o.kind==='shape'?({rect:'To\'rtburchak',circle:'Doira',frame:'Ramka',bar:'Plashka'}[o.shape]||'Shakl'):(m?m.name:'?');
  return `<div class="clip o${isSel('ov',o.id)?' on':''}" data-k="ov" data-id="${o.id}" style="left:${o.start*pps}px;width:${Math.max(4,o.dur*pps)}px;${m&&m.thumb?`background-image:url('${m.thumb}')`:o.kind==='shape'?`background:${esc(o.color)}`:''}"><b>${esc(nm)}</b><i class="h" data-e="l"></i><i class="h" data-e="r"></i></div>`}).join('');
 ROWS.texts.innerHTML=S.texts.map(x=>`<div class="clip t${x.cap?' cap':''}${isSel('texts',x.id)?' on':''}" data-k="texts" data-id="${x.id}" style="left:${x.start*pps}px;width:${Math.max(4,x.dur*pps)}px"><b>${esc(String(x.text).split('\n')[0]||'Matn')}</b><i class="h" data-e="l"></i><i class="h" data-e="r"></i></div>`).join('');
 ROWS.audio.innerHTML=S.audio.map(a=>{const m=M.get(a.mid)||{name:'?'};return `<div class="clip a${isSel('audio',a.id)?' on':''}" data-k="audio" data-id="${a.id}" data-mid="${a.mid}" style="left:${a.start*pps}px;width:${Math.max(4,(a.out-a.in)*pps)}px"><canvas></canvas><b>♪ ${esc(m.name)}</b><i class="h" data-e="l"></i><i class="h" data-e="r"></i></div>`}).join('');
 drawWaves();updTime();
}
function drawWaves(){
 for(const d of ROWS.audio.querySelectorAll('.clip')){
  const a=find('audio',d.dataset.id),m=M.get(d.dataset.mid);if(!a||!m)continue;
  if(!m.peaks){if(!m.peaksP)m.peaksP=pcm(m,4000).then(x=>{const n=Math.ceil(m.dur*20),p=new Float32Array(n),win=200;for(let i=0;i<n;i++){let mx=0;for(let j=i*win;j<Math.min(x.length,(i+1)*win);j++)mx=Math.max(mx,Math.abs(x[j]));p[i]=mx}m.peaks=p;drawWaves()}).catch(()=>{});continue}
  const c=d.querySelector('canvas'),w=d.clientWidth,h=d.clientHeight;if(!w)continue;c.width=w;c.height=h;const g=c.getContext('2d');g.fillStyle='#04251c';
  for(let x=0;x<w;x+=2){const tt=a.in+x/pps,i=Math.floor(tt*20),v=m.peaks[i]||0,hh=Math.max(1,v*h*.9);g.fillRect(x,(h-hh)/2,1.5,hh)}
 }
}
const tAt=e=>Math.max(0,(e.clientX-tlin.getBoundingClientRect().left)/pps);
function snapT(t,ignore){const c=[0,T];for(const l of layout())c.push(l.start,l.start+l.len);for(const x of [...S.texts,...S.ov])if(x.id!==ignore)c.push(x.start,x.start+x.dur);for(const p of c)if(Math.abs(p-t)*pps<7)return p;return t}
tl.addEventListener('pointerdown',e=>{
 if(e.button>0||exporting)return;
 const h=e.target.closest('.h'),el=e.target.closest('.clip');
 if(!el){if(playing)pause();seek(tAt(e));drag={type:'seek'};if(e.target.closest('#ruler'))e.preventDefault();return}
 const k=el.dataset.k,id=el.dataset.id,o=find(k,id);if(!o)return;
 if(!isSel(k,id)){sel={k,id};renderProps()}
 drag={type:h?'trim':'move',edge:h&&h.dataset.e,k,id,x0:e.clientX,dx:0,orig:JSON.parse(JSON.stringify(o)),moved:false};
 renderTimeline();if(!playing)draw(T);e.preventDefault();
});
addEventListener('pointermove',e=>{
 if(cdrag)return canvasMove(e);
 if(!drag)return;if(drag.type==='seek'){seek(tAt(e));return}
 drag.dx=e.clientX-drag.x0;const dt=drag.dx/pps;
 if(!drag.moved){if(Math.abs(drag.dx)<4)return;commit();drag.moved=true}
 const o=find(drag.k,drag.id),g=drag.orig,m=M.get(o.mid);if(!o)return;
 if(drag.type==='trim'){
  if(drag.k==='clips'){const max=m.type==='video'?m.dur:3600;if(drag.edge==='l'){if(m.type==='video')o.in=clamp(g.in+dt*g.speed,0,g.out-.1);else o.out=clamp(g.out-dt,.2,3600)}else o.out=clamp(g.out+dt*g.speed,g.in+.1,max)}
  else if(drag.k==='texts'||drag.k==='ov'){
   if(drag.edge==='l'){let s=clamp(snapT(g.start+dt,o.id),0,g.start+g.dur-.2);if(drag.k==='ov'&&m&&m.type==='video'){const ni=g.in+(s-g.start)*g.speed;if(ni<0)s=g.start-g.in/g.speed;o.in=Math.max(0,g.in+(s-g.start)*g.speed)}o.start=s;o.dur=g.dur-(s-g.start)}
   else{o.dur=Math.max(.2,snapT(g.start+g.dur+dt,o.id)-g.start);fix(o,'ov'===drag.k?'ov':'texts')}}
  else{if(drag.edge==='l'){const d=Math.max(clamp(dt,-g.in,g.out-g.in-.1),-g.start);o.in=g.in+d;o.start=g.start+d}else o.out=clamp(g.out+dt,g.in+.1,m.dur)}
  renderProps(true);
 }else if(drag.k!=='clips'){
  let s=Math.max(0,g.start+dt);const len=drag.k==='audio'?g.out-g.in:g.dur;const s1=snapT(s,o.id),s2=snapT(s+len,o.id)-len;s=s1!==s?s1:s2;o.start=Math.max(0,s);renderProps(true)
 }
 renderTimeline();sync(T,false);draw(T);
});
const endDrag=e=>{
 if(cdrag){cdrag=null;renderProps();return}
 if(!drag)return;
 if(drag.type==='move'&&drag.k==='clips'&&drag.moved&&e.type==='pointerup'){const t=tAt(e),L=layout(),i=S.clips.findIndex(c=>c.id===drag.id),[c]=S.clips.splice(i,1);S.clips.splice(L.filter(x=>x.id!==drag.id&&x.start+x.len/2<t).length,0,c)}
 drag=null;renderTimeline();seek(T);
};
addEventListener('pointerup',endDrag);addEventListener('pointercancel',endDrag);

/* ---------- ko'rish oynasida sudrash ---------- */
function cpt(e){const r=cv.getBoundingClientRect();return[(e.clientX-r.left)*W/r.width,(e.clientY-r.top)*H/r.height]}
cv.addEventListener('pointerdown',e=>{
 if(exporting)return;if(playing)pause();
 const[x,y]=cpt(e);let hit=null;
 for(let i=boxes.length-1;i>=0;i--){const b=boxes[i];if(x>=b.x&&x<=b.x+b.w&&y>=b.y&&y<=b.y+b.h){hit=b;break}}
 if(!hit){sel=null;renderProps();renderTimeline();draw(T);return}
 sel={k:hit.k,id:hit.id};const o=find(hit.k,hit.id);
 cdrag={o,x0:x,y0:y,ox:o.x,oy:o.y,moved:false,k:hit.k};
 renderProps();renderTimeline();draw(T);e.preventDefault();
});
function canvasMove(e){
 const[x,y]=cpt(e),d=cdrag;let nx=d.ox+(x-d.x0)/W,ny=d.oy+(y-d.y0)/H;
 if(!d.moved){if(Math.hypot(x-d.x0,y-d.y0)<W/200)return;commit();d.moved=true}
 const cxv=d.k==='clips'?0:.5;if(Math.abs(nx-cxv)<.012)nx=cxv;if(Math.abs(ny-cxv)<.012)ny=cxv;
 d.o.x=nx;d.o.y=ny;draw(T);
}
let wheelT=0;
cv.addEventListener('wheel',e=>{
 const o=cur();if(!o||exporting||sel.k==='audio')return;e.preventDefault();
 if(performance.now()-wheelT>700)commit();wheelT=performance.now();
 const f=Math.exp(-e.deltaY*.0015);if(sel.k==='texts')o.size=clamp(o.size*f,1,40);else o.sc=clamp(o.sc*f,.02,5);
 draw(T);clearTimeout(cv._w);cv._w=setTimeout(()=>renderProps(),200);
},{passive:false});

/* ---------- chap panel ---------- */
document.getElementById('tabs').addEventListener('click',e=>{const b=e.target.closest('[data-tab]');if(!b)return;tab=b.dataset.tab;for(const x of document.querySelectorAll('#tabs button'))x.classList.toggle('on',x===b);renderLib()});
function renderLib(){
 if(tab==='media'){
  const items=[...M.values()];
  lib.innerHTML=`<button class="wide" data-act="open"><svg viewBox="0 0 24 24"><path d="M12 5v14M5 12h14"/></svg>Video, rasm, musiqa qo'shish</button>
  <h2>Media <span>${items.length}</span></h2>${sample?'<p class="note">Namuna loyiha ochilgan — o\'z fayllaringizni qo\'shsangiz, namuna olib tashlanadi.</p>':''}
  ${items.map(m=>`<div class="media"><div class="th" style="${m.thumb?`background-image:url('${m.thumb}')`:''}">${m.type==='audio'?'<svg viewBox="0 0 24 24"><path d="M9 18V5l12-2v13"/><circle cx="6" cy="18" r="3"/><circle cx="18" cy="16" r="3"/></svg>':''}</div><div><div class="nm">${esc(m.name)}</div><small>${{video:'Video',image:'Rasm',audio:'Audio'}[m.type]}${m.type!=='image'?' · '+fmt(m.dur):''}</small></div>
   <div class="mb">${m.type==='audio'?`<button data-add="${m.id}" data-w="audio">+ Audio qatori</button>`:`<button data-add="${m.id}" data-w="main">+ Asosiy</button><button data-add="${m.id}" data-w="ov">+ Ustqatlam</button>${m.type==='video'?`<button data-add="${m.id}" data-w="audio" title="Faqat ovozini qo'shish">♪</button>`:''}`}</div></div>`).join('')}
  ${items.length?'':'<p class="note">Hali fayl yo\'q. Fayllarni oynaga sudrab tashlashingiz ham mumkin.</p>'}`;
 }else if(tab==='text'){
  lib.innerHTML=`<h2>Matn shablonlari</h2><p class="note">Playhead turgan joyga qo'shiladi. Ko'rish oynasida sudrab joylang, g'ildirak bilan kattalashtiring.</p>
  <div class="tp">${TP.map((p,i)=>`<button data-tp="${i}" style="font-family:'${p.font}';font-weight:${p.bold?700:400};color:${p.st==='box'&&p.bgc!=='#000000'?'#111':p.color};${p.st==='box'?`background:${p.bgc}`:''};${p.st==='outline'?'-webkit-text-stroke:1px #000':''};${p.st==='neon'?`text-shadow:0 0 8px ${p.color}`:''}">${esc(p.n)}</button>`).join('')}</div>`;
 }else if(tab==='el'){
  lib.innerHTML=`<h2>Shakllar</h2><div class="el">
  <button data-sh="rect"><i style="width:44px;height:28px;border-radius:4px"></i>To'rtburchak</button>
  <button data-sh="circle"><i style="width:34px;height:34px;border-radius:50%"></i>Doira</button>
  <button data-sh="bar"><i style="width:56px;height:12px;border-radius:3px;background:var(--ac)"></i>Plashka</button>
  <button data-sh="frame"><i style="width:44px;height:30px;background:none;border:3px solid var(--ink);border-radius:4px"></i>Ramka</button></div>
  <h2>Tayyor bloklar</h2><div class="el">
  <button data-combo="lower"><i style="width:60px;height:14px;background:var(--ac)"></i>Pastki sarlavha</button>
  <button data-combo="sub"><i style="width:60px;height:16px;background:#fff;border-radius:3px"></i>Obuna bo'ling</button></div>
  <h2>Loyiha foni</h2><div class="f"><input type="color" id="pbg" value="${esc(S.bg)}" aria-label="Loyiha fon rangi"></div>
  <p class="note">Rasm yoki logotipni ustqatlam qilish uchun Media bo'limida “+ Ustqatlam” ni bosing.</p>`;
 }else renderAI();
}
lib.addEventListener('click',e=>{
 const b=e.target.closest('button');if(!b)return;
 if(b.dataset.act==='open')return $('file').click();
 if(b.dataset.add)return addMedia(b.dataset.add,b.dataset.w);
 if(b.dataset.tp){commit();const x=newText(TP[+b.dataset.tp],{text:TP[+b.dataset.tp].n});S.texts.push(x);sel={k:'texts',id:x.id};renderAll();return}
 if(b.dataset.sh){commit();const sh=b.dataset.sh,o=newOv(null,{kind:'shape',shape:sh==='bar'?'rect':sh,color:sh==='frame'?'#ffffff':sh==='bar'?'#ff5a36':'#ffd400',ar:sh==='bar'?.14:sh==='circle'?1:.6,sc:sh==='bar'?.5:.25,x:sh==='bar'?.3:.5,y:sh==='bar'?.82:.5,rad:sh==='bar'?10:12,shadow:sh!=='frame',anim:sh==='bar'?'slide':'pop',dur:4});if(sh==='frame'){o.sc=.9;o.ar=H/W*.9/.9;o.shadow=false;o.anim='fade'}S.ov.push(o);sel={k:'ov',id:o.id};renderAll();return}
 if(b.dataset.combo){commit();
  if(b.dataset.combo==='lower'){const o=newOv(null,{kind:'shape',shape:'rect',color:'#ff5a36',ar:.16,sc:.42,x:.27,y:.82,rad:8,anim:'slide',dur:5});const x=newText(TP[6],{text:'Ism Familiya',x:.27,y:.82,size:5,st:'none',color:'#ffffff',font:'Oswald',bold:true,dur:5,anim:'slide'});S.ov.push(o);S.texts.push(x);sel={k:'texts',id:x.id}}
  else{const o=newOv(null,{kind:'shape',shape:'rect',color:'#ff0033',ar:.28,sc:.3,x:.5,y:.82,rad:30,anim:'pop',dur:3});const x=newText(TP[0],{text:'OBUNA BO\'LING',size:4.4,y:.82,st:'none',anim:'pop',dur:3,font:'Montserrat'});S.ov.push(o);S.texts.push(x);sel={k:'texts',id:x.id}}
  renderAll();return}
 if(b.dataset.ai)return runAI(b.dataset.ai);
});
lib.addEventListener('focusin',e=>{if(e.target.id==='pbg')commit()});
lib.addEventListener('input',e=>{if(e.target.id==='pbg'){S.bg=e.target.value;draw(T)}});

/* ---------- xususiyatlar paneli ---------- */
const getp=(o,p)=>p.split('.').reduce((a,k)=>a==null?a:a[k],o);
const setp=(o,p,v)=>{const ks=p.split('.'),l=ks.pop();ks.reduce((a,k)=>a[k],o)[l]=v};
function fld(o,[f,lab,type,opt={}]){
 const v=getp(o,f),id='f-'+f.replace('.','-');
 if(type==='num')return `<div class="f"><label for="${id}">${lab}</label><input type="number" id="${id}" data-f="${f}" data-n="1" step="${opt.step||.1}" value="${+(+v).toFixed(2)}"></div>`;
 if(type==='range')return `<div class="f"><label for="${id}">${lab}<output>${FMT[opt.f](v)}</output></label><input type="range" id="${id}" data-f="${f}" data-n="1" data-fmt="${opt.f}" min="${opt.min}" max="${opt.max}" step="${opt.step}" value="${v}"></div>`;
 if(type==='sel')return `<div class="f"><label for="${id}">${lab}</label><select id="${id}" data-f="${f}" ${typeof opt[0][0]==='number'?'data-n="1"':''}>${opt.map(([a,b])=>`<option value="${esc(a)}"${a==v?' selected':''}>${b}</option>`).join('')}</select></div>`;
 if(type==='chk')return `<label class="chk"><input type="checkbox" id="${id}" data-f="${f}"${v?' checked':''}>${lab}</label>`;
 if(type==='color')return `<div class="f"><label for="${id}">${lab}</label><input type="color" id="${id}" data-f="${f}" value="${esc(v)}"></div>`;
 if(type==='txt')return `<div class="f"><label for="${id}">${lab}</label><textarea id="${id}" data-f="${f}">${esc(v)}</textarea></div>`;
}
const F=(o,list)=>list.map(x=>Array.isArray(x[0])?`<div class="row2">${x.map(y=>fld(o,y)).join('')}</div>`:fld(o,x)).join('');
const SPD=[[.25,'0.25×'],[.5,'0.5×'],[.75,'0.75×'],[1,'1× oddiy'],[1.25,'1.25×'],[1.5,'1.5×'],[2,'2×'],[3,'3×'],[5,'5×']];
const TRN=[['none','Yo\'q'],['fade','Paydo bo\'lish'],['flash','Chaqnash'],['slide','Siljish (yon)'],['up','Siljish (past)'],['zoom','Zoom'],['wipe','Parda'],['spin','Aylanish'],['blur','Xiralikdan']];
const ANI=[['none','Yo\'q'],['fade','Paydo bo\'lish'],['pop','Sakrab chiqish'],['slide','Pastdan chiqish'],['type','Yozuv mashinkasi'],['bounce','Tebranish']];
const BGM=[['none','O\'chiq'],['blur','Fonni xiralashtirish'],['color','Fonni rang bilan almashtirish'],['remove','Fonni olib tashlash']];
const FXL=[[['fx.b','Yorqinlik','range',{min:30,max:200,step:1,f:'pct'}],['fx.c','Kontrast','range',{min:30,max:200,step:1,f:'pct'}]],[['fx.s','To\'yinganlik','range',{min:0,max:250,step:1,f:'pct'}],['fx.h','Rang tusi','range',{min:-180,max:180,step:1,f:'deg'}]],[['fx.p','Sepiya','range',{min:0,max:100,step:1,f:'pct'}],['fx.g','Oq-qora','range',{min:0,max:100,step:1,f:'pct'}]],[['fx.bl','Xiralik','range',{min:0,max:20,step:.5,f:'px'}],['fx.v','Vinyetka','range',{min:0,max:90,step:1,f:'pct'}]]];
const sec=(f,l,max=2)=>[f,l,'range',{min:0,max,step:.1,f:'sec'}];
function aiBlock(o){return `<details${o.bg!=='none'||o.ck.on?' open':''}><summary>AI va xromakey</summary><div>
 ${F(o,[['bg','Fon (AI, odam siluetini ajratadi)','sel',BGM]])}${o.bg==='color'?F(o,[['bgc','Yangi fon rangi','color']]):''}
 ${F(o,[['ck.on','Xromakey (yashil/ko\'k fon)','chk']])}${o.ck.on?F(o,[[['ck.c','Kalit rang','color'],['ck.t','Sezgirlik','range',{min:5,max:90,step:1,f:'pct'}]]]):''}</div></details>`}
function renderProps(soft){
 if(soft&&document.activeElement&&props.contains(document.activeElement))return;
 const o=cur();let h='';
 if(!o){
  h=`<h2>Loyiha</h2><div class="f"><label>Kadr nisbati</label></div><div class="seg">${Object.keys(BASE).map(r=>{const[w,hh]=BASE[r],k=22/Math.max(w,hh);return `<button data-ratio="${r}" class="${S.ratio===r?'on':''}"><i style="width:${w*k}px;height:${hh*k}px"></i>${r}</button>`}).join('')}</div>
  <p class="note">${S.clips.length} ta klip · ${S.ov.length} ta ustqatlam · ${S.texts.length} ta matn · ${S.audio.length} ta audio · jami ${fmt(total())}</p>
  <details open><summary>Qanday ishlatiladi</summary><div><p class="note">Timeline yoki ko'rish oynasidagi elementni bosing — shu yerda sozlaysiz. Klip chetini sudrab kesing, o'rtasidan sudrab joyini o'zgartiring. Ko'rish oynasida elementni sudrab joylang, sichqoncha g'ildiragi bilan kattalashtiring.</p>
  <div class="kbd"><b>Probel</b> ijro / pauza<br><b>S</b> bo'lish · <b>T</b> matn<br><b>Delete</b> o'chirish · <b>Ctrl+D</b> nusxa<br><b>← →</b> 1 kadr · <b>Shift+← →</b> 1 soniya<br><b>Ctrl+Z</b> bekor · <b>Ctrl+Shift+Z</b> qaytarish<br><b>+ / −</b> timeline masshtabi</div></div></details>`;
 }else if(sel.k==='clips'){
  const m=M.get(o.mid),vid=m.type==='video';
  h=`<span class="tag" style="background:var(--v)">${vid?'Video':'Rasm'}</span><h3>${esc(m.name)}</h3>
  <div class="acts"><button data-act="split">Bo'lish</button><button data-act="dup">Nusxa</button><button data-act="left" aria-label="Chapga">←</button><button data-act="right" aria-label="O'ngga">→</button>${vid?'<button data-act="freeze">Stop-kadr</button><button data-act="detach">Ovozni ajratish</button>':''}<button data-act="del" class="del">O'chirish</button></div>
  ${vid?F(o,[[['in','Boshlanish, s','num'],['out','Tugash, s','num']],['speed','Tezlik','sel',SPD]]):F(o,[['out','Davomiylik, s','num']])}
  ${vid?`<details open><summary>Ovoz</summary><div>${F(o,[['vol','Ovoz balandligi','range',{min:0,max:2,step:.05,f:'x100'}],['den','Shovqinni kamaytirish va ovozni tiniqlash','chk']])}</div></details>`:''}
  <details open><summary>Kadr</summary><div>${F(o,[['fit','Joylash','sel',[['contain','To\'liq ko\'rsatish'],['cover','Ekranni to\'ldirish'],['blur','Xira fon bilan to\'ldirish']]],[['sc','Masshtab','range',{min:.2,max:4,step:.01,f:'x100'}],['rot','Burilish','range',{min:-180,max:180,step:1,f:'deg'}]],[['x','Gorizontal','range',{min:-1,max:1,step:.005,f:'x100'}],['y','Vertikal','range',{min:-1,max:1,step:.005,f:'x100'}]],['flip','Ko\'zgu (gorizontal aylantirish)','chk'],['zoom','Sekin yaqinlashish (Ken Burns)','chk']])}</div></details>
  <details${o.tr!=='none'||o.fi||o.fo?' open':''}><summary>O'tish va fade</summary><div>${F(o,[[['tr','Kirish o\'tishi','sel',TRN],sec('trd','Davomiyligi',2)],[sec('fi','Qora fondan chiqish'),sec('fo','Qora fonga so\'nish')]])}</div></details>
  <details open><summary>Filtr</summary><div><div class="pre">${Object.keys(PRE).map(p=>`<button data-pre="${p}">${p}</button>`).join('')}</div>${F(o,FXL)}</div></details>
  ${aiBlock(o)}`;
 }else if(sel.k==='ov'){
  const m=M.get(o.mid),shape=o.kind==='shape',vid=m&&m.type==='video';
  h=`<span class="tag" style="background:var(--o)">${shape?'Shakl':'Ustqatlam'}</span><h3>${shape?'':esc(m?m.name:'')}</h3>
  <div class="acts"><button data-act="dup">Nusxa</button><button data-act="fwd">Oldinga</button><button data-act="back">Orqaga</button><button data-act="del" class="del">O'chirish</button></div>
  ${F(o,[[['start','Boshlanish, s','num'],['dur','Davomiylik, s','num']]])}
  ${vid?F(o,[[['in','Fayldan, s','num'],['speed','Tezlik','sel',SPD]],['vol','Ovoz','range',{min:0,max:2,step:.05,f:'x100'}]]):''}
  ${shape?F(o,[[['color','Rang','color'],['shape','Shakl','sel',[['rect','To\'rtburchak'],['circle','Doira/oval'],['frame','Ramka']]]],['ar','Bo\'yi/eni nisbati','range',{min:.05,max:3,step:.01,f:'raw'}]]):''}
  <details open><summary>Joylashuv</summary><div>${F(o,[[['sc','O\'lcham','range',{min:.02,max:1.5,step:.005,f:'x100'}],['rot','Burilish','range',{min:-180,max:180,step:1,f:'deg'}]],[['x','Gorizontal','range',{min:0,max:1,step:.002,f:'x100'}],['y','Vertikal','range',{min:0,max:1,step:.002,f:'x100'}]],[['op','Shaffoflik','range',{min:0,max:1,step:.01,f:'x100'}],['rad','Burchak yumaloqligi','range',{min:0,max:100,step:1,f:'pct'}]],['anim','Animatsiya','sel',ANI.filter(a=>a[0]!=='type'&&a[0]!=='bounce')],['shadow','Soya','chk'],['flip','Ko\'zgu','chk']])}
  ${shape?'':F(o,[[['bw','Hoshiya qalinligi','range',{min:0,max:100,step:1,f:'pct'}],['bc','Hoshiya rangi','color']]])}</div></details>
  ${shape?'':`<details><summary>Filtr</summary><div><div class="pre">${Object.keys(PRE).map(p=>`<button data-pre="${p}">${p}</button>`).join('')}</div>${F(o,FXL)}</div></details>${aiBlock(o)}`}`;
 }else if(sel.k==='texts'){
  h=`<span class="tag" style="background:var(--t);color:#1a1400">${o.cap?'Subtitr':'Matn'}</span>
  <div class="acts"><button data-act="dup">Nusxa</button>${o.cap?'<button data-act="capall">Uslubni barcha subtitrlarga</button>':''}<button data-act="del" class="del">O'chirish</button></div>
  ${F(o,[['text','Matn','txt'],[['start','Boshlanish, s','num'],['dur','Davomiylik, s','num']],[['font','Shrift','sel',FONTS.map(f=>[f,f])],['size','O\'lcham','range',{min:1,max:30,step:.1,f:'raw'}]],[['color','Rang','color'],['st','Uslub','sel',[['none','Oddiy'],['shadow','Soya'],['box','Fonli'],['outline','Konturli'],['neon','Neon']]]]])}
  ${o.st==='box'||o.st==='outline'?F(o,[['bgc',o.st==='box'?'Fon rangi':'Kontur rangi','color']]):''}
  ${F(o,[['bold','Qalin','chk'],['anim','Animatsiya','sel',ANI],[['x','Gorizontal','range',{min:0,max:1,step:.002,f:'x100'}],['y','Vertikal','range',{min:0,max:1,step:.002,f:'x100'}]]])}`;
 }else{
  const m=M.get(o.mid);
  h=`<span class="tag" style="background:var(--a);color:#04251c">Audio</span><h3>${esc(m?m.name:'')}</h3>
  <div class="acts"><button data-act="dup">Nusxa</button><button data-act="asplit">Bo'lish</button><button data-act="del" class="del">O'chirish</button></div>
  ${F(o,[['start','Timeline\'dagi joyi, s','num'],[['in','Fayldan boshlab, s','num'],['out','Fayl oxiri, s','num']],['vol','Ovoz balandligi','range',{min:0,max:2,step:.05,f:'x100'}],[sec('afi','Asta kirish',5),sec('afo','Asta so\'nish',5)],['den','Shovqinni kamaytirish','chk']])}
  <p class="note">Musiqa ritmiga kliplarni moslash — AI bo'limida.</p>`;
 }
 props.innerHTML=h;
}
props.addEventListener('focusin',e=>{if(e.target.dataset.f)commit()});
props.addEventListener('input',e=>{
 const t=e.target,f=t.dataset.f,o=cur();if(!f||!o)return;
 if(t.type==='number'&&t.value==='')return;
 const v=t.type==='checkbox'?t.checked:t.dataset.n?+t.value:t.value;
 setp(o,f,v);if(t.type!=='number')fix(o,sel.k);
 const out=t.parentElement.querySelector('output');if(out&&t.dataset.fmt)out.textContent=FMT[t.dataset.fmt](v);
 if(['bg','ck.on','st','shape'].includes(f)){renderProps();}
 if(f==='bg'&&v!=='none')loadSeg().catch(()=>{});
 renderTimeline();sync(T,false);draw(T);
});
props.addEventListener('change',e=>{if(e.target.type==='number'){const o=cur();fix(o,sel.k);e.target.value=+(+getp(o,e.target.dataset.f)).toFixed(2);renderTimeline();seek(T)}});
props.addEventListener('click',e=>{
 const b=e.target.closest('button');if(!b)return;
 if(b.dataset.ratio){commit();S.ratio=b.dataset.ratio;setDims();renderProps();draw(T);return}
 if(b.dataset.pre){const o=cur();commit();o.fx={...PRE[b.dataset.pre]};renderProps();draw(T);return}
 const a=b.dataset.act;
 ({split,dup,del,freeze,detach,left:()=>move(-1),right:()=>move(1),fwd:()=>layer(1),back:()=>layer(-1),capall,asplit}[a]||(()=>{}))();
});

/* ---------- amallar ---------- */
function splitAt(t){
 const c=layout().find(x=>t>x.start+.05&&t<x.start+x.len-.05);if(!c)return null;
 const lt=c.in+(t-c.start)*c.speed,o=find('clips',c.id),n={...JSON.parse(JSON.stringify(o)),id:uid(),in:lt,fi:0,tr:'none'};
 if(M.get(o.mid).type==='image'){n.in=0;n.out=o.out-(lt);o.out=lt}else o.out=lt;
 o.fo=0;S.clips.splice(S.clips.indexOf(o)+1,0,n);return n;
}
function split(){
 if(sel&&sel.k==='texts'){const x=cur();if(T>x.start+.1&&T<x.start+x.dur-.1){commit();const n={...x,id:uid(),start:T,dur:x.start+x.dur-T};x.dur=T-x.start;S.texts.push(n);sel={k:'texts',id:n.id};renderAll()}return}
 if(sel&&sel.k==='audio')return asplit();
 commit();const n=splitAt(T);if(!n){hist.pop();updUndo();return toast('Playhead video klip ustida emas yoki chetga juda yaqin')}
 sel={k:'clips',id:n.id};renderAll();
}
function asplit(){const a=cur();if(!a||sel.k!=='audio')return;const lt=a.in+(T-a.start);if(lt<=a.in+.1||lt>=a.out-.1)return toast('Playhead audio ustida emas');commit();const n={...a,id:uid(),start:T,in:lt,afi:0};a.out=lt;a.afo=0;S.audio.push(n);sel={k:'audio',id:n.id};renderAll()}
function dup(){const o=cur();if(!o)return;commit();const n={...JSON.parse(JSON.stringify(o)),id:uid()};const arr=S[sel.k];
 if(sel.k==='clips')arr.splice(arr.indexOf(o)+1,0,n);else{n.start=o.start+(sel.k==='audio'?o.out-o.in:o.dur);arr.push(n)}sel={k:sel.k,id:n.id};renderAll()}
function del(){const o=cur();if(!o)return;commit();S[sel.k].splice(S[sel.k].indexOf(o),1);sel=null;renderAll()}
function move(d){const o=cur();if(!o||sel.k!=='clips')return;const i=S.clips.indexOf(o),j=i+d;if(j<0||j>=S.clips.length)return;commit();S.clips.splice(i,1);S.clips.splice(j,0,o);renderAll()}
function layer(d){const o=cur();const i=S.ov.indexOf(o),j=clamp(i+d,0,S.ov.length-1);if(i===j)return;commit();S.ov.splice(i,1);S.ov.splice(j,0,o);renderAll()}
function capall(){const o=cur();commit();for(const x of S.texts)if(x.cap)Object.assign(x,{size:o.size,color:o.color,font:o.font,bold:o.bold,st:o.st,bgc:o.bgc,anim:o.anim,x:o.x,y:o.y});renderAll();toast('Uslub barcha subtitrlarga qo\'llandi')}
function addText(){commit();const x=newText(TP[0],{text:'Yangi matn',size:8});S.texts.push(x);sel={k:'texts',id:x.id};renderAll();setTimeout(()=>{const a=$('f-text');if(a){a.focus();a.select()}},0)}
async function freeze(){
 const c=layout().find(x=>x.id===(sel&&sel.id))||activeAt(T);if(!c)return;const m=M.get(c.mid);if(m.type!=='video')return;
 const el=ent('m:'+c.mid,m).el;if(T<c.start||T>=c.start+c.len)seek(c.start);await sleep(80);
 const k=document.createElement('canvas');k.width=el.videoWidth;k.height=el.videoHeight;k.getContext('2d').drawImage(el,0,0);
 const b=await new Promise(r=>k.toBlob(r,'image/jpeg',.92));const[nm]=await addFiles([new File([b],'stop-kadr.jpg',{type:'image/jpeg'})],false);if(!nm)return;
 commit();const after=splitAt(T),o=find('clips',c.id),i=S.clips.indexOf(o);
 const ic={...newClip(nm),out:2,zoom:false,fit:o.fit,fx:{...o.fx},sc:o.sc,x:o.x,y:o.y,rot:o.rot,flip:o.flip};
 S.clips.splice(i+1,0,ic);sel={k:'clips',id:ic.id};renderAll();toast('2 soniyalik stop-kadr qo\'shildi');
 void after;
}
function detach(){const c=layout().find(x=>x.id===sel.id);if(!c)return;commit();S.audio.push({id:uid(),mid:c.mid,start:c.start,in:c.in,out:Math.min(M.get(c.mid).dur,c.in+c.len),vol:c.vol,afi:0,afo:0,den:c.den});find('clips',c.id).vol=0;renderAll();toast('Ovoz audio qatoriga ajratildi')}
function renderAll(){renderLib();renderProps();renderTimeline();$('drop').classList.toggle('show',!S.clips.length&&!S.texts.length&&!S.audio.length&&!S.ov.length);seek(Math.min(T,total()))}

/* =========================================================
   OFFLINE SUN'IY INTELLEKT
   ========================================================= */
async function pcm(m,rate){
 m.pcm=m.pcm||{};if(m.pcm[rate])return m.pcm[rate];
 const buf=await m.file.arrayBuffer(),oac=new OfflineAudioContext(1,Math.max(1,Math.ceil((m.dur||1)*rate)),rate);
 let ab;try{ab=await oac.decodeAudioData(buf)}catch(e){throw new Error('Bu faylda ovoz yo\'q yoki uni o\'qib bo\'lmadi')}
 const n=ab.length,out=new Float32Array(n);for(let ch=0;ch<ab.numberOfChannels;ch++){const d=ab.getChannelData(ch);for(let i=0;i<n;i++)out[i]+=d[i]/ab.numberOfChannels}
 return m.pcm[rate]=out;
}
let WK=null,wkSeq=0,whState='off';const wkCb=new Map();
function worker(){
 if(WK)return WK;
 WK=new Worker('ai/whisper.js',{type:'module'});
 WK.onmessage=e=>{const d=e.data;
  if(d.type==='load'){if(d.p.status==='progress'&&d.p.file&&/onnx/.test(d.p.file))aiProg('Nutq modeli yuklanmoqda (bir marta, ~41 MB)',(d.p.progress||0)/100);if(d.p.status==='ready'){whState='ready';aiStatus()}return}
  const cb=wkCb.get(d.id);if(!cb)return;wkCb.delete(d.id);if(d.type==='done'){whState='ready';cb.res(d.out)}else cb.rej(new Error(d.msg))};
 WK.onerror=e=>{whState='err';aiStatus();for(const cb of wkCb.values())cb.rej(new Error('Nutq modeli ishga tushmadi'+(e.message?': '+e.message:'')));wkCb.clear();WK=null};
 return WK;
}
function asr(audio,lang){whState=whState==='ready'?'ready':'loading';return new Promise((res,rej)=>{const id=++wkSeq;wkCb.set(id,{res,rej});worker().postMessage({id,audio,lang},audio?[audio.buffer]:[])})}
function splitCap(text,s,e){
 const words=text.split(/\s+/).filter(Boolean),lines=[];let cur='';
 for(const w of words){if((cur+' '+w).trim().length>34&&cur){lines.push(cur);cur=w}else cur=(cur+' '+w).trim()}if(cur)lines.push(cur);
 const tot=lines.reduce((a,l)=>a+l.length,0)||1;let t=s;return lines.map(l=>{const d=(e-s)*l.length/tot,o={text:l,s:t,e:t+d};t+=d;return o});
}
function speechRanges(a,rate){
 const fr=Math.round(rate*.03),n=Math.floor(a.length/fr),e=new Float32Array(n);
 for(let i=0;i<n;i++){let s=0;for(let j=i*fr;j<(i+1)*fr;j++)s+=a[j]*a[j];e[i]=Math.sqrt(s/fr)}
 const so=[...e].sort((x,y)=>x-y),floor=so[Math.floor(n*.1)]||0,thr=Math.max(.006,floor*3);
 const out=[];let st=-1,lastOn=-1;const gap=Math.round(.6/.03),pad=Math.round(.25/.03);
 for(let i=0;i<n;i++){if(e[i]>thr){if(st<0)st=i;lastOn=i}else if(st>=0&&i-lastOn>gap){out.push([st,lastOn]);st=-1}}
 if(st>=0)out.push([st,lastOn]);
 const res=[],max=Math.round(28/.03);
 for(let[s,t]of out){if(t-s<Math.round(.25/.03))continue;s=Math.max(0,s-pad);t=Math.min(n,t+pad);
  if(res.length&&s-res[res.length-1][1]<0&&t-res[res.length-1][0]<=max){res[res.length-1][1]=t;continue}
  for(let k=s;k<t;k+=max)res.push([k,Math.min(t,k+max)])}
 return res.map(([s,t])=>[s*fr,Math.min(a.length,t*fr)]);
}
async function autoCaptions(){
 const lang=AO.lang,withAud=AO.aud,st=CAPST[AO.cst];
 const items=[];
 for(const c of layout()){const m=M.get(c.mid);if(m.type==='video'&&c.vol>0)items.push({m,in:c.in,out:c.out,map:s=>c.start+(s-c.in)/c.speed})}
 if(withAud)for(const a of S.audio){const m=M.get(a.mid);if(m)items.push({m,in:a.in,out:a.out,map:s=>a.start+(s-a.in)})}
 if(!items.length)throw new Error('Ovozli video klip topilmadi. Musiqa/ovoz fayli uchun “Audio qatorini ham” belgisini qo\'ying.');
 const medias=[...new Set(items.map(i=>i.m))].filter(m=>!(m.asr&&m.asr[lang]));
 const data=[];let all=0,done=0;
 for(const m of medias){aiProg('Ovoz ajratilmoqda: '+m.name,0);const a=await pcm(m,16000),sp=speechRanges(a,16000);data.push([m,a,sp]);all+=sp.length}
 if(medias.length){aiProg('Nutq modeli ishga tushmoqda…',0);await asr(null,lang)}
 for(const[m,a,sp]of data){
  const segs=[];
  for(const[s0,s1]of sp){
   aiProg(`Nutq aniqlanmoqda: ${m.name} (${fmt(s0/16000)})`,done++/Math.max(1,all));
   const part=a.slice(s0,s1),len=part.length/16000,out=await asr(part,lang),off=s0/16000;
   for(const ch of(out&&out.chunks)||[]){const[ts,te]=ch.timestamp||[];const t1=off+(ts??0),t2=off+Math.min(te??len,len);const tx=String(ch.text||'').trim();if(tx&&!/^\[.*\]$|^\(.*\)$/.test(tx))segs.push({s:t1,e:Math.max(t1+.3,t2),text:tx})}
  }
  m.asr={...(m.asr||{}),[lang]:segs};
 }
 commit();S.texts=S.texts.filter(x=>!x.cap);let n=0;
 for(const it of items)for(const sg of it.m.asr[lang]||[]){const s=Math.max(sg.s,it.in),e=Math.min(sg.e,it.out);if(e-s<.2)continue;for(const p of splitCap(sg.text,s,e)){const a=it.map(p.s),b=it.map(p.e);S.texts.push(newText(st,{text:p.text,start:a,dur:Math.max(.3,b-a),cap:true}));n++}}
 renderAll();return n?`${n} ta subtitr qo'shildi. Xatolarini matn ustiga bosib tuzatishingiz mumkin.`:'Nutq topilmadi.';
}
async function cutSilence(c,level){
 const m=M.get(c.mid),rate=8000,a=await pcm(m,rate),win=rate*.02|0,i0=Math.floor(c.in/.02),i1=Math.min(Math.floor(a.length/win),Math.ceil(c.out/.02));
 const db=[];for(let i=i0;i<i1;i++){let s=0;for(let j=i*win;j<(i+1)*win;j++)s+=a[j]*a[j];db.push(10*Math.log10(s/win+1e-10))}
 const so=[...db].sort((x,y)=>x-y),fl=so[Math.floor(so.length*.1)],ld=so[Math.floor(so.length*.95)];
 if(!(ld-fl>10))return null;
 const thr=fl+(ld-fl)*{1:.18,2:.28,3:.4}[level],minSil={1:.8,2:.5,3:.35}[level],pad=.12,keep=[];let segS=c.in,run=null;
 db.forEach((v,k)=>{const t=(i0+k)*.02;if(v<thr){if(run===null)run=t}else{if(run!==null&&t-run>=minSil){keep.push([segS,run+pad]);segS=t-pad}run=null}});
 if(run!==null&&c.out-run>=minSil)keep.push([segS,run+pad]);else keep.push([segS,c.out]);
 return keep.map(([s,e])=>[clamp(s,c.in,c.out),clamp(e,c.in,c.out)]).filter(([s,e])=>e-s>.15);
}
function replaceClip(o,ranges){const i=S.clips.indexOf(o);const parts=ranges.map(([s,e],k)=>({...JSON.parse(JSON.stringify(o)),id:k?uid():o.id,in:s,out:e,fi:k?0:o.fi,fo:k===ranges.length-1?o.fo:0,tr:k?'none':o.tr}));S.clips.splice(i,1,...parts);return parts.length}
async function aiSilence(){
 const level=+AO.sil,targets=selVideo()?[selVideo()]:S.clips.filter(c=>M.get(c.mid).type==='video');
 if(!targets.length)throw new Error('Video klip yo\'q');
 commit();let removed=0,k=0;
 for(const o of targets){aiProg('Ovoz tahlil qilinmoqda: '+M.get(o.mid).name,k++/targets.length);const before=(o.out-o.in)/o.speed,r=await cutSilence({...o},level);if(!r||!r.length)continue;const after=r.reduce((a,[s,e])=>a+(e-s),0)/o.speed;if(before-after<.1)continue;removed+=before-after;replaceClip(o,r)}
 if(!removed){hist.pop();updUndo();return 'Olib tashlanadigan jimjit joy topilmadi.'}
 sel=null;renderAll();return `${removed.toFixed(1)} soniya jimjitlik olib tashlandi.`;
}
function selVideo(){const o=sel&&sel.k==='clips'&&cur();return o&&M.get(o.mid).type==='video'?o:null}
async function aiScenes(){
 const o=selVideo()||S.clips.find(c=>M.get(c.mid).type==='video');if(!o)throw new Error('Video klip yo\'q');
 const m=M.get(o.mid),el=document.createElement('video');el.muted=true;el.preload='auto';el.src=m.url;await once(el,'loadeddata');
 const cw=64,ch=36,cc=document.createElement('canvas');cc.width=cw;cc.height=ch;const g=cc.getContext('2d',{willReadFrequently:true});
 let prev=null;const diffs=[],step=.25;
 for(let t=o.in;t<o.out;t+=step){aiProg('Sahnalar qidirilmoqda: '+fmt(t-o.in),(t-o.in)/(o.out-o.in));await seekTo(el,t);g.drawImage(el,0,0,cw,ch);const d=g.getImageData(0,0,cw,ch).data,l=new Float32Array(cw*ch);for(let i=0;i<l.length;i++)l[i]=.3*d[i*4]+.59*d[i*4+1]+.11*d[i*4+2];if(prev){let s=0;for(let i=0;i<l.length;i++)s+=Math.abs(l[i]-prev[i]);diffs.push([t,s/l.length])}prev=l}
 el.removeAttribute('src');el.load();
 const med=[...diffs].map(d=>d[1]).sort((a,b)=>a-b)[Math.floor(diffs.length/2)]||0,thr=Math.max(18,med*4);
 const cuts=[];let last=o.in;for(const[t,d]of diffs)if(d>thr&&t-last>.8){cuts.push(t);last=t}
 if(!cuts.length)return 'Sahna almashuvi topilmadi.';
 commit();const pts=[o.in,...cuts,o.out];replaceClip(o,pts.slice(0,-1).map((s,i)=>[s,pts[i+1]]));sel=null;renderAll();
 return `${cuts.length+1} ta sahnaga bo'lindi.`;
}
async function detectBeats(a){
 const m=M.get(a.mid),rate=11025,x=await pcm(m,rate),hop=256,n=Math.floor(x.length/hop),en=new Float32Array(n);
 for(let i=0;i<n;i++){let s=0;for(let j=i*hop;j<(i+1)*hop&&j<x.length;j++)s+=x[j]*x[j];en[i]=Math.log10(s+1e-6)}
 const on=new Float32Array(n);for(let i=1;i<n;i++)on[i]=Math.max(0,en[i]-en[i-1]);
 const fr=hop/rate,wl=Math.round(.5/fr),beats=[];let last=-1;
 for(let i=1;i<n-1;i++){let s=0,c=0;for(let j=Math.max(0,i-wl);j<Math.min(n,i+wl);j++){s+=on[j];c++}const mean=s/c;
  if(on[i]>mean*1.8+.05&&on[i]>=on[i-1]&&on[i]>=on[i+1]){const t=i*fr;if(last<0||t-last>.22){beats.push(t);last=t}}}
 return beats.filter(t=>t>=a.in&&t<a.out).map(t=>a.start+t-a.in);
}
async function aiBeat(){
 const a=(sel&&sel.k==='audio'&&cur())||S.audio[0];if(!a)throw new Error('Avval audio qatoriga musiqa qo\'shing');
 if(!S.clips.length)throw new Error('Video qatorida klip yo\'q');
 aiProg('Musiqa ritmi tahlil qilinmoqda…',.3);const B=await detectBeats(a);if(B.length<3)throw new Error('Ritm aniqlanmadi');
 const minLen=+AO.beat;commit();let start=0,n=0;
 for(const c of S.clips){const m=M.get(c.mid),cur0=(c.out-c.in)/c.speed;let tgt=B.find(b=>b>=start+minLen-.05);if(tgt==null)break;let len=tgt-start;
  if(m.type==='video'){const maxLen=(m.dur-c.in)/c.speed;if(len>maxLen){const b2=[...B].reverse().find(b=>b>start+.3&&b<=start+maxLen);len=b2?b2-start:cur0}c.out=c.in+len*c.speed}else c.out=c.in+len;
  start+=(c.out-c.in)/c.speed;n++}
 renderAll();return `${n} ta klip musiqa ritmiga moslandi (${B.length} ta zarba topildi).`;
}
async function frameOf(m,t){
 if(m.type==='image')return m.el;
 const el=document.createElement('video');el.muted=true;el.preload='auto';el.src=m.url;await once(el,'loadeddata');await seekTo(el,t);return el;
}
async function aiColor(){
 const targets=sel&&sel.k==='clips'?[cur()]:S.clips;if(!targets.length)throw new Error('Klip yo\'q');
 commit();const c=document.createElement('canvas');c.width=64;c.height=36;const g=c.getContext('2d',{willReadFrequently:true});let k=0;
 for(const o of targets){const m=M.get(o.mid);aiProg('Rang tahlili: '+m.name,k++/targets.length);const el=await frameOf(m,(o.in+o.out)/2);g.drawImage(el,0,0,64,36);const d=g.getImageData(0,0,64,36).data;
  let L=0,L2=0,Sa=0;const n=d.length/4;for(let i=0;i<d.length;i+=4){const r=d[i],gg=d[i+1],b=d[i+2],l=.3*r+.59*gg+.11*b,mx=Math.max(r,gg,b),mn=Math.min(r,gg,b);L+=l;L2+=l*l;Sa+=mx?(mx-mn)/mx:0}
  L/=n;const sd=Math.sqrt(Math.max(0,L2/n-L*L));Sa/=n;
  o.fx={...o.fx,b:Math.round(clamp(100*Math.pow(118/Math.max(L,1),.45),85,150)),c:Math.round(clamp(100*Math.pow(58/Math.max(sd,1),.4),92,145)),s:Math.round(clamp(Sa<.2?130:Sa<.35?115:102,90,140))};
  if(el.tagName==='VIDEO'){el.removeAttribute('src');el.load()}}
 renderAll();return `${targets.length} ta klip rangi avtomatik tuzatildi.`;
}
function centroid(mask){const c=document.createElement('canvas');c.width=48;c.height=27;const g=c.getContext('2d',{willReadFrequently:true});g.drawImage(mask,0,0,48,27);const d=g.getImageData(0,0,48,27).data;let sx=0,s=0;for(let y=0;y<27;y++)for(let x=0;x<48;x++){const a=d[(y*48+x)*4+3]/255;sx+=a*x;s+=a}return s>20?sx/s/47:.5}
async function aiReframe(){
 const targets=S.clips.filter(c=>M.get(c.mid).type!=='audio');if(!targets.length)throw new Error('Klip yo\'q');
 aiProg('Fon modeli yuklanmoqda…',0);await loadSeg();
 commit();S.ratio='9:16';setDims();let k=0;
 for(const o of targets){const m=M.get(o.mid);aiProg('Odam joylashuvi aniqlanmoqda: '+m.name,k++/targets.length);const xs=[];
  for(const f of[.2,.5,.8]){const el=await frameOf(m,o.in+(o.out-o.in)*f);const mk=await segFrame(el);if(mk)xs.push(centroid(mk));if(el.tagName==='IMG')break}
  const cx=xs.length?xs.reduce((a,b)=>a+b)/xs.length:.5,ar=(m.w||16)/(m.h||9),kk=Math.max(W/(H*ar),1),dw=H*ar*kk*(o.sc||1),lim=Math.max(0,(dw-W)/2);
  o.fit='cover';o.x=clamp(-(cx-.5)*dw,-lim,lim)/W;o.y=0}
 renderAll();return 'Video 9:16 formatga o\'tkazildi va odam markazga olindi.';
}
async function aiBg(){
 const o=cur();if(!o||(sel.k!=='clips'&&sel.k!=='ov')||o.kind==='shape')throw new Error('Avval timeline\'da video yoki rasmni tanlang');
 aiProg('Fon modeli yuklanmoqda…',0);await loadSeg();commit();o.bg=AO.bgm;renderAll();return 'Fon AI bilan qayta ishlanmoqda — ijro va eksportda ham ishlaydi.';
}
async function runAI(kind){
 if(aiBusy)return;if(playing)pause();aiBusy=true;renderAI();
 try{const fn={cap:autoCaptions,sil:aiSilence,scn:aiScenes,beat:aiBeat,col:aiColor,ref:aiReframe,bg:aiBg}[kind];const msg=await fn();toast(msg,4500);aiDone(msg)}
 catch(e){toast(e.message||String(e),5000);aiDone('Xato: '+(e.message||e))}
 finally{aiBusy=false;renderAI()}
}
let aiMsg='',aiP=0;const AO={lang:'uz',cst:'sub',aud:false,bgm:'blur',sil:'2',beat:'1'};
lib.addEventListener('change',e=>{const id=e.target.id;if(id&&id.startsWith('ai-'))AO[id.slice(3)]=e.target.type==='checkbox'?e.target.checked:e.target.value});
const opt=(k,list)=>list.map(([v,l])=>`<option value="${v}"${AO[k]==v?' selected':''}>${l}</option>`).join('');
function aiProg(msg,p){aiMsg=msg;aiP=p;const s=$('aistat');if(s){s.classList.add('show');s.innerHTML=`${esc(msg)}<div class="prog"><div style="width:${Math.round(clamp(p,0,1)*100)}%"></div></div>`}}
function aiDone(msg){aiMsg=msg;aiP=-1}
function aiStatus(){if(tab==='ai'&&!aiBusy)renderAI()}
function renderAI(){
 if(tab!=='ai')return;
 const st=s=>({off:'yuklanmagan',loading:'yuklanmoqda…',ready:'tayyor',err:'xato'}[s]);
 const dis=aiBusy?' disabled':'';
 lib.innerHTML=`<div id="aistat" class="${aiBusy||aiMsg?'show':''}">${esc(aiMsg||'')}${aiBusy?`<div class="prog"><div style="width:${Math.round(clamp(aiP,0,1)*100)}%"></div></div>`:''}</div>
 <p class="note">Barcha AI vositalari qurilmangizda ishlaydi — video hech qayerga yuborilmaydi. Modellar birinchi ishlatilganda shu sahifadan yuklanadi.</p>
 <div class="card"><div class="aihead"><h3>Avto-subtitr</h3><span>Whisper</span></div><p>Nutqni matnga aylantiradi va vaqtiga mos subtitrlar qo'yadi. Model: ${st(whState)}. O'zbek tilida aniqlik o'rtacha — natijani tekshiring.</p>
  <div class="row2"><div class="f"><label for="ai-lang">Til</label><select id="ai-lang">${opt('lang',[['uz',"O'zbek"],['ru','Rus'],['en','Ingliz'],['tr','Turk'],['kk','Qozoq'],['auto','Avto']])}</select></div>
  <div class="f"><label for="ai-cst">Uslub</label><select id="ai-cst">${opt('cst',[['sub','Fonli'],['kontur','Sariq kontur'],['oddiy','Oddiy']])}</select></div></div>
  <label class="chk"><input type="checkbox" id="ai-aud"${AO.aud?' checked':''}>Audio qatorini ham</label>
  <button class="aib wide" data-ai="cap"${dis}>Subtitr yaratish</button></div>
 <div class="card"><div class="aihead"><h3>Fonni olib tashlash</h3><span>MediaPipe</span></div><p>Odam siluetini ajratadi: fonni xiralashtiradi, rang bilan almashtiradi yoki olib tashlaydi (ustqatlamda “yashil ekransiz” effekt). Model: ${st(segState)}.</p>
  <div class="f"><select id="ai-bgm" aria-label="Fon rejimi">${opt('bgm',[['blur','Xiralashtirish'],['color','Rang bilan almashtirish'],['remove','Olib tashlash']])}</select></div>
  <button class="aib wide" data-ai="bg"${dis}>Tanlangan klipga qo'llash</button></div>
 <div class="card"><div class="aihead"><h3>Jimjit joylarni kesish</h3><span>Ovoz tahlili</span></div><p>Gapirilmagan pauzalarni topib, klipni avtomatik qisqartiradi. Tanlangan klipga, tanlanmasa barcha videolarga.</p>
  <div class="f"><select id="ai-sil" aria-label="Kesish kuchi">${opt('sil',[['1','Yumshoq'],['2',"O'rtacha"],['3','Kuchli']])}</select></div>
  <button class="aib wide" data-ai="sil"${dis}>Jimjitlikni olib tashlash</button></div>
 <div class="card"><div class="aihead"><h3>Sahnalarga bo'lish</h3><span>Kadr tahlili</span></div><p>Uzun videoda kamera almashgan joylarni topib, alohida kliplarga bo'ladi.</p>
  <button class="aib wide" data-ai="scn"${dis}>Sahnalarni aniqlash</button></div>
 <div class="card"><div class="aihead"><h3>Musiqa ritmiga moslash</h3><span>Zarba aniqlash</span></div><p>Musiqadagi zarbalarni topib, kliplar almashinuvini ularga to'g'rilaydi.</p>
  <div class="f"><select id="ai-beat" aria-label="Klip uzunligi">${opt('beat',[['0.5','Juda tez (~0.5 s)'],['1','Tez (~1 s)'],['2',"O'rtacha (~2 s)"],['3','Sekin (~3 s)']])}</select></div>
  <button class="aib wide" data-ai="beat"${dis}>Ritmga moslash</button></div>
 <div class="card"><div class="aihead"><h3>Avto rang tuzatish</h3><span>Kadr tahlili</span></div><p>Yorqinlik, kontrast va to'yinganlikni har bir klip uchun avtomatik sozlaydi.</p>
  <button class="aib wide" data-ai="col"${dis}>Ranglarni yaxshilash</button></div>
 <div class="card"><div class="aihead"><h3>Avto-kadrlash 9:16</h3><span>MediaPipe</span></div><p>Gorizontal videoni Reels/TikTok/Shorts uchun vertikal qiladi va odamni kadr markazida ushlaydi.</p>
  <button class="aib wide" data-ai="ref"${dis}>Vertikal qilish</button></div>`;
}

/* ---------- eksport ---------- */
const modal=$('modal'),mbox=$('mbox');
function exportDialog(){
 if(!total())return toast('Eksport uchun avval klip qo\'shing');
 if(typeof MediaRecorder==='undefined'||!cv.captureStream)return toast('Bu brauzer eksportni qo\'llamaydi — Chrome yoki Edge\'dan foydalaning');
 if(playing)pause();
 mbox.innerHTML=`<h3>Eksport</h3><p>Video ${fmt(total())} davomida real vaqtda yoziladi. Bu vaqtda sahifani ochiq va ko'rinadigan holda qoldiring.</p>
 <div class="row2"><div class="f"><label for="x-res">Sifat</label><select id="x-res"><option value="480">480p</option><option value="720" selected>720p HD</option><option value="1080">1080p Full HD</option></select></div>
 <div class="f"><label for="x-fps">Kadr tezligi</label><select id="x-fps"><option value="24">24 fps</option><option value="30" selected>30 fps</option><option value="60">60 fps</option></select></div></div>
 <div style="display:flex;gap:8px;flex-wrap:wrap"><button class="pri" data-m="start">Boshlash</button><button data-m="close">Bekor qilish</button></div>`;
 modal.classList.add('show');
}
async function startExport(r,fps){
 res=r;setDims();
 ensureAudio();try{if(AC)await AC.resume()}catch(e){}
 const tracks=[...cv.captureStream(fps).getVideoTracks(),...(outDest?outDest.stream.getAudioTracks():[])];
 mime=['video/mp4;codecs=avc1.640028,mp4a.40.2','video/mp4;codecs=avc1.42E01E,mp4a.40.2','video/mp4','video/webm;codecs=vp9,opus','video/webm;codecs=vp8,opus','video/webm'].find(x=>MediaRecorder.isTypeSupported(x))||'';
 const bps={480:3e6,720:6e6,1080:12e6}[r]*(fps>30?1.5:1);
 try{rec=new MediaRecorder(new MediaStream(tracks),mime?{mimeType:mime,videoBitsPerSecond:bps}:{})}catch(e){res=720;setDims();return toast('Yozib olishni boshlab bo\'lmadi')}
 chunks=[];rec.ondataavailable=e=>{if(e.data.size)chunks.push(e.data)};rec.onstop=finish;
 mbox.innerHTML=`<h3>Video tayyorlanmoqda…</h3><p>${W}×${H}, ${fps} fps. Sahifani ochiq qoldiring.</p><div class="prog"><div></div></div><button data-m="cancel">Bekor qilish</button>`;
 exporting=true;T=0;sync(0,false);draw(0);await sleep(500);
 if(!exporting)return;rec.start(250);play();
}
function finish(){
 if(!exporting)return;exporting=false;res=720;setDims();draw(T);
 const ty=rec.mimeType||mime||'video/webm',ext=ty.includes('mp4')?'mp4':'webm',blob=new Blob(chunks,{type:ty.split(';')[0]});
 mbox._blob=blob;mbox._ext=ext;
 mbox.innerHTML=`<h3>Video tayyor</h3><p>${ext.toUpperCase()} · ${(blob.size/1048576).toFixed(1)} MB</p><video src="${URL.createObjectURL(blob)}" controls playsinline></video>
 <div style="display:flex;gap:8px;flex-wrap:wrap">${DL?'<button class="pri" data-m="save">Faylni saqlash</button>':''}<button data-m="close">Yopish</button></div>${DL?'':'<p style="margin:12px 0 0">Bu ko\'rinishda faylni saqlab bo\'lmaydi — sahifani claude.ai\'da oching.</p>'}`;
}
async function saveFile(name,data){
 if(!DL)return toast('Bu ko\'rinishda faylni saqlab bo\'lmaydi');
 try{await DL.save({filename:name,data});toast(self.AndroidBridge?'Saqlandi: Download/VideoMuharriri papkasi':'Saqlandi')}catch(err){toast(err&&err.code==='declined'?'Saqlash bekor qilindi':'Saqlab bo\'lmadi'+(err&&err.code?' ('+err.code+')':''))}
}
modal.addEventListener('click',async e=>{
 const m=e.target.closest('[data-m]');if(!m)return;const a=m.dataset.m;
 if(a==='start')startExport(+$('x-res').value,+$('x-fps').value);
 if(a==='cancel'){exporting=false;if(rec&&rec.state!=='inactive')rec.stop();pause();res=720;setDims();draw(T);modal.classList.remove('show')}
 if(a==='close')modal.classList.remove('show');
 if(a==='save')saveFile('mening-videom.'+mbox._ext,mbox._blob);
});
$('snap').onclick=async()=>{if(playing)pause();const s=sel;sel=null;draw(T);const b=await new Promise(r=>cv.toBlob(r,'image/png'));sel=s;draw(T);if(b)saveFile('kadr-'+fmt(T).replace(/[:.]/g,'-')+'.png',b)};

/* ---------- boshqaruv ---------- */
$('play').onclick=()=>playing?pause():play();
$('split').onclick=split;$('addtext').onclick=addText;
const zoomTL=f=>{pps=clamp(pps*f,4,400);renderTimeline()};
$('zin').onclick=()=>zoomTL(1.5);$('zout').onclick=()=>zoomTL(1/1.5);
$('undo').onclick=undo;$('redo').onclick=redo;
$('open').onclick=()=>$('file').click();
$('exp').onclick=exportDialog;
$('file').onchange=e=>{const f=[...e.target.files];e.target.value='';if(f.length){sampleOff(true);addFiles(f)}};
let dc=0;
addEventListener('dragenter',e=>{if(e.dataTransfer&&[...e.dataTransfer.types].includes('Files')){dc++;document.body.classList.add('dragging')}});
addEventListener('dragleave',()=>{if(--dc<=0){dc=0;document.body.classList.remove('dragging')}});
addEventListener('dragover',e=>e.preventDefault());
addEventListener('drop',e=>{e.preventDefault();dc=0;document.body.classList.remove('dragging');const f=[...((e.dataTransfer&&e.dataTransfer.files)||[])];if(f.length){sampleOff(true);addFiles(f)}});
function sampleOff(clear){if(!sample)return;sample=false;if(clear){for(const m of[...M.values()])if(m.sample)M.delete(m.id);S=blank();hist.length=0;fut.length=0;sel=null;T=0;setDims();updUndo()}renderAll()}
addEventListener('keydown',e=>{
 if(e.target.closest('input,textarea,select')||exporting||modal.classList.contains('show'))return;
 const k=e.key.toLowerCase(),mod=e.ctrlKey||e.metaKey;
 if(mod&&k==='z'){e.preventDefault();e.shiftKey?redo():undo()}
 else if(mod&&k==='y'){e.preventDefault();redo()}
 else if(mod&&k==='d'){e.preventDefault();dup()}
 else if(mod)return;
 else if(k===' '){e.preventDefault();playing?pause():play()}
 else if(k==='s')split();else if(k==='t'){e.preventDefault();addText()}
 else if(k==='delete'||k==='backspace'){if(sel){e.preventDefault();del()}}
 else if(k==='arrowleft'){e.preventDefault();if(playing)pause();seek(T-(e.shiftKey?1:1/30))}
 else if(k==='arrowright'){e.preventDefault();if(playing)pause();seek(T+(e.shiftKey?1:1/30))}
 else if(k==='escape'){sel=null;renderProps();renderTimeline();draw(T)}
 else if(k==='home')seek(0);else if(k==='end')seek(total());
 else if(k==='+'||k==='=')zoomTL(1.5);else if(k==='-')zoomTL(1/1.5);
});
updUndo();

/* ---------- namuna loyiha ---------- */
async function makeSample(){
 const scenes=[
  {n:'tong.png',sky:['#ffb36b','#ff6f61','#5b2a86'],sun:'#fff2c4',sy:.62,hills:['#3a1f5c','#241338']},
  {n:'tog.png',sky:['#8fd3ff','#4aa3df','#1e5aa8'],sun:'#ffffff',sy:.25,hills:['#2f6f5e','#1d4a3e']},
  {n:'oqshom.png',sky:['#1b1d4a','#5a2d6e','#e0645c'],sun:'#ffcf7a',sy:.7,hills:['#14122e','#0b0a1c']}];
 const files=[];
 for(const s of scenes){
  const c=document.createElement('canvas');c.width=1600;c.height=900;const g=c.getContext('2d');
  const gr=g.createLinearGradient(0,0,0,900);s.sky.forEach((col,i)=>gr.addColorStop(i/(s.sky.length-1),col));g.fillStyle=gr;g.fillRect(0,0,1600,900);
  g.fillStyle=s.sun;g.globalAlpha=.95;g.beginPath();g.arc(1050,s.sy*900,110,0,7);g.fill();g.globalAlpha=1;
  s.hills.forEach((col,i)=>{g.fillStyle=col;g.beginPath();g.moveTo(0,900);for(let x=0;x<=1600;x+=40)g.lineTo(x,620+i*110-Math.sin(x/(260-i*60)+i*2)*90-Math.cos(x/170)*30);g.lineTo(1600,900);g.fill()});
  const b=await new Promise(r=>c.toBlob(r,'image/png'));files.push(new File([b],s.n,{type:'image/png'}));
 }
 const ms=await addFiles(files,false);ms.forEach(m=>m.sample=true);
 S=blank();
 S.clips=ms.map((m,i)=>({...newClip(m),out:[4,3.5,4.5][i],fi:i?0:.8,fo:i===2?1:0,tr:['none','slide','zoom'][i]}));
 S.clips[1].fx={...PRE['Yorqin']};
 S.texts=[newText(TP[0],{text:'Mening sayohatim',start:.4,dur:3.2,size:11}),newText(TP[6],{text:'Tog\' bag\'rida',start:4.4,dur:2.8,x:.27,y:.82,size:5.5}),newText(TP[4],{text:'Oqshom · davomi bor',start:8,dur:3.5,y:.8,size:9})];
 S.ov=[newOv(null,{kind:'shape',shape:'rect',color:'#ffd400',ar:.17,sc:.36,x:.27,y:.82,rad:8,anim:'slide',start:4.3,dur:3,shadow:true})];
 sample=true;renderAll();seek(1.6);
}
setDims();renderAll();setPlayIcon();
if(document.fonts)document.fonts.ready.then(()=>{if(!playing)draw(T)});
makeSample();
}
