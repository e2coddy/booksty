import { Capacitor } from '@capacitor/core';
import { Filesystem, Directory } from '@capacitor/filesystem';
import { Camera, CameraResultType, CameraSource } from '@capacitor/camera';
import { CapacitorSQLite, SQLiteConnection } from '@capacitor-community/sqlite';
import { zipSync, unzipSync, strToU8, strFromU8 } from 'fflate';

const $ = id => document.getElementById(id);
const native = Capacitor.isNativePlatform();
const DB_NAME = 'booknest';
const statuses = { want:'Хочу прочитать', reading:'Читаю', read:'Прочитано', paused:'Отложено', dropped:'Брошено' };
let books = [];
let db = null;
let currentCover = '';
let currentCoverPath = '';
let currentCoverMime = 'image/jpeg';
let originalCoverPath = '';
let pet = null;
const petNames = ['Луми','Фиал','Лаврик','Ирис','Пикси','Аметист','Сирень'];
const petStages = [
  {name:'Драконье яйцо',min:0,hint:'Внутри яйца спит маленький дракончик. Читай книги, чтобы помочь ему вылупиться!'},
  {name:'Дракончик',min:50,hint:'Любознательный дракончик растёт вместе с каждой прочитанной страницей.'},
  {name:'Юный хранитель',min:150,hint:'Он уже умеет беречь самые удивительные истории.'},
  {name:'Хранитель книг',min:350,hint:'Настоящий защитник книжного волшебства.'},
  {name:'Древний мудрец',min:700,hint:'Легендарный дракон, знающий тысячи историй.'}
];
const petAccessories = [
  {id:'scarf',name:'Лавандовый шарфик',emoji:'🧣',min:25},
  {id:'glasses',name:'Очки читателя',emoji:'👓',min:100},
  {id:'crown',name:'Корона знаний',emoji:'👑',min:250},
  {id:'wings',name:'Крылья мечты',emoji:'🪽',min:500}
];

const uid = () => globalThis.crypto?.randomUUID?.() || `b-${Date.now()}-${Math.random().toString(16).slice(2)}`;
const now = () => Date.now();
const esc = value => String(value ?? '').replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
function toast(message){ const el=$('toast'); el.textContent=message; el.classList.add('show'); setTimeout(()=>el.classList.remove('show'),2600); }

async function initDatabase(){
  if(native){
    try{
      const sqlite = new SQLiteConnection(CapacitorSQLite);
      db = await sqlite.createConnection(DB_NAME, false, 'no-encryption', 1, false);
      await db.open();
      await db.execute(`CREATE TABLE IF NOT EXISTS books (id TEXT PRIMARY KEY NOT NULL, data TEXT NOT NULL, updated_at INTEGER NOT NULL, deleted INTEGER NOT NULL DEFAULT 0);`);
      await db.execute(`CREATE TABLE IF NOT EXISTS app_state (key TEXT PRIMARY KEY NOT NULL, value TEXT NOT NULL);`);
      const result = await db.query('SELECT data FROM books ORDER BY updated_at DESC');
      books = (result.values || []).map(row => JSON.parse(row.data));
      const stateResult = await db.query('SELECT value FROM app_state WHERE key = ?', ['pet']);
      pet = stateResult.values?.length ? JSON.parse(stateResult.values[0].value) : null;
      await migrateLegacyCovers();
      return;
    }catch(error){ console.error('SQLite init failed',error); toast('Не удалось открыть SQLite. Проверь установку Android-плагина.'); }
  }
  try { books = JSON.parse(localStorage.getItem('booknest.books') || '[]'); } catch { books=[]; }
  try { pet = JSON.parse(localStorage.getItem('booknest.pet') || 'null'); } catch { pet=null; }
}
async function persistPet(){
  if(db) await db.run('INSERT OR REPLACE INTO app_state (key,value) VALUES (?,?)',['pet',JSON.stringify(pet)]);
  else localStorage.setItem('booknest.pet',JSON.stringify(pet));
}
function ensurePet(){
  if(!pet) pet={name:petNames[Math.floor(Math.random()*petNames.length)],xp:0,accessories:[],equipped:'',createdAt:now()};
  if(!Array.isArray(pet.accessories))pet.accessories=[];
  if(typeof pet.equipped==='string')pet.equipped=pet.equipped?[pet.equipped]:[];
  if(!Array.isArray(pet.equipped))pet.equipped=[];
  if(!pet.pageLedger)pet.pageLedger=Object.fromEntries(books.map(b=>[b.id,Number(b.progress)||0]));
  if(typeof pet.xp!=='number')pet.xp=0;
}

