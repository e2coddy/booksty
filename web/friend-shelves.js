// Converts only the sanitized, opt-in friend RPC response into the existing physical shelf component.
export function friendShelfModel(reply){
 if(!reply?.allowed||!Array.isArray(reply.shelves))return null;
 const books=[];const shelves=[];const seen=new Set();
 for(const row of reply.shelves.slice(0,40)){
  const items=[];
  for(const entry of (Array.isArray(row.books)?row.books:[]).slice(0,500)){
   if(typeof entry?.id!=='string'||seen.has(entry.id)||typeof entry.title!=='string'||!entry.title.trim())continue;
   seen.add(entry.id);
   const b={id:entry.id,title:entry.title,author:String(entry.author||''),isbn:String(entry.isbn||''),pages:Number(entry.pages)||0,spineObject:String(entry.spineObject||''),coverObject:/^[0-9a-f]{64}\.(jpg|png|webp|gif)$/.test(String(entry.coverObject||''))?entry.coverObject:''};
   books.push(b);items.push(b.id);
  }
  shelves.push({id:String(row.id||'main'),name:String(row.name||'Моя полка'),books:items});
 }
 if(!shelves.length)shelves.push({id:'main',name:'Моя полка',books:[]});
 return {books,layout:{version:1,shelves}};
}
export function stealBookTemplate(book){
 return {title:String(book.title||'').trim(),author:String(book.author||'').trim(),isbn:String(book.isbn||'').trim(),pages:Math.max(0,Number(book.pages)||0),status:'want'};
}
