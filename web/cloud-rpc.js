// Booksty web mutation transport. No Edge Function for library commands.
const MAX=262144;
const extFor={'image/jpeg':'jpg','image/png':'png','image/webp':'webp','image/gif':'gif'};
const errorText={AUTH_REQUIRED:'Войди в аккаунт заново.',LIVE_REVISION_CONFLICT:'Библиотека изменилась на другом устройстве. Обнови данные.',BOOK_CONFLICT:'Книга изменилась на другом устройстве. Открой её заново.',POSITION_CONFLICT:'Позиция чтения изменилась. Проверь актуальный прогресс.',PET_CONFLICT:'Питомец изменился. Открой его заново.',INVALID_ACTION:'Некорректные данные операции.',INVALID_BOOK:'Некорректные данные книги.',INVALID_FORMAT:'Проверь количество страниц выбранных устройств.',COVER_NOT_UPLOADED:'Обложка не найдена в хранилище.',INVALID_COVER_REFERENCE:'Некорректная ссылка на обложку.',LEGACY_MIGRATION_REQUIRED:'Открой Android 2.1 и дождись переноса библиотеки.',LEGACY_BACKUP_USE_ANDROID:'Старую ZIP-копию можно восстановить на Android.',LIBRARY_NOT_EMPTY:'Восстановление возможно только в пустую библиотеку.',LIBRARY_NOT_INITIALIZED:'Сначала синхронизируй библиотеку с телефона.',METADATA_TOO_LARGE:'Превышен защитный предел метаданных.',ACCESSORY_LOCKED:'Аксессуар пока недоступен.',EGG_LOCKED:'Яйцо пока недоступно.',BACKUP_NOT_FOUND:'Резервная копия не найдена.'};
function rpcError(result,status){let code=result?.message||result?.error||String(status);let e=Error(errorText[code]||(['PGRST202','42883'].includes(result?.code)?'Не установлено SQL-обновление 2.1.3.':`Ошибка сохранения (${status}): ${code}`));e.http=status;e.code=code;return e}
function uncertain(e){return e?.name==='TimeoutError'||e?.name==='AbortError'||e instanceof TypeError||e?.http>=500;}
function coverType(bytes){if(bytes.length<12||bytes.length>MAX)return null;if(bytes[0]===255&&bytes[1]===216&&bytes[2]===255&&bytes.at(-2)===255&&bytes.at(-1)===217)return 'image/jpeg';if(bytes[0]===137&&bytes[1]===80&&bytes[2]===78&&bytes[3]===71)return 'image/png';const d=new TextDecoder();if(d.decode(bytes.subarray(0,4))==='RIFF'&&d.decode(bytes.subarray(8,12))==='WEBP')return 'image/webp';if(d.decode(bytes.subarray(0,3))==='GIF')return 'image/gif';return null}
export function createCloudRpc({base,key,token,uid,active,fetcher=globalThis.fetch}){
 const headers=async(extra={})=>{const access=await token();if(!active())throw Error('Аккаунт изменился.');return {apikey:key,Authorization:'Bearer '+access,...extra}};
 const call=async(name,args)=>{const r=await fetcher(base+'/rest/v1/rpc/'+name,{method:'POST',headers:await headers({'Content-Type':'application/json'}),body:JSON.stringify(args),cache:'no-store',signal:AbortSignal.timeout(30000)});const result=await r.json().catch(()=>null);if(!active())throw Error('Аккаунт изменился.');if(!r.ok)throw rpcError(result,r.status);return result};
 async function uploadCover(payload){let bytes;
  if(typeof payload.cover==='string'&&payload.cover.length<=349600){try{bytes=Uint8Array.from(atob(payload.cover),x=>x.charCodeAt(0))}catch{throw Error('Некорректная обложка.')}}
  else if(typeof payload.coverUrl==='string'){let r=await fetcher(base+'/functions/v1/booksty-cloud',{method:'POST',headers:await headers({'Content-Type':'application/json'}),body:JSON.stringify({kind:'catalog_cover',url:payload.coverUrl}),signal:AbortSignal.timeout(40000),cache:'no-store'});if(!r.ok)throw Error('Не удалось получить обложку из каталога. Можно загрузить её файлом.');if(!extFor[r.headers.get('content-type')?.split(';')[0]])throw Error('Сервер не вернул изображение.');bytes=new Uint8Array(await r.arrayBuffer());}
  else throw Error('Выбери обложку.');
  const type=coverType(bytes);if(!type)throw Error('Некорректная или слишком большая обложка.');const digest=Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',bytes))).map(x=>x.toString(16).padStart(2,'0')).join('');const name=digest+'.'+extFor[type];
  const missing=await call('booksty_v3_missing_covers',{p_objects:[name]});if(!Array.isArray(missing))throw Error('Не удалось проверить хранилище.');if(missing.includes(name)){
   const path='booksty-covers-v3/'+uid+'/'+name;const r=await fetcher(base+'/storage/v1/object/'+path,{method:'POST',headers:await headers({'Content-Type':type,'x-upsert':'false'}),body:bytes,signal:AbortSignal.timeout(45000)});if(!r.ok){const again=await call('booksty_v3_missing_covers',{p_objects:[name]});if(!Array.isArray(again)||again.includes(name))throw Error('Не удалось загрузить обложку.');}
  }
  if(!active())throw Error('Аккаунт изменился.');return name;
 }
 return async function submit(cmd){
  const receipt=async()=>{try{let r=await call('booksty_web_receipt',{p_id:cmd.id});return r?.id===cmd.id?r:null}catch{return null}};
  // Check before re-uploading a cover. Same operation ID is retained by editor on retry.
  const prior=await receipt();if(prior)return prior;
  let payload={...cmd.payload};delete payload.operationId;
  if(cmd.kind==='action'&&payload.action==='cover'){payload={action:'cover',coverObject:await uploadCover(payload)}}
  const args={p_id:cmd.id,p_kind:cmd.kind,p_book_id:cmd.bookId,p_version:cmd.version,p_revision:cmd.revision,p_payload:payload};
  try{const r=await call('booksty_web_command',args);if(r?.id!==cmd.id||!Number.isSafeInteger(Number(r.revision)))throw Error('Сервер не подтвердил операцию. Обнови список книг.');return r}
  catch(e){if(!active())throw Error('Аккаунт изменился.');if(!uncertain(e))throw e;const applied=await receipt();if(applied)return applied;throw Error('Ответ не получен. Проверь список книг. Повтор в этом же окне использует тот же идентификатор операции.');}
 };
}
