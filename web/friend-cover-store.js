// Read-only thumbnails of a friend's explicitly shared cover artwork.
// This never stores images in the viewer's library or exposes the owner's backups.
export const friendCoverOwnerOk = id => /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/.test(String(id||''));
export const friendCoverNameOk = name => /^[0-9a-f]{64}\.(jpg|png|webp|gif)$/.test(String(name||''));
const mimeFor = name => ({jpg:'image/jpeg',png:'image/png',webp:'image/webp',gif:'image/gif'})[name.split('.').pop()];

export function createFriendCoverStore({base,key,token,active,fetcher=globalThis.fetch}) {
 const images=new Map(),pending=new Map();
 async function getImage(friendId,name) {
  if(!friendCoverOwnerOk(friendId)||!friendCoverNameOk(name))return null;
  const path=friendId+'/'+name;
  if(images.has(path))return images.get(path);
  if(pending.has(path))return pending.get(path);
  const operation=(async()=>{
   const bearer=await token();if(!active())throw Error('Аккаунт изменился.');
   const response=await fetcher(base+'/storage/v1/object/authenticated/booksty-covers-v3/'+path,{
    headers:{apikey:key,Authorization:'Bearer '+bearer},cache:'no-store',signal:AbortSignal.timeout(60000)});
   if(!response.ok)throw Error('Обложка друга недоступна (HTTP '+response.status+').');
   const len=Number(response.headers.get('content-length')||0);
   if(len>26214400)throw Error('Обложка друга слишком большая.');
   if(!/^image\//.test(response.headers.get('content-type')||''))throw Error('Неверный формат обложки друга.');
   const bytes=new Uint8Array(await response.arrayBuffer());
   if(!bytes.length||bytes.length>26214400)throw Error('Обложка друга слишком большая.');
   const hash=Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',bytes)))
      .map(x=>x.toString(16).padStart(2,'0')).join('');
   if(hash!==name.slice(0,64))throw Error('Не удалось проверить обложку друга.');
   if(!active())throw Error('Аккаунт изменился.');
   let imageBlob=new Blob([bytes],{type:mimeFor(name)});
   // The shelf displays a thumbnail, not the original 25MB cover. Downsample
   // before keeping a blob URL so large libraries do not exhaust mobile memory.
   if(typeof createImageBitmap==='function' && typeof document!=='undefined'){
    try{
     const bitmap=await createImageBitmap(imageBlob);
     try{
      const scale=Math.min(1,420/Math.max(bitmap.width,bitmap.height));
      const canvas=document.createElement('canvas');canvas.width=Math.max(1,Math.round(bitmap.width*scale));canvas.height=Math.max(1,Math.round(bitmap.height*scale));
      const context=canvas.getContext('2d');if(context){context.drawImage(bitmap,0,0,canvas.width,canvas.height);const smaller=await new Promise(r=>canvas.toBlob(r,'image/jpeg',.78));if(smaller)imageBlob=smaller;}
     }finally{bitmap.close()}
    }catch{/* Display the original if this browser cannot create a thumbnail. */}
   }
   if(!active())throw Error('Аккаунт изменился.');
   const url=URL.createObjectURL(imageBlob);images.set(path,url);return url;
  })().finally(()=>pending.delete(path));
  pending.set(path,operation);return operation;
 }
 function release(){for(const url of images.values())URL.revokeObjectURL(url);images.clear();pending.clear()}
 return {getImage,release};
}
