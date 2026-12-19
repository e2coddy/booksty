// @ts-nocheck
// Booksty 2.1.2 — self-contained Edge Function for the Supabase dashboard.
// Server-side Booksty reading and pet operations, matching Android BookEntity/PetXpLedger.
const kinds=['want','reading','read','paused','dropped'];
const species=['lavender','rose','phoenix','unicorn','griffin','ice','chimera','kitsune','leviathan','wyvern','pegasus'];
const gifts=['friendship_star','constellation_ribbon','unity_pendant'];
const unlock={friendship_star:0,constellation_ribbon:0,unity_pendant:0,scarf:25,glasses:100,crown:250,wings:500,book:1200,garland:3000,stars:7000,cape:15000,crystal:17500,moon:20000,halo:23000,constellation:26000,legend:30000};
const names=['Лавандовый дракон','Розовый дракон','Огненный феникс','Лунный единорог','Изумрудный грифон','Ледяной дракон','Золотая химера','Сумеречная кицунэ','Морской левиафан','Рубиновая виверна','Звёздный пегас'];
const uuid=x=>typeof x==='string'&&/^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i.test(x);
const fail=msg=>{throw Error(msg)};const check=(v,msg='INVALID_ACTION')=>{if(!v)fail(msg)};
const int=(x,max=10000000)=>Number.isSafeInteger(x)&&x>=0&&x<=max;
const clamp=x=>Math.min(1,Math.max(0,x));const uniq=x=>[...new Set(x)];
const dayValid=x=>typeof x==='string'&&/^\d{4}-\d{2}-\d{2}$/.test(x)&&Number.isFinite(Date.parse(x+'T00:00:00Z'))&&new Date(x+'T00:00:00Z').toISOString().slice(0,10)===x;
const emptyState=(now=Date.now())=>({format:'booknest-backup',version:5,createdAt:now,books:[],pet:{name:'Луми',xp:0,speciesId:'lavender',createdAt:now,accessories:[],equipped:[],collection:{},archivedXp:{},completionOwners:{},pageLedger:{},xpOverflow:{}}});
function parseHistory(s){return String(s||'').split('\n').map(l=>{let a=l.split('|');if(a.length<5||a.length>8)return null;let [day,device,pages,fraction,xp,petId='',seconds='0',sessionId='']=a;return {day,device,pages:Number(pages),fraction:Number(fraction),xp:Number(xp),petId,seconds:Math.max(0,Number(seconds)||0),sessionId}}).filter(e=>e&&Number.isSafeInteger(e.pages)&&e.pages>0&&Number.isFinite(e.fraction)&&e.fraction>=0&&Number.isFinite(e.xp)&&e.xp>=0)}
const encode=es=>es.map(e=>[e.day,e.device,e.pages,e.fraction,e.xp,e.petId||'',e.seconds||0,e.sessionId||''].join('|')).join('\n');
const baseline=b=>b.baseFraction>=0&&b.baseFraction!=null?Number(b.baseFraction):b.pages>0?(b.progress||0)/b.pages:0;
const fraction=(b,before)=>before==null&&b.status==='read'?1:clamp(baseline(b)+(b.baseFraction>=0&&b.baseFraction!=null?parseHistory(b.readingHistory).filter(e=>before==null||e.day<before).reduce((s,e)=>s+e.fraction,0):0));
const devices=b=>b.readerPages>0||b.phonePages>0?[...(b.readerPages>0?['reader']:[]),...(b.phonePages>0?['phone']:[])]:[b.paperPages>0?'phone':'paper'];
const total=(b,d)=>d==='reader'?b.readerPages:d==='phone'&&b.phonePages>0?b.phonePages:b.pages;
const pos=(b,d,before)=>{let t=total(b,d)||0,f=fraction(b,before);return t===0?0:f>=1-1e-9?t:Math.min(t-1,Math.max(0,Math.floor(f*t+1e-8)))};
const pagesOn=(es,d,day)=>es.filter(e=>e.device===d&&e.day===day).reduce((s,e)=>s+e.pages,0);
const clean=(v,n)=>{check(typeof v==='string'||v==null);v=String(v??'').trim();check(v.length<=n);return v};
const own=(o,k)=>Object.hasOwn(o,k);
function normalizePet(p){check(p&&species.includes(p.speciesId),'INVALID_PET');check(int(p.xp,30000)&&int(p.createdAt,Number.MAX_SAFE_INTEGER),'INVALID_PET');for(let k of ['collection','archivedXp','completionOwners','pageLedger','xpOverflow'])p[k]??={};p.accessories??=[];p.equipped=Array.isArray(p.equipped)?p.equipped:typeof p.equipped==='string'?[p.equipped]:[];return p}
function adjust(p,id,delta){if(!id||!delta||id!==p.speciesId&&!own(p.collection,id))return;let old=id===p.speciesId?p.xp:p.archivedXp[id]??30000;let balance=Math.max(0,old+(p.xpOverflow[id]||0)+delta);let xp=Math.min(30000,balance);if(balance>30000)p.xpOverflow[id]=balance-30000;else delete p.xpOverflow[id];if(id===p.speciesId)p.xp=xp;else p.archivedXp[id]=xp}
function completion(p,id,bonus){if(bonus>0){adjust(p,p.speciesId,bonus);p.completionOwners[id]=p.speciesId}else if(bonus<0){adjust(p,p.completionOwners[id]||(!Object.keys(p.collection).length?p.speciesId:null),bonus);delete p.completionOwners[id]}}
function totals(p,es){let a={};for(let e of es){let id=e.petId||(!Object.keys(p.collection).length?p.speciesId:'');if(id===p.speciesId||own(p.collection,id))a[id]=(a[id]||0)+e.xp}return Object.fromEntries(Object.entries(a).map(([id,x])=>[id,Math.floor(x+1e-8)]))}
function trimGear(p){let allowed=id=>own(unlock,id)&&(gifts.includes(id)?p.accessories.includes(id):p.xp>=unlock[id]);p.accessories=uniq(p.accessories.filter(allowed));p.equipped=uniq(p.equipped.filter(allowed))}
function version(b,now){return Math.max(now,(b.updatedAt||0)+1)}
function applyPages(b,p,d,day,delta,seconds,session,now){let es=parseHistory(b.readingHistory),before=totals(p,es);let base=b.baseFraction>=0&&b.baseFraction!=null?b.baseFraction:fraction(b);if(delta>0){let t=total(b,d),f=Math.min(delta/t,1-fraction(b)),actual=Math.min(delta,Math.ceil(f*t-1e-8));check(t>0&&actual>0&&devices(b).includes(d));let rate=d==='paper'?3:Math.min(...devices(b).map(x=>total(b,x)))/t;es.push({day,device:d,pages:actual,fraction:f,xp:f*t*rate,petId:p.speciesId,seconds,sessionId:session})}else{let remaining=-delta;for(let i=es.length-1;i>=0&&remaining>0;i--){let e=es[i];if(e.device!==d||e.day!==day)continue;let removed=Math.min(remaining,e.pages);remaining-=removed;if(removed===e.pages)es.splice(i,1);else{let ratio=(e.pages-removed)/e.pages;es[i]={...e,pages:e.pages-removed,fraction:e.fraction*ratio,xp:e.xp*ratio,seconds:Math.floor(e.seconds*ratio)}}}check(remaining===0,'POSITION_CONFLICT')}
let f=clamp(base+es.reduce((s,e)=>s+e.fraction,0)),done=f>=1-1e-9,bonus=(done?25:0)-(b.completionRewarded?25:0),after=totals(p,es);for(let id of uniq([...Object.keys(before),...Object.keys(after)]))adjust(p,id,(after[id]||0)-(before[id]||0));completion(p,b.id,bonus);Object.assign(b,{baseFraction:base,readingHistory:encode(es),progress:done?b.pages:Math.floor(f*b.pages),status:done?'read':'reading',completionRewarded:done,updatedAt:version(b,now)})}
function validateState(s){check(s?.format==='booknest-backup'&&int(s.version,5)&&s.version>=1&&Array.isArray(s.books)&&s.books.length<=10000,'INVALID_ARCHIVE');let ids=new Set();for(let b of s.books){check(b&&typeof b.id==='string'&&typeof b.title==='string'&&!ids.has(b.id),'INVALID_ARCHIVE');ids.add(b.id)}normalizePet(s.pet);return s}
// Returns a new state. A failed operation never changes the input state.
function mutate(original,cmd,{now=Date.now(),ownedGifts=[],cover=null}={}){let s=validateState(structuredClone(original)),p=s.pet;let a=cmd.payload||{},kind=cmd.kind;check(uuid(cmd.id)&&int(cmd.version,Number.MAX_SAFE_INTEGER),'INVALID_COMMAND');p.accessories=uniq([...p.accessories,...ownedGifts.filter(x=>gifts.includes(x))]);let b=s.books.find(b=>b.id===cmd.bookId),same=b&&!b.deleted&&b.updatedAt===cmd.version;let samePet=a.species===p.speciesId&&a.petCreatedAt===p.createdAt;
if(kind==='book'){check(uuid(cmd.bookId),'INVALID_BOOK');check(cmd.version===0?!b&&a.action==='save':same,'BOOK_CONFLICT');if(a.action==='favorite'){check(typeof a.favorite==='boolean');b.favorite=a.favorite;b.updatedAt=version(b,now)}else if(a.action==='delete'){b.deleted=true;b.coverFile=null;b.cover=null;b.updatedAt=version(b,now)}else if(a.action==='save'){check(int(a.pages)&&int(a.readerPages)&&int(a.phonePages)&&kinds.includes(a.status),'INVALID_BOOK');let electronic=[a.readerPages,a.phonePages].filter(x=>x>0);check(!electronic.length||a.pages===Math.min(...electronic),'INVALID_FORMAT');let title=clean(a.title,300);check(title.length>0&&typeof a.favorite==='boolean'&&(a.rating==null||Number.isFinite(a.rating)&&a.rating>=1&&a.rating<=5));if(!b){b={id:cmd.bookId,title,createdAt:now,updatedAt:0,baseFraction:0,readingHistory:'',status:'want',pages:0,progress:0,completionRewarded:false};s.books.push(b)}let actual=clamp(baseline(b)+(b.baseFraction>=0&&b.baseFraction!=null?parseHistory(b.readingHistory).reduce((v,e)=>v+e.fraction,0):0));let done=a.status==='read',was=b.completionRewarded||b.status==='read';completion(p,b.id,(done?25:0)-(was?25:0));Object.assign(b,{title,author:clean(a.author,300),pages:a.pages,paperPages:0,readerPages:a.readerPages,phonePages:a.phonePages,status:a.status,genre:clean(a.genre,200),rating:a.rating??null,notes:clean(a.notes,6000),favorite:a.favorite,baseFraction:b.baseFraction>=0&&b.baseFraction!=null?b.baseFraction:actual,progress:done?a.pages:Math.floor(actual*a.pages),completionRewarded:done,shelf:clean(a.shelf,200),series:clean(a.series,200),isbn:clean(a.isbn,32),quotes:clean(a.quotes,6000),review:clean(a.review,6000),deleted:false,updatedAt:version(b,now)});if(cover){b.coverFile=cover.name;b.cover=null}}else fail('INVALID_ACTION')}
else if(kind==='action'){
 if(a.action==='rename_pet'){check(samePet&&p.name===a.expectedName,'PET_CONFLICT');let n=clean(a.value,24);check(n.length>0);p.name=n}
 else if(a.action==='equip'){check(samePet&&own(unlock,a.value)&&typeof a.desired==='boolean','PET_CONFLICT');check(!a.desired||p.xp>=unlock[a.value]&&(!gifts.includes(a.value)||p.accessories.includes(a.value)),'ACCESSORY_LOCKED');if(a.desired){p.accessories=uniq([...p.accessories,a.value]);p.equipped=uniq([...p.equipped,a.value])}else p.equipped=p.equipped.filter(x=>x!==a.value)}
 else if(a.action==='egg'){check(samePet&&p.xp>=30000&&species.includes(a.value)&&a.value!==p.speciesId&&!own(p.collection,a.value),'EGG_LOCKED');if(!Object.keys(p.collection).length)for(let book of s.books){book.readingHistory=encode(parseHistory(book.readingHistory).map(e=>({...e,petId:e.petId||p.speciesId})));if(book.completionRewarded&&!p.completionOwners[book.id])p.completionOwners[book.id]=p.speciesId}p.collection[p.speciesId]=p.name;p.archivedXp[p.speciesId]=p.xp;Object.assign(p,{name:names[species.indexOf(a.value)],xp:0,speciesId:a.value,accessories:p.accessories.filter(x=>gifts.includes(x)),equipped:[],createdAt:Math.max(now,p.createdAt+1)})}
 else if(a.action==='cover'){check(same&&cover,'BOOK_CONFLICT');b.coverFile=cover.name;b.cover=null;b.updatedAt=version(b,now)}
 else if(a.action==='position'||a.action==='history'){check(same&&dayValid(a.day)&&['paper','reader','phone'].includes(a.device)&&int(a.expected)&&int(a.target),'BOOK_CONFLICT');let es=parseHistory(b.readingHistory),on=pagesOn(es,a.device,a.day);if(a.action==='history'){check(a.target<a.expected&&on===a.expected,'POSITION_CONFLICT');applyPages(b,p,a.device,a.day,a.target-a.expected,0,'',now)}else{let dayDistance=Math.abs(Date.parse(a.day+'T00:00:00Z')-now);check(dayDistance<=3*86400000&&samePet&&devices(b).includes(a.device)&&a.target<=total(b,a.device)&&a.expected===pos(b,a.device)&&a.target!==a.expected&&int(a.seconds??0,604800),'POSITION_CONFLICT');check(b.status==='reading'||b.status==='read'&&on>0&&baseline(b)+es.reduce((s,e)=>s+e.fraction,0)>=1-1e-9,'POSITION_CONFLICT');check(a.target>=pos(b,a.device,a.day)&&a.target>=a.expected-on&&(!(a.seconds>0)||a.target>a.expected),'POSITION_CONFLICT');applyPages(b,p,a.device,a.day,a.target-a.expected,a.seconds||0,a.seconds>0?cmd.id:'',now)}}else fail('INVALID_ACTION')
}else fail('INVALID_COMMAND');trimGear(p);return s}
function summarize(s){let books=s.books.filter(b=>!b.deleted),p=s.pet;let pages=0,seconds=0;for(let b of books){let es=parseHistory(b.readingHistory),dated=es.reduce((v,e)=>v+e.pages,0),base=b.baseFraction>=0&&b.baseFraction!=null?Math.floor(b.baseFraction*b.pages):Math.max(0,(b.progress||0)-dated);pages+=b.baseFraction>=0&&b.baseFraction!=null?base+dated:b.progress||0;seconds+=base*(devices(b)[0]==='paper'?120:60)+es.reduce((v,e)=>v+(e.seconds>0||e.sessionId?e.seconds:e.pages*(e.device==='paper'?120:60)),0)}return {pages,books:books.filter(b=>b.status==='read').length,reading_seconds:seconds,total_xp:p.xp+Object.keys(p.collection).reduce((v,id)=>v+(p.archivedXp[id]??30000),0)+Object.values(p.xpOverflow).reduce((v,x)=>v+x,0),pet:{species_id:p.speciesId,name:p.name,xp:p.xp,equipped:p.equipped},collection:Object.entries(p.collection).map(([species_id,name])=>({species_id,name,xp:p.archivedXp[species_id]??30000})),reading:books.filter(b=>b.status==='reading').map(b=>({title:b.title,author:b.author||'',pages:b.pages||0,progress:b.progress||0}))}}

