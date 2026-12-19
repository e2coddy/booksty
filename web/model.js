export const species = {lavender:['Лавандовый дракон','#B49AD9'],rose:['Розовый дракон','#E8A6C5'],phoenix:['Огненный феникс','#E98A63'],unicorn:['Лунный единорог','#E8C4E5'],griffin:['Изумрудный грифон','#76B89A'],ice:['Ледяной дракон','#8ECDE5'],chimera:['Золотая химера','#E3BB65'],kitsune:['Сумеречная кицунэ','#A18AC9'],leviathan:['Морской левиафан','#65B9C3'],wyvern:['Рубиновая виверна','#C66B85'],pegasus:['Звёздный пегас','#788DC8']};
export const statuses={reading:['Читаю','◉'],want:['Хочу прочитать','◷'],read:['Прочитано','✓'],paused:['Отложено','Ⅱ'],dropped:['Брошено','×']};
export const deviceNames={paper:'Бумага',reader:'Ридер',phone:'Телефон'};
const num=x=>Number.isFinite(Number(x))?Number(x):0;
export const clamp=x=>Math.min(1,Math.max(0,num(x)));
export function history(book){return String(book.readingHistory||'').split('\n').map(l=>{let [day,device,pages,fraction,xp,petId='',seconds=0,sessionId='']=l.split('|');return {day,device,pages:+pages,fraction:+fraction,xp:+xp,petId,seconds:Math.max(0,num(seconds)),sessionId}}).filter(e=>/^\d{4}-\d{2}-\d{2}$/.test(e.day)&&e.pages>0&&Number.isFinite(e.fraction)&&e.fraction>=0&&Number.isFinite(e.xp)&&e.xp>=0)}
export function fraction(b){if(b.status==='read')return 1;return clamp(b.baseFraction>=0 && b.baseFraction!=null?num(b.baseFraction)+history(b).reduce((s,e)=>s+e.fraction,0):num(b.pages)>0?num(b.progress)/num(b.pages):0)}
export function ordered(books){const order={reading:0,want:1,read:2,paused:3,dropped:4};return [...books].sort((a,b)=>(order[a.status]??5)-(order[b.status]??5)||num(b.updatedAt)-num(a.updatedAt))}
export function dayKey(date=new Date()){return `${date.getFullYear()}-${String(date.getMonth()+1).padStart(2,'0')}-${String(date.getDate()).padStart(2,'0')}`}
export function entries(books){return books.flatMap(b=>history(b).map(e=>({...e,title:b.title,bookId:b.id}))).sort((a,b)=>b.day.localeCompare(a.day))}
export function totals(list){return list.reduce((s,e)=>{s.pages+=e.pages;s.xp+=e.xp;if(e.seconds>0||e.sessionId)s.seconds+=e.seconds;else {s.seconds+=e.pages*(e.device==='reader'||e.device==='phone'?60:120);s.approx=true}return s},{pages:0,xp:0,seconds:0,approx:false})}
export function timeLabel(t){return `${t.approx?'≈ ':''}${Math.floor(t.seconds/3600)?Math.floor(t.seconds/3600)+' ч ':''}${Math.floor(t.seconds/60)%60} мин`}
export const stages=[0,50,150,350,700,1200,2000,3500,5000,7500,11000,16000,22000,30000];
export function petStage(xp){return stages.filter(x=>num(xp)>=x).length||1}
export function validate(data){if(!data||data.format!=='booknest-backup'||!Array.isArray(data.books)||data.books.length>10000||!Number.isInteger(data.version)||data.version<1||data.version>5)throw Error('Неподдерживаемый формат резервной копии Booksty.');let ids=new Set();for(const b of data.books){if(!b||typeof b.id!=='string'||typeof b.title!=='string'||ids.has(b.id))throw Error('Некорректная запись книги.');ids.add(b.id)}return {...data,books:data.books.filter(b=>!b.deleted)}}

// Mirror Android BookEntity.devices/totalFor/positionFor, without computing XP on Web.
export function readingDevices(b){return b.readerPages>0||b.phonePages>0?[...(b.readerPages>0?['reader']:[]),...(b.phonePages>0?['phone']:[])]:[b.paperPages>0?'phone':'paper']}
export function totalFor(b,d){return Math.max(0,Number(d==='reader'?b.readerPages:d==='phone'&&b.phonePages>0?b.phonePages:b.pages)||0)}
export function positionFor(b,d){let t=totalFor(b,d),f=fraction(b);return !t?0:f>=1-1e-9?t:Math.max(0,Math.min(t-1,Math.floor(f*t+1e-8)))}
export function canAdvance(b,d,target){return b.status==='reading'&&readingDevices(b).includes(d)&&Number.isSafeInteger(target)&&target>positionFor(b,d)&&target<=totalFor(b,d)}
