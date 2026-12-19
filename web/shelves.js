// Booksty 3.0.1: bookshelf layout is a separate, account-scoped preference.
// Never alter a book's reading progress, status, or legacy metadata when moving it.
export const MAIN_SHELF = 'main';
const cleanName = name => String(name || '').trim().slice(0, 64);
const shelfIdForLegacy = name => 'legacy-' + [...name].reduce((h,ch)=>Math.imul(h ^ ch.codePointAt(0),16777619)>>>0,2166136261).toString(36);
export function initialShelves(books=[]) {
  const layout = {version:1,shelves:[{id:MAIN_SHELF,name:'Моя полка',books:[]}]};
  for(const book of books) {
    const name=cleanName(book.shelf);
    let target=layout.shelves[0];
    if(name && name!=='Моя полка') {
      target=layout.shelves.find(s=>s.name===name);
      if(!target) {target={id:shelfIdForLegacy(name),name,books:[]};layout.shelves.push(target);}
    }
    if(typeof book.id==='string' && !target.books.includes(book.id)) target.books.push(book.id);
  }
  return layout;
}
export function normalizeShelves(source, books=[]) {
  const validIds=new Set(books.map(b=>b.id));
  const raw=source?.shelves;
  if(!Array.isArray(raw)||!raw.length) return initialShelves(books);
  const seen=new Set(), shelfIds=new Set(), shelves=[];
  for(const s of raw.slice(0,40)) {
    if(!s || typeof s!=='object')continue;
    const id=String(s.id||'').trim(),name=cleanName(s.name);
    if(!/^[a-zA-Z0-9_-]{1,48}$/.test(id)||shelfIds.has(id)||!name||!Array.isArray(s.books))continue;
    shelfIds.add(id);
    const ids=[];
    for(const bookId of s.books){if(typeof bookId==='string'&&validIds.has(bookId)&&!seen.has(bookId)){ids.push(bookId);seen.add(bookId)}}
    shelves.push({id,name,books:ids});
  }
  if(!shelves.length) shelves.push({id:MAIN_SHELF,name:'Моя полка',books:[]});
  const primary=shelves.find(s=>s.id===MAIN_SHELF)||shelves[0];
  // New books have no shelf field in their editor. Place them automatically.
  for(const b of books) if(!seen.has(b.id)){primary.books.push(b.id);seen.add(b.id)}
  return {version:1,shelves};
}
export function moveBook(layout,bookId,shelfId,beforeId=null){
  const shelves=layout.shelves.map(s=>({...s,books:[...s.books]}));
  const destination=shelves.find(s=>s.id===shelfId);
  if(!destination) return layout;
  const exists=shelves.some(s=>s.books.includes(bookId));
  if(!exists)return layout;
  for(const s of shelves)s.books=s.books.filter(id=>id!==bookId);
  const insertAt=beforeId && beforeId!==bookId?destination.books.indexOf(beforeId):-1;
  destination.books.splice(insertAt<0?destination.books.length:insertAt,0,bookId);
  return {version:1,shelves};
}
export function addShelf(layout,name,id){
  name=cleanName(name);
  if(!name||layout.shelves.length>=40||layout.shelves.some(s=>s.name.toLocaleLowerCase()===name.toLocaleLowerCase())||!/^[a-zA-Z0-9_-]{1,48}$/.test(id))return null;
  return {version:1,shelves:[...layout.shelves,{id,name,books:[]}]};
}
export function renameShelf(layout,id,name){
  name=cleanName(name);
  if(!name||layout.shelves.some(s=>s.id!==id&&s.name.toLocaleLowerCase()===name.toLocaleLowerCase()))return null;
  return {version:1,shelves:layout.shelves.map(s=>s.id===id?{...s,name}:s)};
}
export function deleteShelf(layout,id){
  if(layout.shelves.length<2)return null;
  const removed=layout.shelves.find(s=>s.id===id);
  if(!removed)return null;
  const shelves=layout.shelves.filter(s=>s.id!==id).map(s=>({...s,books:[...s.books]}));
  const main=shelves.find(s=>s.id===MAIN_SHELF)||shelves[0];
  main.books.push(...removed.books.filter(book=>!main.books.includes(book)));
  return {version:1,shelves};
}