async function persistBook(book){
  if(db){ await db.run('INSERT OR REPLACE INTO books (id,data,updated_at,deleted) VALUES (?,?,?,?)',[book.id,JSON.stringify(book),book.updatedAt,book.deleted?1:0]); }
  else localStorage.setItem('booknest.books',JSON.stringify(books));
}
async function persistAll(){
  if(db){
    await db.execute('DELETE FROM books');
    for(const book of books) await persistBook(book);
  } else localStorage.setItem('booknest.books',JSON.stringify(books));
}

function visibleBooks(){return books.filter(b=>!b.deleted)}
async function coverUrl(book){
  if(book.coverPath && native){
    try{const result=await Filesystem.getUri({path:book.coverPath,directory:Directory.Data});return Capacitor.convertFileSrc(result.uri);}catch(e){console.warn('Cover path unavailable',e);return '';}
  }
  return book.cover || '';
}
let activeView = 'home';
async function render(){
  const live=visibleBooks().sort((a,b)=>(b.updatedAt||0)-(a.updatedAt||0));
  const pages=live.reduce((n,b)=>n+Math.min(Number(b.progress)||0,Number(b.pages)||Infinity),0);
  const read=live.filter(b=>b.status==='read').length;
  if($('statsTotal'))$('statsTotal').textContent=live.length;
  if($('statsRead'))$('statsRead').textContent=read;
  if($('statsPages'))$('statsPages').textContent=pages.toLocaleString('ru-RU');
  if($('statsHours'))$('statsHours').textContent=Math.floor(pages/30)+' ч';
  if(!$('petView').classList.contains('hidden'))renderPet();
  const q=( $('searchInput')?.value || $('homeSearchInput')?.value || '').trim().toLocaleLowerCase('ru');
  const filter=$('statusFilter')?.value || 'all';
  const filtered=live.filter(b=>(filter==='all'||b.status===filter)&&`${b.title} ${b.author} ${b.genre}`.toLocaleLowerCase('ru').includes(q));
  const cardHTML=(b,compact=false)=>{
    const total=Math.max(0,Number(b.pages)||0), progress=Math.max(0,Number(b.progress)||0), pct=total?Math.min(100,Math.round(progress/total*100)):(b.status==='read'?100:0);
    return `<article class="${compact?'recent-card':'book-card'}" data-book="${esc(b.id)}"><div class="${compact?'recent-cover':'book-cover'}">${b.coverPath||b.cover?`<img data-cover-id="${esc(b.id)}" alt="Обложка ${esc(b.title)}">`:'<span class="cover-placeholder">▤</span>'}</div><div class="${compact?'recent-details':'book-details'}"><h3>${esc(b.title)}</h3><p>${esc(b.author||'Автор не указан')}</p>${compact?`<div class="recent-rating">★ ${b.rating??'—'}</div>`:`<div class="book-meta"><span class="status-pill">${statuses[b.status]||'Книга'}</span><span>${total?`${Math.min(progress,total)}/${total}`:'—'}</span></div><div class="progress"><span style="width:${pct}%"></span></div>`}</div><button class="favorite-toggle ${b.favorite?'is-favorite':''}" data-fav="${esc(b.id)}" aria-label="${b.favorite?'Убрать из избранного':'В избранное'}">${b.favorite?'♥':'♡'}</button>${compact?'<span class="recent-arrow">›</span>':''}</article>`;
  };
  $('recentBooks').innerHTML=live.slice(0,4).map(b=>cardHTML(b,true)).join('');
  $('homeEmpty').classList.toggle('hidden',live.length>0);
  $('recentBooks').classList.toggle('hidden',live.length===0);
  $('bookGrid').innerHTML=filtered.map(b=>cardHTML(b,false)).join('');
  $('emptyState').classList.toggle('hidden',live.length>0);
  const favs=live.filter(b=>b.favorite);
  $('favoriteBooks').innerHTML=favs.map(b=>cardHTML(b,false)).join('');
  $('favoritesEmpty').classList.toggle('hidden',favs.length>0);
  for(const b of live){const imgs=document.querySelectorAll(`[data-cover-id="${CSS.escape(b.id)}"]`);if(imgs.length){const src=await coverUrl(b);for(const img of imgs){if(src)img.src=src;else img.parentElement.textContent='▤';}}}
}
function openById(id){const b=books.find(x=>x.id===id&&!x.deleted);if(b)openBook(b);}
function setView(view){
  activeView=view;
  const views={home:'homeView',library:'libraryView',stats:'statsView',favorites:'favoritesView',profile:'profileView',pet:'petView'};
  Object.entries(views).forEach(([key,id])=>$(id).classList.toggle('hidden',key!==view));
  document.querySelectorAll('[data-nav]').forEach(btn=>btn.classList.toggle('active',btn.dataset.nav===view));
  if(view==='pet')renderPet();
  if(view==='library'){$('searchInput').value=$('homeSearchInput').value;}
  render();
}

