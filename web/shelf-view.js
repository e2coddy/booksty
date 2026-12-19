import {normalizeShelves,moveBook,addShelf,renameShelf,deleteShelf} from './shelves.js?v=301';
import {edgeAutoScrollDelta} from './shelf-auto-scroll.js?v=314';
/** A small DOM component with touch/mouse drag, native keyboard reorder, and shelf management. */
export function createShelfView({books,source,save,open,h,button,makeCover,notify,visibleIds=null,editable=true,spinePath=()=>null,loadSpine=null}) {
  let layout=normalizeShelves(source,books);
  const wrap=h('div','bookcase'),byId=new Map(books.map(b=>[b.id,b]));
  const captions=h('p','muted','Удерживай корешок и перетащи книгу на нужную полку. Поднеси к краю экрана, чтобы прокрутить полки; к краю ряда — для прокрутки книг. Клавиши со стрелками тоже работают.');
  wrap.append(captions);
  const controls=h('div','shelf-tools');
  const addButton=button('+ Новая полка',()=>{
    const name=prompt('Название новой полки:','Моя новая полка');
    if(name===null)return;
    const next=addShelf(layout,name,'s'+crypto.randomUUID().replaceAll('-','').slice(0,20));
    if(!next)return notify('Такое название уже существует или введено некорректно.');
    commit(next);
  },'outline');
  if(editable)controls.append(addButton);
  wrap.append(controls);
  const board=h('div','bookcase-board');wrap.append(board);
  let dragging=null;
  function commit(next){if(!next)return;layout=next;save(next);draw()}
  function setTarget(target){board.querySelectorAll('.shelf-line.is-target').forEach(x=>x.classList.remove('is-target'));target?.classList.add('is-target')}
  // The page scrolls normally, but book spines have touch-action:none during drag.
  // Find the *nearest* scrolling viewport (window, or a future embedded panel).
  function verticalScrollHost(){
    for(let el=board.parentElement;el && el!==document.body && el!==document.documentElement;el=el.parentElement){
      const overflow=getComputedStyle(el).overflowY;
      if(/^(auto|scroll|overlay)$/.test(overflow)&&el.scrollHeight>el.clientHeight+1)return el;
    }
    return document.scrollingElement||document.documentElement;
  }
  function shelfAt(x,y){
    const line=document.elementFromPoint(x,y)?.closest('.shelf-line');
    return line&&board.contains(line)?line:null;
  }
  function bookSpine(b,shelfId,index){
    const spine=h('button','book-spine');spine.type='button';spine.title=b.title+' — '+(b.author||'автор не указан');spine.setAttribute('aria-label',`Книга ${b.title}. Перетащить или нажать для просмотра.`);
    spine.dataset.bookId=b.id;
    const height=128+(hash(b.id)%35),width=26+(hash(b.id+'x')%22);
    spine.style.height=height+'px';spine.style.width=width+'px';spine.style.setProperty('--book-color',colors[hash(b.id)%colors.length]);
    const front=makeCover(b);
    // Open Library publishes covers, not spine art. Use an ISBN cover as a visual texture
    // when the book has no locally saved cover. A missing image falls back to printed text.
    if(!b.coverObject&&!b.coverFile&&b.isbn){
      const isbn=String(b.isbn).replace(/[\s-]/g,'');
      if(/^(?:[0-9]{13}|[0-9]{9}[0-9Xx])$/.test(isbn)){
        const img=h('img');img.alt='';img.loading='lazy';img.src='https://covers.openlibrary.org/b/isbn/'+isbn+'-M.jpg?default=false';
        img.onerror=()=>img.remove();front.prepend(img);
      }
    }
    spine.append(front);
    // Real scanned spines override the synthesized front-cover texture.
    const path=spinePath(b);
    if(path&&loadSpine){Promise.resolve().then(()=>loadSpine(path)).then(url=>{
      if(!url||!spine.isConnected)return;
      const image=h('img','spine-photo');image.alt='';image.loading='lazy';
      image.onload=()=>{
        if(!spine.isConnected)return;
        // The bookshelf uses the photo's actual crop ratio, not a random
        // decorative book width. Never crop an already confirmed crop.
        const fitted=photoSpineSize(image.naturalWidth,image.naturalHeight,height);
        if(fitted){
          // Match *both* outer dimensions to the approved crop aspect ratio.
          // With a border-box 1px frame, object-fit:contain left a visible
          // color strip above the photo. The photo version has no border.
          spine.style.width=fitted.width+'px';
          spine.style.height=fitted.height+'px';
        }
        spine.classList.add('has-spine-photo');
      };
      image.onerror=()=>image.remove();
      image.src=url;spine.append(image);
    }).catch(()=>{/* Fallback cover remains readable without image access. */})}
    spine.append(h('span','spine-shade'),h('span','spine-title',b.title),h('span','spine-author',b.author||''));
    let pressed=null,longPress=null,ignoreClick=false;
    let scrollFrame=0,lastFrame=0,scrollHost=null;
    function stopEdgeScroll(){
      if(scrollFrame)cancelAnimationFrame(scrollFrame);
      scrollFrame=0;lastFrame=0;scrollHost=null;
    }
    function resetDrag(){
      clearTimeout(longPress);longPress=null;
      stopEdgeScroll();
      pressed?.ghost?.remove();
      spine.classList.remove('is-dragging');
      setTarget(null);
      pressed=null;
    }
    function edgeScrollFrame(now){
      scrollFrame=0;
      if(!pressed?.active)return;
      const dt=lastFrame?Math.max(1,Math.min(50,now-lastFrame)):16;
      lastFrame=now;
      const x=pressed.xNow,y=pressed.yNow;
      const rect=board.getBoundingClientRect();
      // Avoid scrolling while the pointer is over unrelated controls to the side.
      if(x>=rect.left-36 && x<=rect.right+36){
        const host=scrollHost||(scrollHost=verticalScrollHost());
        const isWindow=host===document.scrollingElement||host===document.documentElement||host===document.body;
        const view=isWindow?{top:0,bottom:window.innerHeight}:host.getBoundingClientRect();
        const dy=edgeAutoScrollDelta(y,view.top,view.bottom,dt);
        if(dy){
          if(isWindow)window.scrollBy(0,dy);
          else host.scrollTop+=dy;
        }
      }
      // A shelf can also be wider than a phone screen. Scroll its row horizontally.
      const line=shelfAt(x,y);
      if(line&&line.scrollWidth>line.clientWidth+1){
        const r=line.getBoundingClientRect();
        const dx=edgeAutoScrollDelta(x,r.left,r.right,dt,55,780);
        if(dx)line.scrollLeft+=dx;
      }
      setTarget(line);
      scrollFrame=requestAnimationFrame(edgeScrollFrame);
    }
    function begin(event){
      if(!editable||event.button!==0)return;
      pressed={pointerId:event.pointerId,x:event.clientX,y:event.clientY,xNow:event.clientX,yNow:event.clientY,active:false};
      try{spine.setPointerCapture(event.pointerId)}catch{}
      if(event.pointerType==='touch'||event.pointerType==='pen')longPress=setTimeout(()=>activate(event),240);
    }
    function activate(event){
      if(!pressed||pressed.active)return;
      pressed.active=true;
      const ghost=spine.cloneNode(true);ghost.classList.add('spine-ghost');ghost.querySelectorAll('img').forEach(i=>i.loading='eager');
      ghost.style.left=pressed.xNow+'px';ghost.style.top=pressed.yNow+'px';document.body.append(ghost);pressed.ghost=ghost;
      spine.classList.add('is-dragging');
      scrollFrame=requestAnimationFrame(edgeScrollFrame);
    }
    function move(event){
      if(!pressed||event.pointerId!==pressed.pointerId)return;
      pressed.xNow=event.clientX;pressed.yNow=event.clientY;
      const dx=event.clientX-pressed.x,dy=event.clientY-pressed.y;
      if(event.pointerType==='mouse'&&!pressed.active&&Math.hypot(dx,dy)>7)activate(event);
      if(pressed.active){
        event.preventDefault();
        pressed.ghost.style.left=event.clientX+'px';pressed.ghost.style.top=event.clientY+'px';
        setTarget(shelfAt(event.clientX,event.clientY));
      } else if(Math.hypot(dx,dy)>12 && longPress){clearTimeout(longPress);longPress=null}
    }
    function finish(event){
      if(!pressed||event.pointerId!==pressed.pointerId)return;
      const active=pressed.active;
      const dest=active?shelfAt(event.clientX,event.clientY):null;
      let before=null, shelfId=null;
      if(dest){
        shelfId=dest.dataset.shelfId;
        const spines=[...dest.querySelectorAll('.book-spine:not(.is-dragging)')];
        for(const s of spines){
          const r=s.getBoundingClientRect();
          if(event.clientX<r.left+r.width/2){before=s.dataset.bookId;break}
        }
      }
      resetDrag(); // stop scrolling before the board is redrawn
      if(active){
        ignoreClick=true;
        if(shelfId)commit(moveBook(layout,b.id,shelfId,before));
      }else open(b);
    }
    spine.onpointerdown=begin;spine.onpointermove=move;spine.onpointerup=finish;
    spine.onpointercancel=resetDrag;
    spine.onlostpointercapture=()=>{if(pressed)resetDrag()};
    spine.onclick=event=>{event.preventDefault();if(ignoreClick){ignoreClick=false;return}if(event.detail===0)open(b)};
    spine.onkeydown=event=>{
      if(!editable)return;
      const shelfPos=layout.shelves.findIndex(s=>s.id===shelfId);
      let destId=shelfId,before=null;
      if(event.key==='ArrowLeft'||event.key==='ArrowRight'){
        const ids=layout.shelves[shelfPos].books, p=ids.indexOf(b.id), next=p+(event.key==='ArrowLeft'?-1:1);
        if(next<0||next>=ids.length)return;
        if(event.key==='ArrowLeft')before=ids[next];else before=ids[next+1]||null;
      }else if(event.key==='ArrowUp'||event.key==='ArrowDown'){
        const s=layout.shelves[shelfPos+(event.key==='ArrowUp'?-1:1)];if(!s)return;destId=s.id;
      }else return;
      event.preventDefault();commit(moveBook(layout,b.id,destId,before));
      board.querySelector(`[data-book-id="${CSS.escape(b.id)}"]`)?.focus();
    };
    return spine;
  }
  function draw(){board.replaceChildren();for(const shelf of layout.shelves){
    const section=h('section','bookcase-shelf');
    const titleRow=h('div','shelf-heading');titleRow.append(h('h3','',shelf.name));
    if(editable){titleRow.append(button('Переименовать',()=>{let name=prompt('Новое название полки:',shelf.name);if(name!==null){let updated=renameShelf(layout,shelf.id,name);if(updated)commit(updated);else notify('Название пустое или уже занято.')}},'outline'));
      if(layout.shelves.length>1)titleRow.append(button('Удалить',()=>{if(confirm('Удалить полку «'+shelf.name+'»? Книги останутся в библиотеке и перейдут на основную полку.'))commit(deleteShelf(layout,shelf.id))},'outline'));
    }
    section.append(titleRow);
    const line=h('div','shelf-line');line.dataset.shelfId=shelf.id;line.setAttribute('aria-label','Полка '+shelf.name);
    const existing=shelf.books.filter(id=>!visibleIds||visibleIds.has(id)).map(id=>byId.get(id)).filter(Boolean);
    if(existing.length===0)line.append(h('span','shelf-empty','Перетащи сюда книгу'));
    else for(let i=0;i<existing.length;i++)line.append(bookSpine(existing[i],shelf.id,i));
    section.append(line,h('div','shelf-wood'));board.append(section);
  }}
  draw();return wrap;
}
const colors=['#394263','#753b58','#4a615b','#2d4267','#7f5041','#35424b','#775b87','#485479','#72534b','#386879'];
function hash(s){let h=2166136261;for(const c of String(s)){h=Math.imul(h^c.charCodeAt(0),16777619)>>>0}return h>>>0}