// Read only the entries used by Booksty. Bound archive, entry and inflated sizes.
const MAX=64*1024*1024,MAXFILE=32*1024*1024;
function fromBase64(s){if(typeof s!=='string'||s.length>8388608)throw Error('Некорректная облачная копия.');return Uint8Array.from(atob(s),x=>x.charCodeAt(0))}
const CRC_TABLE=Uint32Array.from({length:256},(_,i)=>{for(let k=0;k<8;k++)i=i&1?(i>>>1)^0xedb88320:i>>>1;return i>>>0});
function crc32(bytes){let n=0xffffffff;for(let b of bytes)n=(n>>>8)^CRC_TABLE[(n^b)&255];return (n^0xffffffff)>>>0}
async function readZip(bytes){if(bytes.length>MAX||bytes.length<22)throw Error('Недопустимый размер ZIP.');const v=new DataView(bytes.buffer,bytes.byteOffset,bytes.byteLength),u16=o=>v.getUint16(o,true),u32=o=>v.getUint32(o,true);let end=-1;for(let i=bytes.length-22;i>=Math.max(0,bytes.length-65557);i--)if(u32(i)===0x06054b50&&i+22+u16(i+20)===bytes.length){end=i;break}if(end<0||u16(end+4)||u16(end+6))throw Error('Некорректный ZIP.');let p=u32(end+16),count=u16(end+10),out=new Map(),total=0;if(count>10001||p+u32(end+12)>end)throw Error('Некорректный каталог ZIP.');for(let i=0;i<count;i++){if(p+46>end||u32(p)!==0x02014b50)throw Error('Некорректная запись ZIP.');const expectedCrc=u32(p+16),flags=u16(p+8),method=u16(p+10),size=u32(p+20),rawSize=u32(p+24),nl=u16(p+28),xl=u16(p+30),cl=u16(p+32),off=u32(p+42);if(p+46+nl+xl+cl>end)throw Error('Некорректная запись ZIP.');let name=new TextDecoder().decode(bytes.subarray(p+46,p+46+nl));p+=46+nl+xl+cl;if(name!=='library.json'&&!/^covers\/[a-zA-Z0-9_-]+\.(jpg|jpeg|png|webp|gif)$/i.test(name))continue;if(out.has(name)||flags&1||rawSize>MAXFILE||total+rawSize>MAX||off+30>bytes.length||u32(off)!==0x04034b50)throw Error('Недопустимая запись ZIP.');const start=off+30+u16(off+26)+u16(off+28);if(start+size>bytes.length)throw Error('Повреждён ZIP.');let data=bytes.subarray(start,start+size);if(method===8){const reader=new Blob([data]).stream().pipeThrough(new DecompressionStream('deflate-raw')).getReader();let parts=[],len=0;try{for(;;){let {done,value}=await reader.read();if(done)break;len+=value.length;if(len>rawSize||len>MAXFILE){await reader.cancel();throw Error('Превышен размер ZIP.')}parts.push(value)}}finally{reader.releaseLock()}data=new Uint8Array(len);let at=0;for(let part of parts){data.set(part,at);at+=part.length}}else if(method!==0)throw Error('Неподдерживаемый метод ZIP.');if(data.length!==rawSize||crc32(data)!==expectedCrc)throw Error('Повреждён ZIP.');total+=data.length;out.set(name,data)}if(!out.has('library.json'))throw Error('В архиве отсутствует library.json.');return out}
// Live transactions work on metadata records, not ZIP archives. Legacy ZIPs are read only for migration/restore.
const OBJECT=/^[0-9a-f]{64}\.(jpg|png|webp|gif)$/;
const MAX_IMAGE=25*1024*1024;
const normalizeExt=(hint:string)=>{let x=hint.toLowerCase().split(/[/.]/).pop();return ['png','webp','gif'].includes(x||'')?x!:'jpg'};
const imageMime=(name:string)=>({jpg:'image/jpeg',png:'image/png',webp:'image/webp',gif:'image/gif'})[normalizeExt(name)]!;
async function sha(bytes:Uint8Array){return Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',bytes))).map(x=>x.toString(16).padStart(2,'0')).join('')}
async function attachObject(book:any,bytes:Uint8Array,ext:string,pending:Map<string,Uint8Array>){
 check(bytes.length>0&&bytes.length<=MAX_IMAGE,'INVALID_COVER');
 const suffix=normalizeExt(ext),name=await sha(bytes)+'.'+suffix;
 book.coverFile='covers/'+book.id+'.'+suffix;book.coverObject=name;book.cover=null;pending.set(name,bytes);
}
async function stateFrom(snapshot:any,pending:Map<string,Uint8Array>){
 if(snapshot?.state)return validateState(structuredClone(snapshot.state));
 if(!snapshot?.payload)throw Error('LIBRARY_NOT_INITIALIZED');
 const entries=await readZip(fromBase64(snapshot.payload));
 const state=validateState(JSON.parse(new TextDecoder().decode(entries.get('library.json'))));
 for(const b of state.books){
   let bytes=b.coverFile?entries.get(b.coverFile):null,ext=b.coverFile||'jpg';
   if(!bytes&&typeof b.cover==='string'&&b.cover.startsWith('data:')){
     const m=/^data:image\/(jpeg|jpg|png|webp|gif);base64,(.+)$/s.exec(b.cover);check(m,'INVALID_COVER');bytes=fromBase64(m![2]);ext=m![1];
   }
   if(bytes)await attachObject(b,bytes,ext,pending);
   else{check(!b.coverFile&&!b.cover,'MISSING_LEGACY_COVER');b.coverFile=null;b.coverObject=null;b.cover=null}
 }
 state.version=5;
 return state;
}
async function uploadMissing(base:string,anon:string,auth:string,uid:string,pending:Map<string,Uint8Array>){
 const keys=Array.from(pending.keys());
 for(let start=0;start<keys.length;start+=250){
   const batch=keys.slice(start,start+250),headers={apikey:anon,Authorization:auth,'Content-Type':'application/json'};
   const r=await fetch(base+'/rest/v1/rpc/booksty_v3_missing_covers',{method:'POST',headers,body:JSON.stringify({p_objects:batch}),signal:AbortSignal.timeout(20000),redirect:'error'});
   if(!r.ok)throw Error('STORAGE_ERROR');const missing=await r.json();check(Array.isArray(missing)&&missing.every((x:any)=>batch.includes(x)),'STORAGE_ERROR');
   // Limit simultaneous uploads; previously uploaded content survives a failed compare-and-swap and is reused.
   for(let j=0;j<missing.length;j+=3)await Promise.all(missing.slice(j,j+3).map(async(name:string)=>{
     const path='booksty-covers-v3/'+uid+'/'+name,bytes=pending.get(name)!;
     const res=await fetch(base+'/storage/v1/object/'+path,{method:'POST',headers:{apikey:anon,Authorization:auth,'Content-Type':imageMime(name),'x-upsert':'false'},body:bytes,signal:AbortSignal.timeout(25000),redirect:'error'});
     if(res.ok)return;
     if(res.status!==400&&res.status!==409)throw Error('STORAGE_ERROR');
     const existing=await fetch(base+'/storage/v1/object/authenticated/'+path,{headers:{apikey:anon,Authorization:auth},signal:AbortSignal.timeout(25000),redirect:'error'});
     if(!existing.ok||Number(existing.headers.get('content-length')||0)>MAX_IMAGE)throw Error('STORAGE_ERROR');
     const actual=new Uint8Array(await existing.arrayBuffer());check(actual.length<=MAX_IMAGE&&await sha(actual)===name.split('.')[0],'STORAGE_ERROR');
   }));
 }
}

// Booksty cloud transaction endpoint. Only authenticated users can change their own library.
const origin='https://booksty.pages.dev';
const cors={'Access-Control-Allow-Origin':origin,'Access-Control-Allow-Methods':'POST, OPTIONS','Access-Control-Allow-Headers':'authorization, apikey, content-type','Vary':'Origin','Cache-Control':'no-store'};
const reply=(status:number,body:unknown)=>Response.json(body,{status,headers:cors});
function key(legacy:string,modern:string){let k=Deno.env.get(legacy);if(k)return k;try{return JSON.parse(Deno.env.get(modern)||'{}').default||''}catch{return ''}}
async function bounded(req:Request,max:number){if(!req.body)throw Error('INVALID_BODY');const reader=req.body.getReader(),parts:Uint8Array[]=[];let total=0;try{for(;;){let {done,value}=await reader.read();if(done)break;total+=value.length;if(total>max){await reader.cancel();throw Error('BODY_TOO_LARGE')}parts.push(value)}}finally{reader.releaseLock()}let b=new Uint8Array(total),i=0;for(let p of parts){b.set(p,i);i+=p.length}return JSON.parse(new TextDecoder().decode(b))}
const allowedHost=(u:URL)=>u.protocol==='https:'&&!u.username&&!u.password&&(!u.port||u.port==='443')&&(u.hostname==='covers.openlibrary.org'||u.hostname==='books.google.com'||u.hostname==='books.google.co.uk'||u.hostname==='books.googleusercontent.com'||u.hostname.endsWith('.googleusercontent.com'));
async function fetchCover(raw:string){try{let u=new URL(raw.replace(/^http:\/\//,'https://'));for(let i=0;i<3;i++){if(!allowedHost(u))return null;let r=await fetch(u,{redirect:'manual',signal:AbortSignal.timeout(6000)});if(r.status>=300&&r.status<400&&r.headers.get('location')){u=new URL(r.headers.get('location')!,u);continue}if(!r.ok||!r.body)return null;let a:Uint8Array[]=[],n=0,rd=r.body.getReader();try{for(;;){let {done,value}=await rd.read();if(done)break;n+=value.length;if(n>262144){await rd.cancel();return null}a.push(value)}}finally{rd.releaseLock()}let b=new Uint8Array(n),off=0;for(let x of a){b.set(x,off);off+=x.length}return b}return null}catch{return null}}
function coverExt(b:Uint8Array){if(b.length<12||b.length>262144)return null;if(b[0]===255&&b[1]===216&&b[2]===255&&b[b.length-2]===255&&b[b.length-1]===217)return 'jpg';if(b[0]===137&&b[1]===80&&b[2]===78&&b[3]===71)return 'png';if(new TextDecoder().decode(b.subarray(0,4))==='RIFF'&&new TextDecoder().decode(b.subarray(8,12))==='WEBP')return 'webp';return null}
Deno.serve(async(req:Request)=>{
 if(req.headers.get('Origin')&&req.headers.get('Origin')!==origin)return reply(403,{error:'ORIGIN_NOT_ALLOWED'});
 if(req.method==='OPTIONS')return new Response(null,{status:204,headers:cors});
 if(req.method!=='POST')return reply(405,{error:'METHOD_NOT_ALLOWED'});
 const auth=req.headers.get('Authorization')||'';if(!/^Bearer [\w-]+\.[\w-]+\.[\w-]+$/.test(auth))return reply(401,{error:'SIGN_IN_REQUIRED'});
 const base=Deno.env.get('SUPABASE_URL'),anon=key('SUPABASE_ANON_KEY','SUPABASE_PUBLISHABLE_KEYS'),service=key('SUPABASE_SERVICE_ROLE_KEY','SUPABASE_SECRET_KEYS');if(!base||!anon||!service)return reply(503,{error:'SERVER_NOT_CONFIGURED'});
 let stage='auth';
 try{
 const userResult=await fetch(base+'/auth/v1/user',{headers:{apikey:anon,Authorization:auth},redirect:'error',signal:AbortSignal.timeout(6000)});if(!userResult.ok)return reply(userResult.status===401||userResult.status===403?401:503,{error:'AUTH_FAILED'});
 const user=await userResult.json();if(!uuid(user.id)||user.is_anonymous===true)return reply(401,{error:'SIGN_IN_REQUIRED'});
 const headers:Record<string,string>={apikey:service,'Content-Type':'application/json'};if(!service.startsWith('sb_secret_'))headers.Authorization='Bearer '+service;
 const rpc=async(name:string,args:unknown)=>{
 stage=name==='booksty_v3_server_read'?'database_read':name==='booksty_v3_server_commit'?'database_commit':'backup_read';
 let r:Response;try{r=await fetch(base+'/rest/v1/rpc/'+name,{method:'POST',headers,body:JSON.stringify(args),redirect:'error',signal:AbortSignal.timeout(25000)})}catch(e){throw Error(e instanceof Error&&['TimeoutError','AbortError'].includes(e.name)?'DATABASE_TIMEOUT':'DATABASE_NETWORK_ERROR')}
 if(!r.ok){let e=await r.json().catch(()=>({}));let allowed=['LIVE_REVISION_CONFLICT','METADATA_TOO_LARGE','COVER_NOT_UPLOADED','INVALID_COVER_REFERENCE','INVALID_SNAPSHOT','MISSING_BOOK_RECORD','DUPLICATE_BOOK','INVALID_BOOK','INVALID_COMMAND'];if(allowed.includes(e.message))throw Error(e.message);if(e.code==='57014')throw Error('DATABASE_TIMEOUT');if(e.code==='PGRST202'||e.code==='42883')throw Error('DATABASE_SCHEMA_MISMATCH');if(e.code==='42501')throw Error('DATABASE_PERMISSION_DENIED');console.error('booksty-cloud rpc failure',stage,r.status,typeof e.code==='string'&&/^[A-Z0-9]{5,10}$/.test(e.code)?e.code:'unknown');throw Error('DATABASE_ERROR')}
 try{return await r.json()}catch{throw Error('DATABASE_INVALID_RESPONSE')}
 };
 stage='request_parse';let cmd=await bounded(req,400000);if(!uuid(cmd?.id)||!Number.isSafeInteger(cmd.revision)||cmd.revision<0)return reply(400,{error:'INVALID_COMMAND'});
 let result=await rpc('booksty_v3_server_read',{p_user:user.id,p_id:cmd.id});if(result.receipt)return reply(200,{id:cmd.id,revision:result.receipt});
 const currentRevision=Number(result.revision);
 const recordAction=cmd.kind==='book'&&['save','favorite','delete'].includes(cmd.payload?.action)||cmd.kind==='action'&&['position','history','cover'].includes(cmd.payload?.action);
 if(currentRevision!==cmd.revision&&(!recordAction||cmd.revision>currentRevision||cmd.revision===0))return reply(409,{error:'LIVE_REVISION_CONFLICT'});
 let state:any;const pending=new Map<string,Uint8Array>();
 if(cmd.kind==='init'){if(cmd.revision!==0||result.payload||result.state)return reply(409,{error:'LIVE_REVISION_CONFLICT'});state=emptyState()}
 else if(cmd.kind==='restore'){
  if(!uuid(cmd.payload?.backupId))return reply(400,{error:'INVALID_BACKUP'});
  if(result.payload||result.state){const current=await stateFrom(result,new Map());if(current.books.length||current.pet.xp||Object.keys(current.pet.collection).length||Object.keys(current.pet.xpOverflow).length||Object.keys(current.pet.completionOwners).length)return reply(409,{error:'LIBRARY_NOT_EMPTY'});}
  const backup=await rpc('booksty_v3_backup_read',{p_user:user.id,p_backup:cmd.payload.backupId});if(!backup)return reply(404,{error:'BACKUP_NOT_FOUND'});state=await stateFrom(backup,pending);
 }
 else {
  if(!result.payload&&!result.state)return reply(409,{error:'LIBRARY_NOT_INITIALIZED'});if(cmd.kind!=='book'&&cmd.kind!=='action')return reply(400,{error:'INVALID_COMMAND'});
  stage='library_decode';state=await stateFrom(result,pending);let cover=null,bytes=null;stage='cover_prepare';
  const upload=(cmd.payload?.action==='cover'&&Object.hasOwn(cmd.payload,'cover'))||(cmd.kind==='book'&&cmd.payload?.action==='save'&&Object.hasOwn(cmd.payload,'cover'));
  if(upload){if(typeof cmd.payload.cover!=='string'||!cmd.payload.cover.length||cmd.payload.cover.length>349600)return reply(400,{error:'INVALID_COVER'});try{bytes=fromBase64(cmd.payload.cover)}catch{return reply(400,{error:'INVALID_COVER'})}}
  else if((cmd.kind==='book'&&cmd.payload?.action==='save'||cmd.kind==='action'&&cmd.payload?.action==='cover')&&typeof cmd.payload.coverUrl==='string'&&cmd.payload.coverUrl.length<=2048){bytes=await fetchCover(cmd.payload.coverUrl)}
  if(bytes){let ext=coverExt(bytes);if(ext&&uuid(cmd.bookId))cover={name:'covers/'+cmd.bookId+'.'+ext,bytes};else if(upload)return reply(400,{error:'INVALID_COVER'})}
  if(cmd.kind==='action'&&cmd.payload?.action==='cover'&&!cover)return reply(422,{error:'COVER_DOWNLOAD_FAILED'});
  stage='book_validation';state=mutate(state,cmd,{ownedGifts:result.gifts||[],cover});
  if(cover){const b=state.books.find((x:any)=>x.id===cmd.bookId);check(b,'INVALID_BOOK');await attachObject(b,cover.bytes,cover.name,pending)}
 }
 // An unchanged cover keeps its hash; deleting a book removes the reference, not the immutable file.
 stage='metadata_validation';const refs=new Set<string>();
 for(const b of state.books){if(!b.coverFile){b.coverObject=null;b.cover=null}else{check(typeof b.coverObject==='string'&&OBJECT.test(b.coverObject),'INVALID_COVER_REFERENCE');refs.add(b.coverObject)}}
 for(const name of pending.keys())if(!refs.has(name))pending.delete(name);
 state.version=5;const json=new TextEncoder().encode(JSON.stringify(state));check(json.length<=16777216,'METADATA_TOO_LARGE');
 stage='cover_upload';await uploadMissing(base,anon,auth,user.id,pending);
 stage='metadata_digest';const digest=await sha(json);stage='summary';const summary=summarize(state);
 const revision=await rpc('booksty_v3_server_commit',{p_user:user.id,p_id:cmd.id,p_expected:currentRevision,p_digest:digest,p_state:state,p_summary:summary});return reply(200,{id:cmd.id,revision});
 }catch(e){
 let code=e instanceof Error?e.message:'INTERNAL_ERROR';
 const known=['INVALID_ACTION','INVALID_PET','INVALID_COMMAND','INVALID_BOOK','INVALID_FORMAT','INVALID_ARCHIVE','BOOK_CONFLICT','PET_CONFLICT','POSITION_CONFLICT','ACCESSORY_LOCKED','EGG_LOCKED','LIVE_REVISION_CONFLICT','ARCHIVE_TOO_LARGE','BODY_TOO_LARGE','INVALID_BODY','INVALID_FILENAME','DATABASE_ERROR','DATABASE_TIMEOUT','DATABASE_NETWORK_ERROR','DATABASE_SCHEMA_MISMATCH','DATABASE_PERMISSION_DENIED','DATABASE_INVALID_RESPONSE','STORAGE_ERROR','METADATA_TOO_LARGE','COVER_NOT_UPLOADED','INVALID_COVER_REFERENCE','INVALID_COVER','MISSING_LEGACY_COVER','LIBRARY_NOT_INITIALIZED','INVALID_SNAPSHOT','MISSING_BOOK_RECORD','DUPLICATE_BOOK'];
 if(!known.includes(code))code=e instanceof Error&&['TimeoutError','AbortError'].includes(e.name)?'UPSTREAM_TIMEOUT':stage==='request_parse'?'INVALID_REQUEST':stage==='library_decode'?'LIBRARY_DECODE_ERROR':'INTERNAL_ERROR';
 console.error('booksty-cloud 2.1.2',stage,code);
 const status=code.includes('CONFLICT')?409:code.includes('TIMEOUT')?504:code.startsWith('DATABASE_')||code==='STORAGE_ERROR'?503:['INTERNAL_ERROR','LIBRARY_DECODE_ERROR'].includes(code)?500:400;
 return reply(status,{error:code,stage,build:'2.1.2'});
 }
});
