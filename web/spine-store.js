// Private photographs of actual spines. Separate from a book's front-cover image and XP.
export const spinePathOk = path => /^[0-9a-f-]{36}\/[-0-9a-f]{36}\/[-0-9a-f]{36}\.jpg$/.test(String(path||''));
export const spineObjectPath = (uid,bookId,imageId) => `${uid}/${bookId}/${imageId}.jpg`;

export async function compressSpinePhoto(file) {
  if(!file || !/^image\//.test(file.type) || file.size>15*1024*1024)throw Error('Выбери фотографию JPG/PNG до 15 МБ.');
  const bitmap=await createImageBitmap(file);
  try {
    // The exact crop was confirmed in the editor. Do not center-crop again.
    const sw=bitmap.width,sh=bitmap.height;
    const scale=Math.min(1,1800/sh,900/sw),w=Math.max(1,Math.round(sw*scale)),h=Math.max(1,Math.round(sh*scale));
    const canvas=document.createElement('canvas');canvas.width=w;canvas.height=h;
    const ctx=canvas.getContext('2d');if(!ctx)throw Error('Не удалось обработать фото.');
    ctx.fillStyle='#fff';ctx.fillRect(0,0,w,h);ctx.drawImage(bitmap,0,0,sw,sh,0,0,w,h);
    const blob=await new Promise(resolve=>canvas.toBlob(resolve,'image/jpeg',.84));
    if(!blob || blob.size>4*1024*1024)throw Error('Фото слишком большое. Попробуй сделать снимок ближе.');
    return blob;
  } finally {bitmap.close()}
}

export function createSpineStore({base,key,token,uid,active,fetcher=globalThis.fetch}){
 const images=new Map();const pending=new Map();
 const auth=async(type)=>{let access=await token();if(!active())throw Error('Аккаунт изменился.');return {apikey:key,Authorization:'Bearer '+access,...(type?{'Content-Type':type}:{})}};
 const endpoint=name=>base+'/storage/v1/object/'+name;
 async function getImage(path){
  if(!spinePathOk(path))return null;
  if(images.has(path))return images.get(path);
  if(pending.has(path))return pending.get(path);
  const p=(async()=>{
   let result=await fetcher(endpoint('authenticated/booksty-spines/'+path),{headers:await auth(),cache:'no-store',signal:AbortSignal.timeout(20000)});
   if(!result.ok)throw Error('Фото корешка недоступно.');
   if(!result.headers.get('content-type')?.startsWith('image/'))throw Error('Неизвестный формат фото корешка.');
   const blob=await result.blob();if(blob.size>4*1024*1024)throw Error('Фото слишком большое.');
   if(!active())throw Error('Аккаунт изменился.');
   const url=URL.createObjectURL(blob);images.set(path,url);return url;
  })().finally(()=>pending.delete(path));
  pending.set(path,p);return p;
 }
 async function mine(){
  const r=await fetcher(base+'/rest/v1/booksty_spine_photos?select=book_id,object_name',{headers:await auth(),cache:'no-store',signal:AbortSignal.timeout(20000)});
  if(!r.ok)throw Error('Не удалось получить фото корешков. Проверь SQL 3.1.');
  return await r.json();
 }
 async function save(bookId,file){
  if(!/^[a-f0-9-]{36}$/.test(bookId))throw Error('Сначала сохрани книгу.');
  const blob=await compressSpinePhoto(file);const path=spineObjectPath(uid,bookId,crypto.randomUUID());
  const response=await fetcher(endpoint('booksty-spines/'+path),{method:'POST',headers:{...await auth('image/jpeg'),'x-upsert':'false'},body:blob,signal:AbortSignal.timeout(45000)});
  if(!response.ok)throw Error('Не удалось загрузить фото корешка (HTTP '+response.status+').');
  const registered=await fetcher(base+'/rest/v1/rpc/booksty_spine_register',{method:'POST',headers:await auth('application/json'),body:JSON.stringify({p_book_id:bookId,p_object_name:path}),signal:AbortSignal.timeout(20000)});
  if(!registered.ok){const e=await registered.json().catch(()=>({}));throw Error('Фото загружено, но не связано с книгой: '+(e.message||registered.status));}
  if(!active())throw Error('Аккаунт изменился.');return path;
 }
 async function remove(bookId){
  const r=await fetcher(base+'/rest/v1/rpc/booksty_spine_remove',{method:'POST',headers:await auth('application/json'),body:JSON.stringify({p_book_id:bookId}),signal:AbortSignal.timeout(20000)});
  if(!r.ok)throw Error('Не удалось удалить фото корешка.');
 }
 function release(){for(const url of images.values())URL.revokeObjectURL(url);images.clear();pending.clear()}
 return {save,mine,getImage,remove,release};
}