function openBook(book){
  const b=book||{}; $('dialogTitle').textContent=book?'Редактировать книгу':'Новая книга';
  $('bookId').value=b.id||''; $('titleInput').value=b.title||''; $('authorInput').value=b.author||'';
  $('pagesInput').value=b.pages??''; $('progressInput').value=b.progress??0; $('statusInput').value=b.status||'want';
  $('genreInput').value=b.genre||''; $('ratingInput').value=b.rating??''; $('notesInput').value=b.notes||''; currentCover=b.cover||''; currentCoverPath=b.coverPath||''; currentCoverMime=b.coverMime||'image/jpeg'; originalCoverPath=currentCoverPath; updateCoverPreview();
  $('deleteBookBtn').classList.toggle('hidden',!book); $('bookDialog').showModal();
}
async function updateCoverPreview(){ const src=currentCoverPath?await coverUrl({coverPath:currentCoverPath}):currentCover; $('coverPreview').innerHTML=src?`<img src="${src}" alt="Обложка">`:'📖'; $('removeCoverBtn').classList.toggle('hidden',!src); }
async function writeCoverToAppFolder(base64, mime='image/jpeg'){
  const ext=(mime.split('/')[1]||'jpeg').replace('jpeg','jpg').replace(/[^a-z0-9]/gi,'')||'jpg';
  const path=`covers/${uid()}.${ext}`;
  await Filesystem.writeFile({path,data:base64,directory:Directory.Data,recursive:true});
  return path;
}
async function removeStoredCover(path){if(!path||!native)return;try{await Filesystem.deleteFile({path,directory:Directory.Data});}catch(e){console.warn('Could not remove cover file',e);}}
async function migrateLegacyCovers(){
  if(!native)return;
  let changed=false;
  for(const book of books){
    if(book.cover && !book.coverPath && book.cover.startsWith('data:')){
      const [meta,data]=book.cover.split(',');const mime=(meta.match(/data:([^;]+)/)||[])[1]||'image/jpeg';
      try{book.coverPath=await writeCoverToAppFolder(data,mime);book.coverMime=mime;delete book.cover;changed=true;}catch(e){console.warn('Legacy cover migration failed',e);}
    }
  }
  if(changed)await persistAll();
}
async function pickCover(){
  try{
    const photo=await Camera.getPhoto({quality:88,allowEditing:true,resultType:CameraResultType.Base64,source:CameraSource.Photos,correctOrientation:true});
    const mime=`image/${(photo.format||'jpeg').toLowerCase().replace('jpg','jpeg')}`;
    if(native){
      const path=await writeCoverToAppFolder(photo.base64String,mime);
      if(currentCoverPath && currentCoverPath!==originalCoverPath)await removeStoredCover(currentCoverPath);
      currentCoverPath=path;currentCover='';currentCoverMime=mime;
    }else{currentCover=`data:${mime};base64,${photo.base64String}`;currentCoverPath='';currentCoverMime=mime;}
    await updateCoverPreview();
  }catch(e){ if(e?.message && !/cancel/i.test(e.message)) toast(`Не удалось сохранить фото: ${e.message}`); }
}
async function saveBook(event){
  event.preventDefault();
  const id=$('bookId').value||uid(); const old=books.find(b=>b.id===id);
  const pages=Math.max(0,Number($('pagesInput').value)||0); const progress=Math.max(0,Math.min(pages||Number.MAX_SAFE_INTEGER,Number($('progressInput').value)||0));
  const book={id,title:$('titleInput').value.trim(),author:$('authorInput').value.trim(),pages,progress,status:$('statusInput').value,genre:$('genreInput').value.trim(),rating:$('ratingInput').value?Math.max(1,Math.min(5,Number($('ratingInput').value))):null,notes:$('notesInput').value.trim(),cover:currentCover,coverPath:currentCoverPath,coverMime:currentCoverMime,favorite:old?.favorite||false,createdAt:old?.createdAt||now(),updatedAt:now(),deleted:false,completionRewarded:old?.completionRewarded||(old?.status==='read')};
  if(!book.title)return;
  const index=books.findIndex(b=>b.id===id); if(index>=0)books[index]=book;else books.push(book);
  const credited=Number(pet.pageLedger[id])||0;
  pet.xp+=Math.max(0,progress-credited);
  pet.pageLedger[id]=Math.max(credited,progress);
  if(book.status==='read' && !book.completionRewarded){if(old?.status!=='read')pet.xp+=25;book.completionRewarded=true;}
  try{await persistBook(book);await persistPet();}catch(e){toast('Ошибка сохранения в базу: '+e.message);return;}
  if(old?.coverPath && old.coverPath!==book.coverPath)await removeStoredCover(old.coverPath);
  originalCoverPath=book.coverPath;
  $('bookDialog').close(); render(); toast('Книга сохранена');
}
async function deleteBook(){
  const id=$('bookId').value; const b=books.find(x=>x.id===id); if(!b)return;
  if(!confirm(`Удалить «${b.title}» из библиотеки?`))return;
  b.deleted=true;b.updatedAt=now(); const oldCoverPath=b.coverPath;b.coverPath='';b.cover=''; await persistBook(b); await removeStoredCover(oldCoverPath); $('bookDialog').close();render();toast('Книга удалена');
}

