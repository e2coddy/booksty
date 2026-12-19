import assert from 'node:assert/strict';
let handler, requests, mode, calls=0;
const env = {SUPABASE_URL:'https://test.invalid', SUPABASE_ANON_KEY:'anon-test',SUPABASE_SERVICE_ROLE_KEY:'service-test',GOOGLE_BOOKS_API_KEY:'dummy-google-key'};
globalThis.Deno={env:{get:k=>env[k]},serve:f=>handler=f};
globalThis.fetch=async (url, options)=>{
  const u=new URL(url); requests.push([u,options]);
  if(u.pathname==='/auth/v1/user') return Response.json({id:'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',is_anonymous:mode==='anonymous'}, {status:mode==='unauthorized'?401:200});
  if(u.pathname.includes('/rpc/')) return Response.json(mode!=='limited',{status:mode==='quota-error'?500:200});
  assert.equal(u.hostname,'www.googleapis.com'); assert.equal(options.headers['x-goog-api-key'],env.GOOGLE_BOOKS_API_KEY); assert.equal(options.headers.Authorization,undefined); assert.equal(u.searchParams.get('key'),null);
  return Response.json({totalItems:1,items:[{id:'test',volumeInfo:{title:'Test'}}]}, {status:mode==='google-error'?429:200});
};
await import('../supabase/functions/booksty-google-books/index.ts');
async function test(name,status,count,{m='',auth='Bearer a.b.c',body={query:'Book',language:'ru'},method='POST',check}={}){
  requests=[]; mode=m; const res=await handler(new Request('https://function.invalid',{method,headers:{Authorization:auth},...(method==='POST'?{body:JSON.stringify(body)}:{})}));
  assert.equal(res.status,status,name); assert.equal(requests.length,count,name); const data=await res.json(); assert.ok(!JSON.stringify(data).includes(env.GOOGLE_BOOKS_API_KEY)); if(check) check(data); calls++; console.log('PASS '+name);
}
await test('missing token',401,0,{auth:''});
await test('publishable key not accepted as token',401,0,{auth:'Bearer sb_publishable_fake'});
await test('method',405,0,{method:'GET'});
await test('empty query',400,0,{body:{query:'',language:'ru'}});
await test('invalid language',400,0,{body:{query:'Book',language:'xx'}});
await test('body limit',400,0,{body:{query:'a'.repeat(5000),language:'ru'}});
await test('invalid session',401,1,{m:'unauthorized'});
await test('anonymous user',401,1,{m:'anonymous'});
await test('quota exhausted',429,2,{m:'limited'});
await test('quota unavailable fails closed',503,2,{m:'quota-error'});
await test('upstream 429',429,3,{m:'google-error'});
await test('successful lookup',200,3,{body:{query:'Имя ветра',language:'ru',user:'fake'},check:data=>{assert.equal(data.items[0].id,'test');assert.equal(requests[2][0].searchParams.get('q'),'Имя ветра');assert.equal(requests[2][0].searchParams.get('langRestrict'),'ru');assert.equal(JSON.parse(requests[1][1].body).p_user,'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa');}});
await test('all languages',200,3,{body:{query:'isbn:9780140328721',language:''},check:()=>assert.equal(requests[2][0].searchParams.has('langRestrict'),false)});
const original=env.GOOGLE_BOOKS_API_KEY; delete env.GOOGLE_BOOKS_API_KEY;
requests=[]; const missing=await handler(new Request('https://function.invalid',{method:'POST',headers:{Authorization:'Bearer a.b.c'},body:JSON.stringify({query:'book',language:'en'})})); assert.equal(missing.status,503);assert.equal(requests.length,0);env.GOOGLE_BOOKS_API_KEY=original;calls++;console.log('PASS missing server secret');
console.log(`${calls} mocked edge tests passed`);