/** The fitted photo never loses content; clamp only the outer spine's width. */
export function photoSpineWidth(pixelWidth,pixelHeight,displayHeight,minWidth=16,maxWidth=80){
  if(![pixelWidth,pixelHeight,displayHeight,minWidth,maxWidth].every(Number.isFinite)
    ||pixelWidth<=0||pixelHeight<=0||displayHeight<=0||minWidth<=0||maxWidth<minWidth)return null;
  return Math.round(Math.max(minWidth,Math.min(maxWidth,displayHeight*pixelWidth/pixelHeight)));
}

/** Keep the confirmed crop uncut, including very wide or very narrow scans.
 * Wider scans are scaled down in both directions to fit the shelf.
 * Returns CSS pixel dimensions; the real photo has a borderless box. */
export function photoSpineSize(pixelWidth,pixelHeight,preferredHeight,maxWidth=80){
  if(![pixelWidth,pixelHeight,preferredHeight,maxWidth].every(Number.isFinite)
    ||pixelWidth<=0||pixelHeight<=0||preferredHeight<=0||maxWidth<=0)return null;
  const ratio=pixelWidth/pixelHeight;
  const scale=Math.min(1,maxWidth/(preferredHeight*ratio));
  return {width:+(preferredHeight*ratio*scale).toFixed(3),height:+(preferredHeight*scale).toFixed(3)};
}