function base64ToBytes(dataUrl){const raw=dataUrl.split(',')[1]||'';const bin=atob(raw);const out=new Uint8Array(bin.length);for(let i=0;i<bin.length;i++)out[i]=bin.charCodeAt(i);return out;}
function bytesToBase64(bytes){let bin='';const step=0x8000;for(let i=0;i<bytes.length;i+=step)bin+=String.fromCharCode(...bytes.subarray(i,i+step));return btoa(bin);}
async function makeBackupBytes(){
  const files={};
  const records=[];
  for(const original of books){
    const copy={...original};
    if(copy.coverPath && native){
      const stored=await Filesystem.readFile({path:copy.coverPath,directory:Directory.Data});
      const path=`covers/${encodeURIComponent(copy.id)}.${(copy.coverMime||'image/jpeg').split('/')[1]||'jpg'}`;
      files[path]=base64ToBytes(`data:${copy.coverMime||'image/jpeg'};base64,${stored.data}`);delete copy.coverPath;delete copy.cover;copy.coverFile=path;
    }else if(copy.cover){
      const path=`covers/${encodeURIComponent(copy.id)}.img`;files[path]=base64ToBytes(copy.cover);delete copy.cover;copy.coverFile=path;
    }
    records.push(copy);
  }
  files['library.json']=strToU8(JSON.stringify({format:'booknest-backup',version:4,createdAt:now(),books:records,pet},null,2));
  return zipSync(files,{level:6});
}
async function parseBackupBytes(bytes){
  const files=unzipSync(bytes);if(!files['library.json'])throw new Error('В архиве нет library.json');
  const payload=JSON.parse(strFromU8(files['library.json']));if(!Array.isArray(payload.books))throw new Error('Некорректный архив Booknest');
  const imported=[];
  for(const original of payload.books){
    const b={...original};
    if(b.coverFile&&files[b.coverFile]){
      const ext=(b.coverFile.split('.').pop()||'jpg').toLowerCase();const mime=ext==='png'?'image/png':ext==='webp'?'image/webp':'image/jpeg';
      if(native){b.coverPath=`covers/import_${uid()}.${ext}`;await Filesystem.writeFile({path:b.coverPath,data:bytesToBase64(files[b.coverFile]),directory:Directory.Data,recursive:true});b.coverMime=mime;}
      else b.cover=`data:${mime};base64,${bytesToBase64(files[b.coverFile])}`;
    }
    delete b.coverFile;imported.push(b);
  }
  imported.pet=payload.pet||null;
  return imported;
}
function downloadBlob(blob,name){const url=URL.createObjectURL(blob);const a=document.createElement('a');a.href=url;a.download=name;a.click();setTimeout(()=>URL.revokeObjectURL(url),1500);}
async function exportZip(){try{const bytes=await makeBackupBytes();downloadBlob(new Blob([bytes],{type:'application/zip'}),`booknest-backup-${new Date().toISOString().slice(0,10)}.zip`);toast('ZIP-резервная копия создана');}catch(e){toast('Не удалось создать ZIP: '+e.message);}}
async function importZip(file){try{const imported=await parseBackupBytes(new Uint8Array(await file.arrayBuffer()));const importedPet=imported.pet;await mergeImportedBooks(imported);if(importedPet)pet=importedPet;await persistAll();await persistPet();render();toast(`Импортировано записей: ${imported.length}`);}catch(e){toast('Не удалось импортировать ZIP: '+e.message);}}
async function mergeImportedBooks(imported){
  const map=new Map(books.map(b=>[b.id,b]));
  for(const incoming of imported){const existing=map.get(incoming.id);if(!existing){books.push(incoming);continue;}const index=books.findIndex(b=>b.id===incoming.id);if((incoming.updatedAt||0)>(existing.updatedAt||0)){if(existing.coverPath && existing.coverPath!==incoming.coverPath)await removeStoredCover(existing.coverPath);books[index]=incoming;}else if(incoming.coverPath){await removeStoredCover(incoming.coverPath);}}
}
function exportJson(){downloadBlob(new Blob([JSON.stringify({format:'booknest-json',version:3,books},null,2)],{type:'application/json'}),'booknest-data.json');}
function bind(){
  ensurePet(); persistPet();
  document.querySelectorAll('[data-nav]').forEach(btn=>btn.onclick=()=>setView(btn.dataset.nav));
  document.querySelectorAll('[data-go]').forEach(btn=>btn.onclick=()=>setView(btn.dataset.go));
  $('homeAddBtn').onclick=()=>openBook();$('profileSettingsBtn').onclick=()=>$('settingsDialog').showModal();
  $('recentBooks').onclick=e=>{const fav=e.target.closest('[data-fav]');if(fav){e.stopPropagation();toggleFavorite(fav.dataset.fav);return;}const card=e.target.closest('[data-book]');if(card)openById(card.dataset.book);};
  $('favoriteBooks').onclick=e=>{const fav=e.target.closest('[data-fav]');if(fav){e.stopPropagation();toggleFavorite(fav.dataset.fav);return;}const card=e.target.closest('[data-book]');if(card)openById(card.dataset.book);};
  $('bookGrid').onclick=e=>{const fav=e.target.closest('[data-fav]');if(fav){e.stopPropagation();toggleFavorite(fav.dataset.fav);return;}const card=e.target.closest('[data-book]');if(card)openById(card.dataset.book);};
  $('homeSearchInput').oninput=()=>{ $('searchInput').value=$('homeSearchInput').value; setView('library'); }; 
  $('themeToggle').onclick=()=>{document.body.classList.toggle('dark');localStorage.setItem('booknest.theme',document.body.classList.contains('dark')?'dark':'light');};
  if(localStorage.getItem('booknest.theme')==='dark')document.body.classList.add('dark');
  $('settingsBtn').onclick=()=>$('settingsDialog').showModal();$('closeSettings').onclick=()=>$('settingsDialog').close();
  $('addBookBtn').onclick=()=>openBook();const closeBookDialog=async()=>{if(currentCoverPath && currentCoverPath!==originalCoverPath)await removeStoredCover(currentCoverPath);$('bookDialog').close();};$('closeDialog').onclick=closeBookDialog;$('cancelBtn').onclick=closeBookDialog;
  $('bookForm').addEventListener('submit',saveBook);$('deleteBookBtn').onclick=deleteBook;$('pickCoverBtn').onclick=pickCover;$('removeCoverBtn').onclick=async()=>{if(currentCoverPath && currentCoverPath!==originalCoverPath)await removeStoredCover(currentCoverPath);currentCover='';currentCoverPath='';await updateCoverPreview();};
  $('searchInput').oninput=render;$('statusFilter').onchange=render;
  $('exportZipBtn').onclick=exportZip;$('exportJsonBtn').onclick=exportJson;
  $('importZipInput').onchange=e=>{const file=e.target.files?.[0];if(file)importZip(file);e.target.value='';};
  document.body.classList.toggle('dark',localStorage.getItem('booknest.theme')==='dark');
}

