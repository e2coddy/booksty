// Booksty 3.1.1 — manual crop on device. The original photograph stays local.
// A crop is always confirmed BEFORE OCR or upload, so background/hands are excluded.
export const defaultCrop = mode => mode === 'spine'
  ? {left:.39,top:.075,right:.61,bottom:.925}
  : {left:.075,top:.085,right:.925,bottom:.915};

export function moveCrop(rect,handle,dx,dy){
  const c={...rect};
  if(handle==='move'){
    const x=Math.max(-c.left,Math.min(1-c.right,dx)),y=Math.max(-c.top,Math.min(1-c.bottom,dy));
    return {left:c.left+x,right:c.right+x,top:c.top+y,bottom:c.bottom+y};
  }
  if(handle.includes('left'))c.left=Math.max(0,Math.min(c.right-.045,c.left+dx));
  if(handle.includes('right'))c.right=Math.max(c.left+.045,Math.min(1,c.right+dx));
  if(handle.includes('top'))c.top=Math.max(0,Math.min(c.bottom-.10,c.top+dy));
  if(handle.includes('bottom'))c.bottom=Math.max(c.top+.10,Math.min(1,c.bottom+dy));
  return c;
}

function findHandle(c,x,y,tx,ty){
  const L=Math.abs(x-c.left)<tx,R=Math.abs(x-c.right)<tx,T=Math.abs(y-c.top)<ty,B=Math.abs(y-c.bottom)<ty;
  if(L&&T)return 'top-left';if(R&&T)return 'top-right';if(L&&B)return 'bottom-left';if(R&&B)return 'bottom-right';
  if(L&&y>=c.top&&y<=c.bottom)return 'left';if(R&&y>=c.top&&y<=c.bottom)return 'right';
  if(T&&x>=c.left&&x<=c.right)return 'top';if(B&&x>=c.left&&x<=c.right)return 'bottom';
  return 'move';
}

function canvasBlob(canvas,quality=.93){return new Promise((resolve,reject)=>canvas.toBlob(blob=>blob?resolve(blob):reject(Error('Не удалось сохранить обрезку')),'image/jpeg',quality))}

