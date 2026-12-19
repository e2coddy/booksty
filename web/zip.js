// Read only the entries used by Booksty. Bound archive, entry and inflated sizes.
const MAX=128*1024*1024,MAXFILE=32*1024*1024;
export function fromBase64(s){if(typeof s!=='string'||s.length>8388608)throw Error('Некорректная облачная копия.');return Uint8Array.from(atob(s),x=>x.charCodeAt(0))}
export async function readZip(bytes){if(bytes.length>MAX||bytes.length<22)throw Error('Недопустимый размер ZIP.');const v=new DataView(bytes.buffer,bytes.byteOffset,bytes.byteLength),u16=o=>v.getUint16(o,true),u32=o=>v.getUint32(o,true);let end=-1;for(let i=bytes.length-22;i>=Math.max(0,bytes.length-65557);i--)if(u32(i)===0x06054b50&&i+22+u16(i+20)===bytes.length){end=i;break}if(end<0||u16(end+4)||u16(end+6))throw Error('Некорректный ZIP.');let p=u32(end+16),count=u16(end+10),out=new Map(),total=0;if(count>10001||p+u32(end+12)>end)throw Error('Некорректный каталог ZIP.');for(let i=0;i<count;i++){if(p+46>end||u32(p)!==0x02014b50)throw Error('Некорректная запись ZIP.');const flags=u16(p+8),method=u16(p+10),size=u32(p+20),rawSize=u32(p+24),nl=u16(p+28),xl=u16(p+30),cl=u16(p+32),off=u32(p+42);if(p+46+nl+xl+cl>end)throw Error('Некорректная запись ZIP.');let name=new TextDecoder().decode(bytes.subarray(p+46,p+46+nl));p+=46+nl+xl+cl;if(name!=='library.json'&&!/^covers\/[a-zA-Z0-9_-]+\.(jpg|jpeg|png|webp|gif)$/i.test(name))continue;if(out.has(name)||flags&1||rawSize>MAXFILE||total+rawSize>MAX||off+30>bytes.length||u32(off)!==0x04034b50)throw Error('Недопустимая запись ZIP.');const start=off+30+u16(off+26)+u16(off+28);if(start+size>bytes.length)throw Error('Повреждён ZIP.');let data=bytes.subarray(start,start+size);if(method===8){const reader=new Blob([data]).stream().pipeThrough(new DecompressionStream('deflate-raw')).getReader();let parts=[],len=0;try{for(;;){let {done,value}=await reader.read();if(done)break;len+=value.length;if(len>rawSize||len>MAXFILE){await reader.cancel();throw Error('Превышен размер ZIP.')}parts.push(value)}}finally{reader.releaseLock()}data=new Uint8Array(len);let at=0;for(let part of parts){data.set(part,at);at+=part.length}}else if(method!==0)throw Error('Неподдерживаемый метод ZIP.');if(data.length!==rawSize)throw Error('Повреждён ZIP.');total+=data.length;out.set(name,data)}if(!out.has('library.json'))throw Error('В архиве отсутствует library.json.');return out}

// Export only: build a conventional ZIP with stored entries, no server transfer of the archive.
const CRC_TABLE=Uint32Array.from({length:256},(_,i)=>{for(let k=0;k<8;k++)i=i&1?(i>>>1)^0xedb88320:i>>>1;return i>>>0});
function crc32(bytes){let n=0xffffffff;for(let b of bytes)n=(n>>>8)^CRC_TABLE[(n^b)&255];return (n^0xffffffff)>>>0}
export function writeZipBlob(entries){
 let local=[],central=[],offset=0,total=0,enc=new TextEncoder();
 if(entries.size>10000)throw Error('Слишком много файлов для ZIP.');
 for(const [name,bytes] of entries){
  if(name!=='library.json'&&!/^covers\/[a-zA-Z0-9_-]+\.(jpg|jpeg|png|webp|gif)$/i.test(name))throw Error('Некорректное имя файла.');
  total+=bytes.length;if(bytes.length>25*1024*1024||total>128*1024*1024)throw Error('Локальный ZIP превышает защитный предел 128 МБ. Облачные записи сохранены.');
  const n=enc.encode(name),crc=crc32(bytes),h=new Uint8Array(30+n.length),v=new DataView(h.buffer),c=new Uint8Array(46+n.length),z=new DataView(c.buffer);
  v.setUint32(0,0x04034b50,true);v.setUint16(4,20,true);v.setUint16(6,0x0800,true);v.setUint32(14,crc,true);v.setUint32(18,bytes.length,true);v.setUint32(22,bytes.length,true);v.setUint16(26,n.length,true);h.set(n,30);
  z.setUint32(0,0x02014b50,true);z.setUint16(4,20,true);z.setUint16(6,20,true);z.setUint16(8,0x0800,true);z.setUint32(16,crc,true);z.setUint32(20,bytes.length,true);z.setUint32(24,bytes.length,true);z.setUint16(28,n.length,true);z.setUint32(42,offset,true);c.set(n,46);
  local.push(h,bytes);central.push(c);offset+=h.length+bytes.length;
 }
 const end=new Uint8Array(22),v=new DataView(end.buffer);v.setUint32(0,0x06054b50,true);v.setUint16(8,entries.size,true);v.setUint16(10,entries.size,true);v.setUint32(12,central.reduce((s,c)=>s+c.length,0),true);v.setUint32(16,offset,true);
 return new Blob([...local,...central,end],{type:'application/zip'});
}