async function toggleFavorite(id){const b=books.find(x=>x.id===id);if(!b)return;b.favorite=!b.favorite;b.updatedAt=now();await persistBook(b);render();}
function switchView(view){setView(view);}
function dragonIllustration(stageIndex, equipped){
  if(stageIndex === 0) return `<svg class="dragon-art stage-0" viewBox="0 0 320 320" role="img" aria-label="Лавандовое драконье яйцо" xmlns="http://www.w3.org/2000/svg"><defs><linearGradient id="egg-shell" x2="1" y2="1"><stop stop-color="#f9f0ff"/><stop offset=".55" stop-color="#d6bdf2"/><stop offset="1" stop-color="#ad8dde"/></linearGradient></defs><path d="M160 42C116 42 72 139 72 204S109 280 160 280 248 255 248 204 204 42 160 42Z" fill="url(#egg-shell)" stroke="#8064bd" stroke-width="5"/><ellipse cx="122" cy="131" rx="11" ry="31" fill="white" opacity=".45"/><g fill="#f5d78d"><path d="M171 93l4 8 8 4-8 4-4 8-4-8-8-4 8-4Z"/><path d="M199 163l5 12 12 5-12 5-5 12-5-12-12-5 12-5Z"/><path d="M130 205l4 9 9 4-9 4-4 9-4-9-9-4 9-4Z"/></g></svg>`;

  const grown = stageIndex >= 2;
  const elder = stageIndex >= 4;
  const wings = equipped.includes('wings') ? `<g class="dragon-wear dragon-wings"><path d="M104 155C44 83 19 112 47 184c14 34 39 42 72 16M216 155c60-72 85-43 57 29-14 34-39 42-72 16" fill="#b99be9" stroke="#8064bd" stroke-width="5"/><path d="M65 151l42 29M255 151l-42 29" stroke="#e9ddff" stroke-width="5" stroke-linecap="round"/></g>` : '';
  const scarf = equipped.includes('scarf') ? `<g class="dragon-wear dragon-scarf"><path d="M116 213q44 25 88 0l-7 21q-37 21-74 0z" fill="#9c79d6" stroke="#7554b5" stroke-width="3"/><path d="M180 226l16 37-18 5-9-36" fill="#b69ae8" stroke="#7554b5" stroke-width="3" stroke-linejoin="round"/><path d="M124 222q30 12 52 3" fill="none" stroke="#e8dcff" stroke-width="3" stroke-linecap="round"/></g>` : '';
  const glasses = equipped.includes('glasses') ? `<g class="dragon-wear dragon-glasses" fill="none" stroke="#5d477e" stroke-width="5"><circle cx="126" cy="157" r="17"/><circle cx="194" cy="157" r="17"/><path d="M143 156q17-9 34 0M109 153l-10-5M211 153l10-5" stroke-linecap="round"/></g>` : '';
  const crown = equipped.includes('crown') ? `<g class="dragon-wear dragon-crown"><path d="M126 78l-8-25 22 15 20-31 20 31 22-15-8 25z" fill="#f4cf78" stroke="#b88737" stroke-width="4" stroke-linejoin="round"/><path d="M126 78h68v10h-68z" fill="#e9b958" stroke="#b88737" stroke-width="3"/><circle cx="160" cy="66" r="5" fill="#a88ae0"/></g>` : '';
  const horns = elder ? `<path d="M119 111q-30-7-28-35 14 13 29 8M201 111q30-7 28-35-14 13-29 8" fill="#e7c5f2" stroke="#8b6bb7" stroke-width="5" stroke-linejoin="round"/>` : grown ? `<path d="M120 112q-18-14-12-31 14 8 19 19M200 112q18-14 12-31-14 8-19 19" fill="#e7c5f2" stroke="#8b6bb7" stroke-width="5"/>` : `<path d="M121 116q-12-9-8-20 10 5 14 13M199 116q12-9 8-20-10 5-14 13" fill="#e7c5f2" stroke="#8b6bb7" stroke-width="4"/>`;
  const scale = stageIndex === 0 ? .86 : stageIndex === 1 ? .94 : stageIndex === 2 ? 1 : stageIndex === 3 ? 1.05 : 1.1;
  return `<svg class="dragon-art stage-${stageIndex}" viewBox="0 0 320 320" role="img" aria-label="Лавандовый дракончик" xmlns="http://www.w3.org/2000/svg"><g transform="translate(160 168) scale(${scale}) translate(-160 -168)">${wings}<path d="M119 220C82 245 67 273 88 281q28 8 53-32" fill="#ad91dc" stroke="#8064bd" stroke-width="5" stroke-linecap="round"/><path d="M201 220c37 25 50 53 29 61q-28 8-53-32" fill="#ad91dc" stroke="#8064bd" stroke-width="5" stroke-linecap="round"/><ellipse cx="160" cy="211" rx="62" ry="67" fill="#c7afea" stroke="#8064bd" stroke-width="5"/><ellipse cx="160" cy="218" rx="36" ry="47" fill="#eee2fb"/><path d="M112 194q-35 10-31 39 19 3 37-14M208 194q35 10 31 39-19 3-37-14" fill="#b99be4" stroke="#8064bd" stroke-width="5" stroke-linejoin="round"/><path d="M116 133q-15-30-3-50 14 9 23 30M204 133q15-30 3-50-14 9-23 30" fill="#c7afea" stroke="#8064bd" stroke-width="5" stroke-linejoin="round"/>${horns}<ellipse cx="160" cy="153" rx="65" ry="58" fill="#d6c2f0" stroke="#8064bd" stroke-width="5"/><ellipse cx="126" cy="159" rx="8" ry="12" fill="#49385f"/><ellipse cx="194" cy="159" rx="8" ry="12" fill="#49385f"/><circle cx="123" cy="155" r="3" fill="white"/><circle cx="191" cy="155" r="3" fill="white"/><ellipse cx="160" cy="179" rx="22" ry="13" fill="#f1d9e8"/><path d="M151 178q9 8 18 0" fill="none" stroke="#8c5c82" stroke-width="3" stroke-linecap="round"/><circle cx="105" cy="181" r="10" fill="#e8a6c6" opacity=".75"/><circle cx="215" cy="181" r="10" fill="#e8a6c6" opacity=".75"/><path d="M144 100l16-11 16 11" fill="none" stroke="#a78bd4" stroke-width="5" stroke-linecap="round"/><path d="M138 271q22 10 44 0" fill="none" stroke="#8064bd" stroke-width="5" stroke-linecap="round"/>${scarf}${glasses}${crown}</g></svg>`;
}