/** A crop dialog works for camera captures and gallery images in Chromium/mobile browsers. */
export async function cropBookPhoto(file,{mode='spine'}={}){
  if(!file || !/^image\//.test(file.type) || file.size>15*1024*1024)throw Error('Выбери фото до 15 МБ.');
  let image=await createImageBitmap(file),selection=defaultCrop(mode),closed=false,drag=null,working=false;
  const dialog=document.createElement('dialog');dialog.className='book-photo-crop-dialog';
  const heading=document.createElement('h2');heading.textContent=mode==='spine'?'Обрезать корешок':'Обрезать обложку';
  const info=document.createElement('p');info.className='muted';info.textContent='Потяни рамку или золотистые маркеры. Оставь только книгу — без руки и окружения.';
  const frame=document.createElement('div');frame.className='book-photo-crop-frame';
  const canvas=document.createElement('canvas');canvas.className='book-photo-crop-canvas';canvas.setAttribute('aria-label','Перемещение границ обрезки фотографии');frame.append(canvas);
  const controls=document.createElement('div');controls.className='book-photo-crop-controls';
  const makeButton=(title)=>{const b=document.createElement('button');b.type='button';b.textContent=title;return b};
  const cancel=makeButton('Отмена'),rotate=makeButton('Повернуть ↻'),save=makeButton('Обрезать и продолжить');
  controls.append(cancel,rotate,save);dialog.append(heading,info,frame,controls);document.body.append(dialog);
  let resolver;
  const resultPromise=new Promise(resolve=>resolver=resolve);
  function close(result){if(closed)return;closed=true;window.removeEventListener('resize',draw);dialog.close();dialog.remove();image.close();resolver(result)}
  function draw(){
    if(closed)return;
    const w=Math.min(650, Math.max(220,frame.clientWidth-4)),h=Math.min(620,Math.max(180,window.innerHeight*.62));
    const scale=Math.min(w/image.width,h/image.height),cw=Math.round(image.width*scale),ch=Math.round(image.height*scale);
    canvas.width=cw;canvas.height=ch;canvas.style.width=cw+'px';canvas.style.height=ch+'px';
    const ctx=canvas.getContext('2d');ctx.drawImage(image,0,0,cw,ch);
    const l=selection.left*cw,r=selection.right*cw,t=selection.top*ch,b=selection.bottom*ch;
    ctx.fillStyle='rgba(0,0,0,.62)';ctx.fillRect(0,0,cw,t);ctx.fillRect(0,b,cw,ch-b);ctx.fillRect(0,t,l,b-t);ctx.fillRect(r,t,cw-r,b-t);
    ctx.strokeStyle='#fff';ctx.lineWidth=2;ctx.strokeRect(l,t,r-l,b-t);
    ctx.fillStyle='#ffde9a';for(const x of [l,(l+r)/2,r])for(const y of [t,(t+b)/2,b]){
      if(x===(l+r)/2&&y===(t+b)/2)continue;ctx.beginPath();ctx.arc(x,y,5,0,Math.PI*2);ctx.fill();
    }
  }
  const point=e=>{const r=canvas.getBoundingClientRect();return {x:(e.clientX-r.left)/r.width,y:(e.clientY-r.top)/r.height}};
  canvas.addEventListener('pointerdown',e=>{if(working)return;const p=point(e);const r=canvas.getBoundingClientRect();drag={handle:findHandle(selection,p.x,p.y,25/r.width,25/r.height),x:p.x,y:p.y};canvas.setPointerCapture(e.pointerId)});
  canvas.addEventListener('pointermove',e=>{if(!drag)return;const p=point(e);selection=moveCrop(selection,drag.handle,p.x-drag.x,p.y-drag.y);drag.x=p.x;drag.y=p.y;draw()});
  canvas.addEventListener('pointerup',()=>{drag=null});canvas.addEventListener('pointercancel',()=>{drag=null});
  cancel.addEventListener('click',()=>{if(!working)close(null)});
  dialog.addEventListener('cancel',e=>{e.preventDefault();if(!working)close(null)});
  rotate.addEventListener('click',async()=>{if(working)return;working=true;rotate.disabled=true;save.disabled=true;try{
    const buffer=document.createElement('canvas');buffer.width=image.height;buffer.height=image.width;
    const ctx=buffer.getContext('2d');if(!ctx)throw Error('Недоступен canvas');ctx.translate(buffer.width,0);ctx.rotate(Math.PI/2);ctx.drawImage(image,0,0);
    const next=await createImageBitmap(buffer);image.close();image=next;selection=defaultCrop(mode);draw();
  }catch(e){info.textContent=e.message||'Не удалось повернуть фото'}finally{working=false;rotate.disabled=false;save.disabled=false}});
  save.addEventListener('click',async()=>{if(working)return;working=true;save.disabled=true;rotate.disabled=true;info.textContent='Подготавливаем выбранный фрагмент…';try{
    const sx=Math.max(0,Math.round(selection.left*image.width)),sy=Math.max(0,Math.round(selection.top*image.height));
    const sw=Math.min(image.width-sx,Math.max(1,Math.round((selection.right-selection.left)*image.width))),sh=Math.min(image.height-sy,Math.max(1,Math.round((selection.bottom-selection.top)*image.height)));
    const scale=Math.min(1,2200/Math.max(sw,sh));const out=document.createElement('canvas');out.width=Math.max(1,Math.round(sw*scale));out.height=Math.max(1,Math.round(sh*scale));
    const ctx=out.getContext('2d');if(!ctx)throw Error('Недоступен canvas');ctx.drawImage(image,sx,sy,sw,sh,0,0,out.width,out.height);
    const blob=await canvasBlob(out);if(blob.size>4*1024*1024)throw Error('Снимок слишком большой. Попробуй более узкую обрезку.');
    close(new File([blob], 'booksty-cropped.jpg', {type:'image/jpeg'}));
  }catch(e){info.textContent='Ошибка обрезки: '+(e.message||'не удалось сохранить');working=false;save.disabled=false;rotate.disabled=false}});
  dialog.showModal();window.addEventListener('resize',draw);draw();
  return resultPromise;
}
