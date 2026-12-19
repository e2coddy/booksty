import {cropBookPhoto} from './photo-crop.js';
// Book editor for the shared cloud library.
export function bookPayload(values){
 const clean=(x,max)=>String(x??'').trim().slice(0,max), integer=x=>{let n=Number(x||0);if(!Number.isSafeInteger(n)||n<0||n>10000000)throw Error('Некорректное количество страниц.');return n};
 let title=clean(values.title,300);if(!title)throw Error('Укажи название книги.');
 let readerPages=values.electronic&&values.reader?integer(values.readerPages):0,phonePages=values.electronic&&values.phone?integer(values.phonePages):0;
 if(values.electronic&&(!readerPages&&!phonePages||values.reader&&!readerPages||values.phone&&!phonePages))throw Error('Укажи количество страниц каждого выбранного устройства.');
 let pages=values.electronic?Math.min(...[readerPages,phonePages].filter(Boolean)):integer(values.pages);
 let rating=values.rating===''||values.rating==null?null:Number(values.rating);if(rating!==null&&(!Number.isFinite(rating)||rating<1||rating>5))throw Error('Оценка должна быть от 1 до 5.');
 if(!['want','reading','read','paused','dropped'].includes(values.status))throw Error('Некорректный статус.');
 return {action:'save',title,author:clean(values.author,300),pages,readerPages,phonePages,status:values.status,genre:clean(values.genre,200),rating,favorite:!!values.favorite,notes:clean(values.notes,6000),shelf:clean(values.shelf,200),series:clean(values.series,200),isbn:clean(values.isbn,32),quotes:clean(values.quotes,6000),review:clean(values.review,6000)};
}
export function safeCover(raw){try{let u=new URL(String(raw||'').replace(/^http:\/\//,'https://'));let host=u.hostname.toLowerCase();return u.protocol==='https:'&&!u.username&&!u.password&&(!u.port||u.port==='443')&&(host==='covers.openlibrary.org'||host==='archive.org'||host.endsWith('.archive.org')||host==='books.google.com'||host==='books.google.co.uk'||host==='books.googleusercontent.com'||host.endsWith('.googleusercontent.com'))?u.href:''}catch{return ''}}
export function canonicalIsbn(raw){let x=String(raw||'').replace(/[^0-9X]/gi,'').toUpperCase();if(/^\d{9}[\dX]$/.test(x)){if([...x].reduce((a,c,i)=>a+(c==='X'?10:Number(c))*(10-i),0)%11)return '';let p='978'+x.slice(0,9);return p+((10-[...p].reduce((a,c,i)=>a+Number(c)*(i%2?3:1),0)%10)%10)}if(/^97[89]\d{10}$/.test(x)&&[...x].reduce((a,c,i)=>a+Number(c)*(i%2?3:1),0)%10===0)return x;return ''}
export function catalogResults(open,google){let results=[],seen=new Map();function push(x){if(!x.title)return;let isbn=canonicalIsbn(x.isbn),key=isbn||x.source+'|'+x.id;let item={...x,isbn};if(seen.has(key)){let old=seen.get(key);if(!old.cover)old.cover=item.cover;if(!old.pages)old.pages=item.pages;old.source=[...new Set((old.source+' + '+item.source).split(' + '))].join(' + ');return}seen.set(key,item);results.push(item)}for(let x of google?.items||[]){let v=x.volumeInfo||{};push({id:x.id||`${v.title}|${v.authors}|${v.pageCount}`,title:v.title||'',author:(v.authors||[]).join(', '),pages:v.pageCount||0,isbn:(v.industryIdentifiers||[]).map(i=>canonicalIsbn(i.identifier)).find(Boolean)||'',source:'Google Books',cover:safeCover(v.imageLinks?.thumbnail||v.imageLinks?.smallThumbnail)})}for(let x of open?.docs||[]){let e=x.editions?.docs?.[0],coverId=e?.cover_i||x.cover_i;push({id:e?.key||x.key||`${x.title}|${x.author_name}|${x.number_of_pages_median}`,title:e?.title||x.title||'',author:(x.author_name||[]).join(', '),pages:e?.number_of_pages||0,isbn:(e?.isbn||[]).map(canonicalIsbn).find(Boolean)||'',source:'Open Library',cover:Number.isSafeInteger(coverId)&&coverId>0?'https://covers.openlibrary.org/b/id/'+coverId+'-M.jpg?default=false':''})}return results.slice(0,40)}
export function makeEditor({h,add,button,send,sendCover,book,revision,search,notify,encodeCover,existingCover,sendSpine=null,existingSpine=false}){
 let coverUrl='', localCover='', coverPending=false, coverError=false;const editorBookId=book.id||crypto.randomUUID();let lastPayload='',operationId='',coverOperationId='',bookSaved=false;const panel=h('div','editor'),fields={},label=(title,field)=>add(h('label','field'),h('span','',title),field),input=(name,title,value='',type='text')=>{let e=h('input');e.type=type;e.value=String(value??'');fields[name]=e;panel.append(label(title,e));return e},check=(name,title,value)=>{let e=h('input');e.type='checkbox';e.checked=!!value;fields[name]=e;panel.append(add(h('label','check'),e,h('span','',title)));return e};
 panel.append(h('h2','',book.id?'Редактирование книги':'Добавить книгу'),h('p','muted','Изменения сохраняются в общей облачной библиотеке.'));
 let catalog=h('input');catalog.placeholder='Название, автор или ISBN';let lang=h('select');for(let [k,v]of [['ru','Русский'],['en','Английский'],['','Все языки']]){let o=h('option','',v);o.value=k;lang.append(o)}let found=h('div','rows');let find=button('Найти в каталогах',async()=>{if(!catalog.value.trim())return;find.disabled=true;found.replaceChildren(h('p','muted','Поиск…'));try{let result=await search(catalog.value.trim(),lang.value);found.replaceChildren();if(result.warning)found.append(h('p','muted',result.warning));for(let b of result.books)found.append(add(h('div','entry'),add(h('div'),h('strong','',b.title),h('p','muted',`${b.author} · ${b.source}`)),button('Выбрать',()=>{if(coverPending||save.disabled||bookSaved)return;fields.title.value=b.title;fields.author.value=b.author;fields.isbn.value=b.isbn;fields.pages.value=b.pages;coverUrl=b.cover||'';localCover='';coverError=false;fileInput.value='';showPreview(existingCover,coverUrl?'Обложка из каталога будет загружена при сохранении.':'Обложка в каталоге отсутствует.');found.replaceChildren(h('p','muted',coverUrl?'Приложение попробует загрузить обложку в облако после сохранения.':'Метаданные заполнены.'))},'outline')));if(!result.books.length)found.append(h('p','muted','Ничего не найдено. Можно заполнить вручную.'))}catch(e){found.replaceChildren(h('p','muted',e.message))}finally{find.disabled=false}},'outline');panel.append(add(h('div','filters'),catalog,lang,find),found);
 let scanMode=h('select');for(const [id,title] of [['spine','Корешок'],['cover','Обложка / ISBN']]){const opt=h('option','',title);opt.value=id;scanMode.append(opt)}
 let cameraInput=h('input');cameraInput.type='file';cameraInput.accept='image/*';cameraInput.setAttribute('capture','environment');cameraInput.setAttribute('aria-label','Сфотографировать выбранную часть книги');
 let cameraHint=h('p','muted','После снимка появится ручная обрезка. Только выбранный фрагмент используется для распознавания.');
 cameraInput.onchange=async()=>{
  const file=cameraInput.files?.[0];if(!file)return;
  try{
   const cropped=await cropBookPhoto(file,{mode:scanMode.value});
   if(!cropped){cameraHint.textContent='Снимок не выбран.';return}
   if(scanMode.value==='spine' && sendSpine){
     // A spine scanned for recognition must also be kept for the actual shelf.
     // Previously the confirmed crop was discarded after OCR.
     spineFile=cropped;
     spineError='';
     spineStatus.textContent='Обрезанный корешок готов и будет загружен при сохранении книги.';
   }
   cameraHint.textContent='Распознаём выбранный фрагмент…';
   const bitmap=await createImageBitmap(cropped);
   let suggestion='';try{
    if('BarcodeDetector' in window){const detector=new BarcodeDetector({formats:['ean_13','ean_8','code_128']});const codes=await detector.detect(bitmap);suggestion=codes.map(x=>x.rawValue||'').find(x=>/^(97[89])?\d{10}$/.test(x))||''}
    if(!suggestion&&'TextDetector' in window){const blocks=await new TextDetector().detect(bitmap);suggestion=blocks.map(x=>x.rawValue||'').filter(x=>x.length>3).slice(0,2).join(' ').slice(0,150)}
   }finally{bitmap.close()}
   if(suggestion){catalog.value=suggestion;cameraHint.textContent='Распознано: '+suggestion+'. Нажми «Найти в каталогах».';find.click()}
   else cameraHint.textContent='Снимок обрезан, но этот браузер не смог распознать текст. Введи название вручную или используй Android-сканер.';
  }catch(e){cameraHint.textContent='Не удалось обработать фото: '+(e.message||'ошибка')}
  finally{cameraInput.value=''}
 };
 panel.append(label('Что сканировать',scanMode),label('Сфотографировать или выбрать фото',cameraInput),cameraHint);

 let coverPanel=h('div','panel'),fileInput=h('input'),preview=h('img','editor-cover-preview'),coverInfo=h('p','muted');fileInput.type='file';fileInput.accept='image/jpeg,image/png,image/webp';fileInput.setAttribute('aria-label','Выбрать обложку книги');preview.alt='Предпросмотр обложки';function showPreview(src,text){preview.hidden=!src;if(src)preview.src=src;else preview.removeAttribute('src');coverInfo.textContent=text}showPreview(existingCover,existingCover?'Текущая обложка':'Можно выбрать изображение с устройства (JPG, PNG, WebP, до 15 МБ).');fileInput.onchange=async()=>{if(!fileInput.files[0])return;coverPending=true;coverError=false;localCover='';coverInfo.textContent='Подготовка изображения…';fileInput.disabled=true;save.disabled=true;find.disabled=true;try{localCover=await encodeCover(fileInput.files[0]);coverUrl='';showPreview('data:image/jpeg;base64,'+localCover,'Новая обложка будет сохранена вместе с книгой.')}catch(e){coverError=true;fileInput.value='';showPreview(existingCover,e.message||'Не удалось открыть изображение. Выбери другой файл или отмени выбор.')}finally{coverPending=false;fileInput.disabled=false;save.disabled=false;find.disabled=false}};let cancelCover=button('Отменить выбор',()=>{if(coverPending||save.disabled||bookSaved)return;localCover='';coverUrl='';coverError=false;fileInput.value='';showPreview(existingCover,existingCover?'Текущая обложка':'Обложка не выбрана. Можно сохранить книгу без неё.')},'outline');coverPanel.append(h('h3','','Обложка книги'),preview,fileInput,coverInfo,cancelCover);panel.append(coverPanel);
 // A separate photograph for the physical shelf. It never replaces the front cover.
 let spineFile=null,spinePending=false,spineError='';
 const spineBox=h('div','panel'),spineInput=h('input'),spineStatus=h('p','muted');
 spineInput.type='file';spineInput.accept='image/*';spineInput.setAttribute('capture','environment');
 spineInput.setAttribute('aria-label','Сфотографировать корешок книги');
 spineStatus.textContent=existingSpine?'Реальный корешок уже сохранён. Можно заменить снимок.':'Поставь книгу корешком к камере по центру кадра. Фото будет храниться отдельно от обложки.';
 spineInput.onchange=async()=>{
  const f=spineInput.files?.[0];if(!f)return;
  try{
   const cropped=await cropBookPhoto(f,{mode:'spine'});
   if(cropped){spineFile=cropped;spineError='';spineStatus.textContent='Обрезанный корешок готов. Нажми «Сохранить книгу», чтобы добавить его на полку.'}
   else{spineStatus.textContent='Обрезка отменена; прежнее фото сохранено.'}
  }catch(e){spineStatus.textContent='Не удалось подрезать фото: '+(e.message||'ошибка')}
  finally{spineInput.value=''}
 };
 spineBox.append(h('h3','','Реальный корешок на полке'),spineInput,spineStatus);
 if(sendSpine)panel.append(spineBox);

 input('title','Название',book.title);input('author','Автор',book.author);input('isbn','ISBN',book.isbn);let electronic=check('electronic','Читаю в электронном формате',book.readerPages>0||book.phonePages>0||book.paperPages>0);let paper=input('pages','Всего бумажных страниц',book.pages||0,'number');let reader=check('reader','Ридер',book.readerPages>0),r=input('readerPages','Всего страниц на ридере',book.readerPages||0,'number');let phone=check('phone','Телефон',book.phonePages>0||book.paperPages>0),p=input('phonePages','Всего страниц на телефоне',book.phonePages||book.pages||0,'number');function formats(){paper.parentElement.hidden=electronic.checked;reader.parentElement.hidden=phone.parentElement.hidden=!electronic.checked;r.parentElement.hidden=!electronic.checked||!reader.checked;p.parentElement.hidden=!electronic.checked||!phone.checked}for(let e of [electronic,reader,phone])e.onchange=formats;formats();let status=h('select');for(let [k,v]of [['want','Хочу прочитать'],['reading','Читаю'],['read','Прочитано'],['paused','Отложено'],['dropped','Брошено']]){let o=h('option','',v);o.value=k;status.append(o)}status.value=book.status||'want';fields.status=status;panel.append(label('Статус',status));for(let [k,v]of [['genre','Жанр'],['series','Цикл'],['rating','Оценка от 1 до 5']])input(k,v,book[k]??'',k==='rating'?'number':'text');check('favorite','В избранное',book.favorite);for(let [k,v]of [['notes','Заметки'],['quotes','Цитаты'],['review','Отзыв']]){let e=h('textarea');e.value=book[k]||'';fields[k]=e;panel.append(label(v,e))}let feedback=h('p','muted');feedback.setAttribute('role','status');feedback.setAttribute('aria-live','polite');
 let save=button('Сохранить книгу',async()=>{if(coverPending||coverError){feedback.textContent='Заверши выбор обложки или отмени его.';return}save.disabled=true;fileInput.disabled=true;find.disabled=true;save.textContent='Сохранение…';feedback.textContent='Сохраняем книгу в облаке…';try{
 if(!bookSaved){let values=Object.fromEntries(Object.entries(fields).map(([k,e])=>[k,e.type==='checkbox'?e.checked:e.value]));const payload=bookPayload({...values,shelf:book.shelf||''});const signature=JSON.stringify(payload);if(signature!==lastPayload){operationId=crypto.randomUUID();lastPayload=signature}await send(editorBookId,book.updatedAt||0,{...payload,operationId},revision);bookSaved=true;for(let field of Object.values(fields))field.disabled=true;}
 if(spineFile&&sendSpine){feedback.textContent='Книга сохранена. Загружаем фото корешка…';save.textContent='Загрузка корешка…';
   try{await sendSpine(editorBookId,spineFile);spineFile=null;spineInput.value='';spineStatus.textContent='Реальный корешок сохранён.'}
   catch(e){spineError=e.message||'Ошибка загрузки';feedback.textContent='Книга сохранена, но фото корешка нет: '+spineError+'. Повтори загрузку в этом окне.';return}}
 if(localCover||coverUrl){feedback.textContent='Книга сохранена. Загружаем обложку…';save.textContent='Загрузка обложки…';if(!coverOperationId)coverOperationId=crypto.randomUUID();try{await sendCover(editorBookId,{...(localCover?{cover:localCover}:{coverUrl}),operationId:coverOperationId});localCover='';coverUrl='';coverOperationId=''}catch(e){feedback.textContent='Книга сохранена. Обложка не загружена: '+e.message+' Можно повторить загрузку или закрыть окно.';return}}
 notify('Книга сохранена.');panel.closest('dialog').close()
 }catch(e){feedback.textContent=e.message||'Не удалось сохранить книгу. Повтори попытку.'}finally{save.disabled=false;fileInput.disabled=bookSaved;find.disabled=bookSaved;save.textContent=bookSaved?(spineFile?'Повторить загрузку корешка':(localCover||coverUrl?'Повторить загрузку обложки':'Закрыть')):'Сохранить книгу'}});panel.append(feedback,save);return panel;
}