function renderPet(){
  const host=$('petView'); if(!host||!pet)return;
  const stage=petStages.slice().reverse().find(s=>pet.xp>=s.min)||petStages[0];
  const next=petStages.find(s=>s.min>pet.xp);
  const progress=next?Math.round((pet.xp-stage.min)/(next.min-stage.min)*100):100;
  const activeBooks=visibleBooks().filter(b=>b.status==='reading' && Number(b.pages)>Number(b.progress));
  host.innerHTML=`
    <div class="pet-heading"><p class="eyebrow">ТВОЙ КНИЖНЫЙ КОМПАНЬОН</p><h1>Маленький хранитель<br><em>больших историй.</em></h1><p class="pet-subtitle">Читай в своём ритме — и ваш маленький дракон будет расти вместе с тобой.</p></div>
    <div class="pet-hero-card">
      <div class="pet-orb"><span class="pet-spark spark-one">✦</span><span class="pet-spark spark-two">✧</span>${dragonIllustration(petStages.indexOf(stage),pet.equipped)}</div>
      <div class="pet-info"><span class="pet-stage">${stage.name}</span><h2>${esc(pet.name)}</h2><p>${stage.hint}</p><div class="pet-xp-line"><span>Уровень ${petStages.indexOf(stage)+1}</span><b>${pet.xp} XP</b></div><div class="pet-xp-track"><span style="width:${progress}%"></span></div><small>${next?`${next.min-pet.xp} XP до следующего взросления`:'Максимальная стадия достигнута'}</small><button class="text-button" id="renamePetBtn">Изменить имя</button></div>
    </div>
    <div class="pet-columns">
      <section class="pet-panel"><div class="pet-panel-title"><div><p class="eyebrow">ЧИТАТЕЛЬСКИЙ РОСТ</p><h2>Помоги ему расти</h2></div><span class="pet-panel-icon">📖</span></div><p class="muted">За каждую новую страницу питомец получает 1 XP. За завершение книги — ещё 25 XP. Награда за завершение выдаётся один раз.</p>
      ${activeBooks.length?activeBooks.map(b=>`<div class="pet-book-row"><div><b>${esc(b.title)}</b><small>${esc(b.author||'Автор не указан')}</small><small>${Number(b.progress)||0} из ${Number(b.pages)||'—'} страниц</small></div><div class="pet-book-actions"><button class="secondary-button" data-pages="${esc(b.id)}" data-add="1">+1</button><button class="primary-button" data-pages="${esc(b.id)}" data-add="5">+5</button></div></div>`).join(''):'<div class="pet-empty">Добавь книгу со статусом «Читаю», чтобы отмечать страницы прямо здесь.</div>'}</section>
      <section class="pet-panel"><div class="pet-panel-title"><div><p class="eyebrow">МАЛЕНЬКИЕ НАГРАДЫ</p><h2>Аксессуары</h2></div><span class="pet-panel-icon">🎀</span></div><p class="muted">Украшения открываются по мере чтения. Выбери, что наденет дракончик.</p><div class="accessory-list">${petAccessories.map(a=>{const open=pet.xp>=a.min,own=pet.accessories.includes(a.id);return `<button class="accessory-item ${open?'':'locked'} ${pet.equipped.includes(a.id)?'equipped':''}" data-accessory="${a.id}" ${open?'':'disabled'}><span>${a.emoji}</span><span><b>${a.name}</b><small>${own?'Открыто':open?'Доступно':'Откроется на '+a.min+' XP'}</small></span><strong>${pet.equipped.includes(a.id)?'Снять':own?'Надеть':open?'Забрать':'🔒'}</strong></button>`}).join('')}</div></section>
    </div><p class="pet-footnote">Без голода, болезней и штрафов за перерывы. Дракончик всегда ждёт тебя 🪻</p>`;
  $('renamePetBtn').onclick=async()=>{const value=prompt('Как назовём дракончика?',pet.name);if(value?.trim()){pet.name=value.trim().slice(0,24);await persistPet();renderPet();}};
  host.querySelectorAll('[data-pages]').forEach(btn=>btn.onclick=async()=>{const b=books.find(x=>x.id===btn.dataset.pages);if(!b)return;const old=Number(b.progress)||0,max=Number(b.pages)||old+Number(btn.dataset.add),add=Math.min(Number(btn.dataset.add),Math.max(0,max-old));if(!add)return;b.progress=old+add;b.updatedAt=now();pet.xp+=add;pet.pageLedger[b.id]=Math.max(Number(pet.pageLedger[b.id])||0,b.progress);if(b.progress>=max&&!b.completionRewarded){b.status='read';b.completionRewarded=true;pet.xp+=25;toast('Книга завершена! +25 XP');}await persistBook(b);await persistPet();render();});
  host.querySelectorAll('[data-accessory]').forEach(btn=>btn.onclick=async()=>{const a=petAccessories.find(x=>x.id===btn.dataset.accessory);if(!a||pet.xp<a.min)return;if(!pet.accessories.includes(a.id))pet.accessories.push(a.id);pet.equipped=Array.isArray(pet.equipped)?pet.equipped:[];pet.equipped=pet.equipped.includes(a.id)?pet.equipped.filter(x=>x!==a.id):[...pet.equipped,a.id];await persistPet();renderPet();toast(pet.equipped.includes(a.id)?'Аксессуар надет':'Аксессуар снят');});
}

(async function bootstrap(){try{await initDatabase();bind();render();}catch(error){console.error('Ошибка запуска Booknest:',error);toast('Не удалось запустить приложение');}})();
