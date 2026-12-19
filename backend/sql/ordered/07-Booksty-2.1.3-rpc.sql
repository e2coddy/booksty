-- Booksty 2.1.3: authenticated transactional web commands, compatible with Android v3.
-- Requires Booksty 2.1 storage migration. No existing records are removed.
begin;
set local check_function_bodies = on;
do $$ begin
 if to_regclass('public.booksty_v3_head') is null or to_regclass('public.booksty_v3_books') is null or to_regclass('public.booksty_v2_receipts') is null or to_regprocedure('public.booksty_v3_write(uuid,uuid,bigint,text,jsonb,jsonb)') is null or to_regprocedure('public.booksty_v2_update_social(uuid,jsonb)') is null or to_regprocedure('public.booksty_v3_current(uuid)') is null then raise exception 'BOOKSTY_21_REQUIRED'; end if;
end $$;
create or replace function public.booksty_web_int(v jsonb, mx bigint default 10000000) returns bigint
language plpgsql immutable set search_path='' as $$
declare n numeric;
begin
 if jsonb_typeof(v) is distinct from 'number' then raise exception 'INVALID_ACTION'; end if;
 n:=(v#>>'{}')::numeric;
 if n<0 or n>mx or trunc(n)<>n then raise exception 'INVALID_ACTION'; end if;
 return n::bigint;
end $$;
create or replace function public.booksty_web_text(v jsonb, mx integer) returns text
language plpgsql immutable set search_path='' as $$
declare t text;
begin
 if v is null or v='null'::jsonb then return ''; end if;
 if jsonb_typeof(v)<>'string' then raise exception 'INVALID_ACTION'; end if;
 t:=btrim(v#>>'{}'); if char_length(t)>mx then raise exception 'INVALID_ACTION'; end if; return t;
end $$;
create or replace function public.booksty_web_hist(b jsonb) returns jsonb
language sql immutable set search_path='' as $$
 with parts as (select string_to_array(l,'|') a,ord from regexp_split_to_table(coalesce(b->>'readingHistory',''),E'\n') with ordinality t(l,ord)),
 parsed as (select a,ord,
 case when a[3] ~ '^[0-9]{1,10}$' then a[3]::numeric end pages,
 case when char_length(a[4])<=128 and a[4] ~ '^[+-]?([0-9]+([.][0-9]*)?|[.][0-9]+)([eE][+-]?[0-9]{1,3})?$' then a[4]::numeric end fraction,
 case when char_length(a[5])<=128 and a[5] ~ '^[+-]?([0-9]+([.][0-9]*)?|[.][0-9]+)([eE][+-]?[0-9]{1,3})?$' then a[5]::numeric end xp,
 case when a[7] ~ '^[0-9]{1,19}$' then least(a[7]::numeric,9223372036854775807)::bigint else 0 end seconds
 from parts where array_length(a,1) between 5 and 8)
 select coalesce(jsonb_agg(jsonb_build_object('day',a[1],'device',a[2],'pages',pages::bigint,'fraction',fraction,'xp',xp,'petId',coalesce(a[6],''),'seconds',seconds,'sessionId',coalesce(a[8],'')) order by ord),'[]'::jsonb)
 from parsed where pages between 1 and 2147483647 and fraction>=0 and xp>=0;
$$;
create or replace function public.booksty_web_encode(es jsonb) returns text language sql immutable set search_path='' as $$
 select coalesce(string_agg(concat_ws('|',e->>'day',e->>'device',e->>'pages',e->>'fraction',e->>'xp',coalesce(e->>'petId',''),coalesce(e->>'seconds','0'),coalesce(e->>'sessionId','')),E'\n' order by ord),'') from jsonb_array_elements(es) with ordinality t(e,ord);
$$;
create or replace function public.booksty_web_base(b jsonb) returns numeric language sql immutable set search_path='' as $$
 select case when coalesce((b->>'baseFraction')::numeric,-1)>=0 then (b->>'baseFraction')::numeric when coalesce((b->>'pages')::numeric,0)>0 then coalesce((b->>'progress')::numeric,0)/(b->>'pages')::numeric else 0 end;
$$;
create or replace function public.booksty_web_fraction(b jsonb, cutoff text default null, force_read boolean default true) returns numeric language sql immutable set search_path='' as $$
 select case when force_read and cutoff is null and b->>'status'='read' then 1 else greatest(0,least(1,public.booksty_web_base(b)+case when coalesce((b->>'baseFraction')::numeric,-1)>=0 then coalesce((select sum((e->>'fraction')::numeric) from jsonb_array_elements(public.booksty_web_hist(b)) e where cutoff is null or e->>'day'<cutoff),0) else 0 end)) end;
$$;
create or replace function public.booksty_web_devices(b jsonb) returns text[] language sql immutable set search_path='' as $$
 select case when coalesce((b->>'readerPages')::bigint,0)>0 or coalesce((b->>'phonePages')::bigint,0)>0 then array_remove(array[case when coalesce((b->>'readerPages')::bigint,0)>0 then 'reader' end,case when coalesce((b->>'phonePages')::bigint,0)>0 then 'phone' end],null) when coalesce((b->>'paperPages')::bigint,0)>0 then array['phone'] else array['paper'] end;
$$;
create or replace function public.booksty_web_total(b jsonb,d text) returns bigint language sql immutable set search_path='' as $$
 select coalesce((case when d='reader' then b->>'readerPages' when d='phone' and coalesce((b->>'phonePages')::bigint,0)>0 then b->>'phonePages' else b->>'pages' end)::bigint,0);
$$;
create or replace function public.booksty_web_position(b jsonb,d text,cutoff text default null) returns bigint language sql immutable set search_path='' as $$
 select case when t=0 then 0 when f>=0.999999999 then t else greatest(0,least(t-1,floor(f*t+0.00000001)::bigint)) end from (select public.booksty_web_total(b,d) t,public.booksty_web_fraction(b,cutoff) f) q;
$$;
create or replace function public.booksty_web_adjust(p jsonb,pet_id text,delta bigint) returns jsonb language plpgsql immutable set search_path='' as $$
declare balance bigint; xp bigint;
begin
 if coalesce(pet_id,'')='' or delta=0 or (pet_id<>p->>'speciesId' and not (p->'collection' ? pet_id)) then return p; end if;
 balance:=greatest(0,case when pet_id=p->>'speciesId' then (p->>'xp')::bigint else coalesce((p->'archivedXp'->>pet_id)::bigint,30000) end+coalesce((p->'xpOverflow'->>pet_id)::bigint,0)+delta);
 xp:=least(30000,balance);
 if balance>30000 then p:=jsonb_set(p,array['xpOverflow',pet_id],to_jsonb(balance-30000),true); else p:=p #- array['xpOverflow',pet_id]; end if;
 if pet_id=p->>'speciesId' then p:=jsonb_set(p,'{xp}',to_jsonb(xp)); else p:=jsonb_set(p,array['archivedXp',pet_id],to_jsonb(xp),true); end if;
 return p;
end $$;
create or replace function public.booksty_web_completion(p jsonb,bid text,delta bigint) returns jsonb language plpgsql immutable set search_path='' as $$
begin
 if delta>0 then p:=public.booksty_web_adjust(p,p->>'speciesId',delta); p:=jsonb_set(p,array['completionOwners',bid],to_jsonb(p->>'speciesId'),true);
 elsif delta<0 then p:=public.booksty_web_adjust(p,coalesce(p->'completionOwners'->>bid,case when p->'collection'='{}'::jsonb then p->>'speciesId' end),delta); p:=p #- array['completionOwners',bid]; end if; return p;
end $$;
create or replace function public.booksty_web_xp_by_pet(p jsonb,es jsonb) returns jsonb language sql immutable set search_path='' as $$
 select coalesce(jsonb_object_agg(id,total),'{}'::jsonb) from (select id,floor(sum((e->>'xp')::numeric)+0.00000001)::bigint total from (select e,coalesce(nullif(e->>'petId',''),case when p->'collection'='{}'::jsonb then p->>'speciesId' end) id from jsonb_array_elements(es) e) q where id=p->>'speciesId' or p->'collection' ? id group by id) q;
$$;
create or replace function public.booksty_web_apply_pages(b jsonb,p jsonb,a jsonb,opid uuid,ts bigint) returns jsonb language plpgsql set search_path='' as $$
declare es jsonb:=public.booksty_web_hist(b); before_xp jsonb; after_xp jsonb; d text:=a->>'device'; dy text:=a->>'day'; expected bigint; target bigint; today_pages bigint; delta bigint; t bigint; actual bigint; f numeric; base numeric; rate numeric; seconds bigint; remaining bigint; removed bigint; ratio numeric; e jsonb; i integer; id text; done boolean; bonus bigint;
begin
 expected:=public.booksty_web_int(a->'expected'); target:=public.booksty_web_int(a->'target'); seconds:=public.booksty_web_int(coalesce(a->'seconds','0'::jsonb),604800);
 if d is null or d not in ('paper','reader','phone') or dy is null or dy !~ '^\d{4}-\d{2}-\d{2}$' or to_char(dy::date,'YYYY-MM-DD')<>dy then raise exception 'INVALID_ACTION'; end if;
 select coalesce(sum((x->>'pages')::bigint),0) into today_pages from jsonb_array_elements(es) x where x->>'device'=d and x->>'day'=dy;
 if a->>'action'='history' then
  if target>=expected or expected<>today_pages then raise exception 'POSITION_CONFLICT'; end if; seconds:=0;
 else
  if abs(extract(epoch from (dy::date::timestamp at time zone 'UTC'))*1000-ts)>259200000 or a->>'species' is distinct from p->>'speciesId' or a->>'petCreatedAt' is distinct from p->>'createdAt' or not(d=any(public.booksty_web_devices(b))) or target>public.booksty_web_total(b,d) or expected<>public.booksty_web_position(b,d) or target=expected then raise exception 'POSITION_CONFLICT'; end if;
  if b->>'status'<>'reading' and not (b->>'status'='read' and today_pages>0 and public.booksty_web_fraction(b,null,false)>=0.999999999) then raise exception 'POSITION_CONFLICT'; end if;
  if target<public.booksty_web_position(b,d,dy) or target<expected-today_pages or (seconds>0 and target<=expected) then raise exception 'POSITION_CONFLICT'; end if;
 end if;
 delta:=target-expected; before_xp:=public.booksty_web_xp_by_pet(p,es);
 base:=case when coalesce((b->>'baseFraction')::numeric,-1)>=0 then (b->>'baseFraction')::numeric else public.booksty_web_fraction(b) end;
 if delta>0 then
  t:=public.booksty_web_total(b,d); if t<=0 then raise exception 'INVALID_ACTION'; end if;
  f:=least(delta::numeric/t,1-public.booksty_web_fraction(b)); actual:=least(delta,ceil(f*t-0.00000001)::bigint);
  if actual<=0 then raise exception 'POSITION_CONFLICT'; end if;
  select case when d='paper' then 3 else min(public.booksty_web_total(b,x))::numeric/t end into rate from unnest(public.booksty_web_devices(b)) x;
  es:=es||jsonb_build_array(jsonb_build_object('day',dy,'device',d,'pages',actual,'fraction',f,'xp',f*t*rate,'petId',p->>'speciesId','seconds',seconds,'sessionId',case when seconds>0 then opid::text else '' end));
 else
  remaining:=-delta;
  for i in reverse (jsonb_array_length(es)-1)..0 loop
   exit when remaining=0; e:=es->i; if e->>'device'<>d or e->>'day'<>dy then continue; end if;
   actual:=(e->>'pages')::bigint; removed:=least(remaining,actual); remaining:=remaining-removed;
   if removed=actual then es:=es-i; else ratio:=(actual-removed)::numeric/actual; e:=e||jsonb_build_object('pages',actual-removed,'fraction',(e->>'fraction')::numeric*ratio,'xp',(e->>'xp')::numeric*ratio,'seconds',floor((e->>'seconds')::numeric*ratio)); es:=jsonb_set(es,array[i::text],e); end if;
  end loop;
  if remaining<>0 then raise exception 'POSITION_CONFLICT'; end if;
 end if;
 select greatest(0,least(1,base+coalesce(sum((x->>'fraction')::numeric),0))) into f from jsonb_array_elements(es) x;
 done:=f>=0.999999999; bonus:=(case when done then 25 else 0 end)-(case when coalesce((b->>'completionRewarded')::boolean,false) then 25 else 0 end);
 after_xp:=public.booksty_web_xp_by_pet(p,es);
 for id in select key from jsonb_object_keys(before_xp||after_xp) k(key) loop p:=public.booksty_web_adjust(p,id,coalesce((after_xp->>id)::bigint,0)-coalesce((before_xp->>id)::bigint,0)); end loop;
 p:=public.booksty_web_completion(p,b->>'id',bonus);
 b:=b||jsonb_build_object('baseFraction',base,'readingHistory',public.booksty_web_encode(es),'progress',case when done then (b->>'pages')::bigint else least((b->>'pages')::bigint,floor(f*(b->>'pages')::bigint+0.00000001)::bigint) end,'status',case when done then 'read' else 'reading' end,'completionRewarded',done,'updatedAt',greatest(ts,coalesce((b->>'updatedAt')::bigint,0)+1));
 return jsonb_build_object('book',b,'pet',p);
end $$;
create or replace function public.booksty_web_summary(s jsonb) returns jsonb language sql stable set search_path='' as $$
 with pet as (select s->'pet' p),
 books as (select b,public.booksty_web_hist(b) es from jsonb_array_elements(s->'books') b where not coalesce((b->>'deleted')::boolean,false)),
 stats as (select b,es,coalesce((select sum((e->>'pages')::bigint) from jsonb_array_elements(es) e),0) dated,
 case when coalesce((b->>'baseFraction')::numeric,-1)>=0 then floor((b->>'baseFraction')::numeric*coalesce((b->>'pages')::bigint,0)+0.00000001) else greatest(0,coalesce((b->>'progress')::bigint,0)-coalesce((select sum((e->>'pages')::bigint) from jsonb_array_elements(es) e),0)) end base from books)
 select jsonb_build_object('pages',coalesce((select sum(case when coalesce((b->>'baseFraction')::numeric,-1)>=0 then base+dated else coalesce((b->>'progress')::bigint,0) end) from stats),0)::bigint,
 'books',(select count(*) from books where b->>'status'='read'),
 'reading_seconds',coalesce((select sum(base*case when (public.booksty_web_devices(b))[1]='paper' then 120 else 60 end+coalesce((select sum(case when (e->>'seconds')::bigint>0 or coalesce(e->>'sessionId','')<>'' then (e->>'seconds')::bigint else (e->>'pages')::bigint*case when e->>'device'='paper' then 120 else 60 end end) from jsonb_array_elements(es) e),0)) from stats),0)::bigint,
 'total_xp',coalesce((p->>'xp')::bigint,0)+coalesce((select sum(coalesce((p->'archivedXp'->>k)::bigint,30000)) from jsonb_object_keys(p->'collection') k),0)+coalesce((select sum(value::bigint) from jsonb_each_text(p->'xpOverflow')),0),
 'pet',jsonb_build_object('species_id',p->>'speciesId','name',p->>'name','xp',p->'xp','equipped',p->'equipped'),
 'collection',coalesce((select jsonb_agg(jsonb_build_object('species_id',key,'name',value,'xp',coalesce((p->'archivedXp'->>key)::bigint,30000))) from jsonb_each_text(p->'collection')),'[]'::jsonb),
 'reading',coalesce((select jsonb_agg(jsonb_build_object('title',b->>'title','author',coalesce(b->>'author',''),'pages',coalesce((b->>'pages')::bigint,0),'progress',coalesce((b->>'progress')::bigint,0)) order by b->>'id') from books where b->>'status'='reading'),'[]'::jsonb)) from pet;
$$;
create or replace function public.booksty_web_normal_pet(p jsonb) returns jsonb language plpgsql immutable set search_path='' as $$
declare k text;
begin
 if jsonb_typeof(p) is distinct from 'object' or coalesce(p->>'speciesId','') not in ('lavender','rose','phoenix','unicorn','griffin','ice','chimera','kitsune','leviathan','wyvern','pegasus') then raise exception 'INVALID_PET'; end if;
 perform public.booksty_web_int(p->'xp',30000); perform public.booksty_web_int(p->'createdAt',9007199254740991);
 foreach k in array array['collection','archivedXp','completionOwners','pageLedger','xpOverflow'] loop
  if p->k is null or p->k='null'::jsonb then p:=jsonb_set(p,array[k],'{}'::jsonb,true); elsif jsonb_typeof(p->k)<>'object' then raise exception 'INVALID_PET'; end if;
 end loop;
 if jsonb_typeof(p->'accessories') is distinct from 'array' then p:=jsonb_set(p,'{accessories}','[]'::jsonb,true); end if;
 if jsonb_typeof(p->'equipped')='string' then p:=jsonb_set(p,'{equipped}',jsonb_build_array(p->'equipped'),true); elsif jsonb_typeof(p->'equipped') is distinct from 'array' then p:=jsonb_set(p,'{equipped}','[]'::jsonb,true); end if;
 return p;
end $$;
create or replace function public.booksty_web_unlock(k text) returns integer language sql immutable set search_path='' as $$
 select case k when 'friendship_star' then 0 when 'constellation_ribbon' then 0 when 'unity_pendant' then 0 when 'scarf' then 25 when 'glasses' then 100 when 'crown' then 250 when 'wings' then 500 when 'book' then 1200 when 'garland' then 3000 when 'stars' then 7000 when 'cape' then 15000 when 'crystal' then 17500 when 'moon' then 20000 when 'halo' then 23000 when 'constellation' then 26000 when 'legend' then 30000 else null end;
$$;
create or replace function public.booksty_web_trim(p jsonb) returns jsonb language plpgsql immutable set search_path='' as $$
declare k text; arr jsonb;
begin
 foreach k in array array['accessories','equipped'] loop
  select coalesce(jsonb_agg(to_jsonb(x) order by first_ord),'[]'::jsonb) into arr from (select x,min(ord) first_ord from jsonb_array_elements_text(p->k) with ordinality t(x,ord) where public.booksty_web_unlock(x) is not null and (case when x in ('friendship_star','constellation_ribbon','unity_pendant') then p->'accessories' ? x else (p->>'xp')::integer>=public.booksty_web_unlock(x) end) group by x) q;
  p:=jsonb_set(p,array[k],arr);
 end loop; return p;
end $$;
-- One atomic command. Never trust a client-supplied user id, summary, XP or complete library.
create or replace function public.booksty_web_command(p_id uuid,p_kind text,p_book_id uuid,p_version bigint,p_revision bigint,p_payload jsonb) returns jsonb
language plpgsql security definer set search_path='' as $$
declare u uuid:=auth.uid(); h public.booksty_v3_head%rowtype; a jsonb:=p_payload; op text; p jsonb; b jsonb; prev jsonb; s jsonb; backup jsonb; r bigint; ts bigint:=floor(extract(epoch from clock_timestamp())*1000)::bigint; bid text:=p_book_id::text; pages bigint; rp bigint; pp bigint; rating numeric; title text; actual numeric; done boolean; was boolean; same_pet boolean; record_op boolean; cover text; temp jsonb; gear text; new_name text; rowbook record; new_es jsonb; summary jsonb; new_digest text; receipt_rev bigint; initialized boolean;
begin
 if u is null then raise exception 'AUTH_REQUIRED'; end if;
 if p_id is null or p_book_id is null or p_revision is null or p_revision<0 or p_version is null or p_version<0 or p_kind is null or jsonb_typeof(a) is distinct from 'object' or octet_length(a::text)>100000 then raise exception 'INVALID_COMMAND'; end if;
 op:=a->>'action'; record_op:=coalesce(p_kind='book' and op in ('save','favorite','delete') or p_kind='action' and op in ('position','history','cover'),false);
 -- Same per-account lock as Android commits; receipt and mutation are inseparable.
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(u::text,8));
 select revision into receipt_rev from public.booksty_v2_receipts where user_id=u and id=p_id;
 if found then return jsonb_build_object('id',p_id,'revision',receipt_rev,'replayed',true); end if;
 select * into h from public.booksty_v3_head where user_id=u;
 initialized:=found;
 if not initialized and exists(select 1 from public.booksty_live_library where user_id=u) then raise exception 'LEGACY_MIGRATION_REQUIRED'; end if;
 r:=case when initialized then h.revision else 0 end;
 if r<>p_revision and (not record_op or p_revision=0 or p_revision>r) then raise exception 'LIVE_REVISION_CONFLICT'; end if;
 if p_kind in ('init','restore') then
  if p_kind='init' then
   if initialized or p_revision<>0 then raise exception 'LIVE_REVISION_CONFLICT'; end if;
   p:=jsonb_build_object('name','Луми','xp',0,'speciesId','lavender','createdAt',ts,'accessories','[]'::jsonb,'equipped','[]'::jsonb,'collection','{}'::jsonb,'archivedXp','{}'::jsonb,'completionOwners','{}'::jsonb,'pageLedger','{}'::jsonb,'xpOverflow','{}'::jsonb);
   s:=jsonb_build_object('format','booknest-backup','version',5,'createdAt',ts,'books','[]'::jsonb,'pet',p);
  else
   if initialized and (exists(select 1 from public.booksty_v3_books where user_id=u) or coalesce((h.meta->'pet'->>'xp')::integer,0)<>0 or coalesce(h.meta->'pet'->'collection','{}'::jsonb)<>'{}'::jsonb or coalesce(h.meta->'pet'->'xpOverflow','{}'::jsonb)<>'{}'::jsonb or coalesce(h.meta->'pet'->'completionOwners','{}'::jsonb)<>'{}'::jsonb) then raise exception 'LIBRARY_NOT_EMPTY'; end if;
   backup:=public.booksty_v3_backup_read(u,(a->>'backupId')::uuid);
   if backup is null then raise exception 'BACKUP_NOT_FOUND'; end if;
   s:=backup->'state'; if s is null then raise exception 'LEGACY_BACKUP_USE_ANDROID'; end if;
   perform public.booksty_v3_validate(u,s);
   s:=jsonb_set(s,'{pet}',public.booksty_web_normal_pet(s->'pet'));
  end if;
  new_digest:=encode(pg_catalog.sha256(pg_catalog.convert_to(s::text,'UTF8')),'hex');
  r:=public.booksty_v3_write(u,'00000000-0000-0000-0000-000000000001'::uuid,r,new_digest,s,public.booksty_web_summary(s));
  insert into public.booksty_v2_receipts(user_id,id,revision) values(u,p_id,r);
  return jsonb_build_object('id',p_id,'revision',r);
 end if;
 if not initialized then raise exception 'LIBRARY_NOT_INITIALIZED'; end if;
 if p_kind not in ('book','action') or op is null then raise exception 'INVALID_COMMAND'; end if;
 p:=public.booksty_web_normal_pet(h.meta->'pet');
 -- Gifts already owned by this user are available to the pet.
 select coalesce(jsonb_agg(to_jsonb(x) order by first_ord,x),'[]'::jsonb) into temp from (select x,min(ord) first_ord from (select x,ord from jsonb_array_elements_text(p->'accessories') with ordinality t(x,ord) union all select accessory,1000000000::bigint from public.user_accessories where user_id=u and accessory in ('friendship_star','constellation_ribbon','unity_pendant')) q group by x) v;
 p:=jsonb_set(p,'{accessories}',temp);
 if record_op then
  select value into b from public.booksty_v3_books where user_id=u and book_id=bid;
  if p_version=0 then
   if b is not null or p_kind<>'book' or op<>'save' then raise exception 'BOOK_CONFLICT'; end if;
  elsif b is null or coalesce((b->>'deleted')::boolean,false) or coalesce((b->>'updatedAt')::bigint,-1)<>p_version then raise exception 'BOOK_CONFLICT'; end if;
 end if;
 -- Previous metadata-only snapshot for Android's existing three-way merge. No cover bytes read.
 prev:=public.booksty_v3_current(u);
 if p_kind='book' then
  if op='save' then
   pages:=public.booksty_web_int(a->'pages'); rp:=public.booksty_web_int(a->'readerPages'); pp:=public.booksty_web_int(a->'phonePages');
   if (rp>0 or pp>0) and pages<>least(coalesce(nullif(rp,0),pp),coalesce(nullif(pp,0),rp)) then raise exception 'INVALID_FORMAT'; end if;
   if coalesce(a->>'status','') not in ('want','reading','read','paused','dropped') or jsonb_typeof(a->'favorite') is distinct from 'boolean' then raise exception 'INVALID_BOOK'; end if;
   title:=public.booksty_web_text(a->'title',300); if title='' then raise exception 'INVALID_BOOK'; end if;
   if a->'rating' is not null and a->'rating'<>'null'::jsonb then if jsonb_typeof(a->'rating')<>'number' then raise exception 'INVALID_BOOK'; end if; rating:=(a->>'rating')::numeric; if rating<1 or rating>5 then raise exception 'INVALID_BOOK'; end if; end if;
   if b is null then b:=jsonb_build_object('id',bid,'title',title,'createdAt',ts,'updatedAt',0,'baseFraction',0,'readingHistory','','status','want','pages',0,'progress',0,'completionRewarded',false); end if;
   actual:=public.booksty_web_fraction(b,null,false); done:=a->>'status'='read'; was:=coalesce((b->>'completionRewarded')::boolean,false) or b->>'status'='read';
   p:=public.booksty_web_completion(p,bid,(case when done then 25 else 0 end)-(case when was then 25 else 0 end));
   b:=b||jsonb_build_object('title',title,'author',public.booksty_web_text(a->'author',300),'pages',pages,'paperPages',0,'readerPages',rp,'phonePages',pp,'status',a->>'status','genre',public.booksty_web_text(a->'genre',200),'rating',rating,'notes',public.booksty_web_text(a->'notes',6000),'favorite',a->'favorite','baseFraction',case when coalesce((b->>'baseFraction')::numeric,-1)>=0 then (b->>'baseFraction')::numeric else actual end,'progress',case when done then pages else least(pages,floor(actual*pages+0.00000001)::bigint) end,'completionRewarded',done,'shelf',public.booksty_web_text(a->'shelf',200),'series',public.booksty_web_text(a->'series',200),'isbn',public.booksty_web_text(a->'isbn',32),'quotes',public.booksty_web_text(a->'quotes',6000),'review',public.booksty_web_text(a->'review',6000),'deleted',false);
  elsif op='favorite' then
   if jsonb_typeof(a->'favorite') is distinct from 'boolean' then raise exception 'INVALID_ACTION'; end if; b:=jsonb_set(b,'{favorite}',a->'favorite',true);
  elsif op='delete' then b:=b||jsonb_build_object('deleted',true,'coverFile',null,'coverObject',null,'cover',null);
  else raise exception 'INVALID_ACTION'; end if;
 elsif p_kind='action' then
  same_pet:=a->>'species' is not distinct from p->>'speciesId' and a->>'petCreatedAt' is not distinct from p->>'createdAt';
  if op='cover' then
   cover:=a->>'coverObject'; if cover is null or cover !~ '^[0-9a-f]{64}\.(jpg|png|webp|gif)$' then raise exception 'INVALID_COVER_REFERENCE'; end if;
   if not exists(select 1 from storage.objects where bucket_id='booksty-covers-v3' and name=u::text||'/'||cover) then raise exception 'COVER_NOT_UPLOADED'; end if;
   b:=b||jsonb_build_object('coverObject',cover,'coverFile','covers/'||bid||'.'||split_part(cover,'.',2),'cover',null);
  elsif op in ('position','history') then temp:=public.booksty_web_apply_pages(b,p,a,p_id,ts); b:=temp->'book'; p:=temp->'pet';
  elsif op='rename_pet' then
   if not same_pet or p->>'name' is distinct from a->>'expectedName' then raise exception 'PET_CONFLICT'; end if;
   new_name:=public.booksty_web_text(a->'value',24); if new_name='' then raise exception 'INVALID_ACTION'; end if; p:=jsonb_set(p,'{name}',to_jsonb(new_name));
  elsif op='equip' then
   gear:=a->>'value'; if not same_pet or public.booksty_web_unlock(gear) is null or jsonb_typeof(a->'desired') is distinct from 'boolean' then raise exception 'PET_CONFLICT'; end if;
   if (a->>'desired')::boolean then
    if (p->>'xp')::integer<public.booksty_web_unlock(gear) or gear in ('friendship_star','constellation_ribbon','unity_pendant') and not(p->'accessories' ? gear) then raise exception 'ACCESSORY_LOCKED'; end if;
    p:=jsonb_set(p,'{accessories}',(p->'accessories')||jsonb_build_array(gear)); p:=jsonb_set(p,'{equipped}',(p->'equipped')||jsonb_build_array(gear));
   else p:=jsonb_set(p,'{equipped}',(p->'equipped')-gear); end if;
  elsif op='egg' then
   gear:=a->>'value'; new_name:=case gear when 'lavender' then 'Лавандовый дракон' when 'rose' then 'Розовый дракон' when 'phoenix' then 'Огненный феникс' when 'unicorn' then 'Лунный единорог' when 'griffin' then 'Изумрудный грифон' when 'ice' then 'Ледяной дракон' when 'chimera' then 'Золотая химера' when 'kitsune' then 'Сумеречная кицунэ' when 'leviathan' then 'Морской левиафан' when 'wyvern' then 'Рубиновая виверна' when 'pegasus' then 'Звёздный пегас' end;
   if not same_pet or new_name is null or (p->>'xp')::integer<30000 or gear=p->>'speciesId' or p->'collection' ? gear then raise exception 'EGG_LOCKED'; end if;
   if p->'collection'='{}'::jsonb then
    for rowbook in select book_id,value from public.booksty_v3_books where user_id=u loop
     select coalesce(jsonb_agg(case when coalesce(e->>'petId','')='' then jsonb_set(e,'{petId}',to_jsonb(p->>'speciesId'),true) else e end order by ord),'[]'::jsonb) into new_es from jsonb_array_elements(public.booksty_web_hist(rowbook.value)) with ordinality t(e,ord);
     temp:=jsonb_set(rowbook.value,'{readingHistory}',to_jsonb(public.booksty_web_encode(new_es)),true);
     if temp is distinct from rowbook.value then temp:=jsonb_set(temp,'{updatedAt}',to_jsonb(greatest(ts,coalesce((temp->>'updatedAt')::bigint,0)+1)),true); update public.booksty_v3_books set value=temp where user_id=u and book_id=rowbook.book_id; end if;
     if coalesce((temp->>'completionRewarded')::boolean,false) and not(p->'completionOwners' ? rowbook.book_id) then p:=jsonb_set(p,array['completionOwners',rowbook.book_id],to_jsonb(p->>'speciesId'),true); end if;
    end loop;
   end if;
   p:=jsonb_set(p,array['collection',p->>'speciesId'],p->'name',true); p:=jsonb_set(p,array['archivedXp',p->>'speciesId'],p->'xp',true);
   select coalesce(jsonb_agg(to_jsonb(x)),'[]'::jsonb) into temp from jsonb_array_elements_text(p->'accessories') x where x in ('friendship_star','constellation_ribbon','unity_pendant');
   p:=p||jsonb_build_object('name',new_name,'xp',0,'speciesId',gear,'accessories',temp,'equipped','[]'::jsonb,'createdAt',greatest(ts,(p->>'createdAt')::bigint+1));
  else raise exception 'INVALID_ACTION'; end if;
 end if;
 p:=public.booksty_web_trim(p);
 if record_op then
  -- Exactly one record changes. Never erase the existing cover on a metadata-only save.
  if not (p_kind='action' and op in ('position','history')) then b:=b||jsonb_build_object('updatedAt',greatest(ts,coalesce((b->>'updatedAt')::bigint,0)+1)); end if;
  if nullif(b->>'coverFile','') is null then b:=b||jsonb_build_object('coverFile',null,'coverObject',null,'cover',null); end if;
  if p_version=0 and (select count(*) from public.booksty_v3_books where user_id=u)>=10000 then raise exception 'METADATA_TOO_LARGE'; end if;
  insert into public.booksty_v3_books(user_id,book_id,value) values(u,bid,b) on conflict(user_id,book_id) do update set value=excluded.value;
 end if;
 -- Preserve the Android-compatible envelope, version and merge ancestor; all writes roll back on error.
 h.meta:=jsonb_set(h.meta,'{pet}',p,true);
 s:=h.meta||jsonb_build_object('books',coalesce((select jsonb_agg(value order by book_id) from public.booksty_v3_books where user_id=u),'[]'::jsonb));
 if octet_length(s::text)>16777216 then raise exception 'METADATA_TOO_LARGE'; end if;
 summary:=public.booksty_web_summary(s); new_digest:=encode(pg_catalog.sha256(pg_catalog.convert_to(s::text,'UTF8')),'hex');
 insert into public.booksty_v3_previous(user_id,snapshot) values(u,prev) on conflict(user_id) do update set snapshot=excluded.snapshot;
 r:=r+1;
 update public.booksty_v3_head set revision=r,digest=new_digest,device_id='00000000-0000-0000-0000-000000000001'::uuid,meta=h.meta,updated_at=now() where user_id=u;
 perform public.booksty_v2_update_social(u,summary);
 insert into public.booksty_v2_receipts(user_id,id,revision) values(u,p_id,r);
 return jsonb_build_object('id',p_id,'revision',r);
end $$;
-- Read-only receipt check after an interrupted request, scoped to the logged-in user.
create or replace function public.booksty_web_receipt(p_id uuid) returns jsonb language sql stable security definer set search_path='' as $$
 select jsonb_build_object('id',id,'revision',revision) from public.booksty_v2_receipts where user_id=auth.uid() and id=p_id;
$$;
-- Revoke all helper access; only authenticated users can call the two scoped public entrypoints.
do $$ declare f record; begin
 for f in select p.oid::regprocedure sig from pg_proc p join pg_namespace n on n.oid=p.pronamespace where n.nspname='public' and left(p.proname,12)='booksty_web_' loop
  execute format('revoke all on function %s from public, anon, authenticated',f.sig);
 end loop;
end $$;
grant execute on function public.booksty_web_command(uuid,text,uuid,bigint,bigint,jsonb),public.booksty_web_receipt(uuid) to authenticated;
-- Synthetic regression checks. They use local variables only, never real account records.
-- Any mismatch raises an exception and rolls back this entire migration.
do $$
declare p jsonb; b jsonb; a jsonb; result jsonb; summary jsonb; s jsonb; dy text:=to_char(current_timestamp at time zone 'UTC','YYYY-MM-DD'); ts bigint:=floor(extract(epoch from clock_timestamp())*1000)::bigint; opid uuid:='00000000-0000-4000-8000-000000000001';
begin
 p:=public.booksty_web_normal_pet(jsonb_build_object('name','Smoke test','speciesId','ice','createdAt',1000,'xp',0,'accessories','[]'::jsonb,'equipped','[]'::jsonb));
 b:=jsonb_build_object('id','00000000-0000-4000-8000-000000000002','title','Test book','author','Test','pages',715,'paperPages',0,'readerPages',0,'phonePages',0,'status','reading','progress',0,'baseFraction',0,'readingHistory','','completionRewarded',false,'updatedAt',1000);
 a:=jsonb_build_object('action','position','expected',0,'target',10,'device','paper','day',dy,'species','ice','petCreatedAt',1000,'seconds',0);
 result:=public.booksty_web_apply_pages(b,p,a,opid,ts);
 if (result->'pet'->>'xp')::integer<>30 or public.booksty_web_position(result->'book','paper')<>10 or (result->'book'->>'progress')::integer<>10 then raise exception 'BOOKSTY_TEST_PAPER_FAILED'; end if;
 s:=jsonb_build_object('books',jsonb_build_array(result->'book'),'pet',result->'pet'); summary:=public.booksty_web_summary(s);
 if (summary->>'pages')::bigint<>10 or (summary->>'reading_seconds')::bigint<>1200 or (summary->>'total_xp')::bigint<>30 then raise exception 'BOOKSTY_TEST_SUMMARY_FAILED'; end if;
 result:=public.booksty_web_apply_pages(result->'book',result->'pet',a||jsonb_build_object('expected',10,'target',5),opid,ts);
 if (result->'pet'->>'xp')::integer<>15 or public.booksty_web_position(result->'book','paper')<>5 then raise exception 'BOOKSTY_TEST_CORRECTION_FAILED'; end if;
 b:=b||jsonb_build_object('pages',1800,'readerPages',1800,'phonePages',2000);
 result:=public.booksty_web_apply_pages(b,p,a||jsonb_build_object('device','phone','target',100,'seconds',600),opid,ts);
 if (result->'pet'->>'xp')::integer<>90 or public.booksty_web_position(result->'book','reader')<>90 then raise exception 'BOOKSTY_TEST_ELECTRONIC_FAILED'; end if;
 summary:=public.booksty_web_summary(jsonb_build_object('books',jsonb_build_array(result->'book'),'pet',result->'pet'));
 if (summary->>'reading_seconds')::bigint<>600 then raise exception 'BOOKSTY_TEST_TIMER_FAILED'; end if;
 b:=b||jsonb_build_object('pages',10,'readerPages',0,'phonePages',0);
 result:=public.booksty_web_apply_pages(b,p,a,opid,ts);
 if (result->'pet'->>'xp')::integer<>55 or result->'book'->>'status'<>'read' then raise exception 'BOOKSTY_TEST_COMPLETION_FAILED'; end if;
 result:=public.booksty_web_apply_pages(result->'book',result->'pet',a||jsonb_build_object('expected',10,'target',9),opid,ts);
 if (result->'pet'->>'xp')::integer<>27 or result->'book'->>'status'<>'reading' then raise exception 'BOOKSTY_TEST_COMPLETION_CORRECTION_FAILED'; end if;
 if has_function_privilege('anon','public.booksty_web_command(uuid,text,uuid,bigint,bigint,jsonb)','execute') or not has_function_privilege('authenticated','public.booksty_web_command(uuid,text,uuid,bigint,bigint,jsonb)','execute') or has_function_privilege('authenticated','public.booksty_web_adjust(jsonb,text,bigint)','execute') then raise exception 'BOOKSTY_TEST_PERMISSIONS_FAILED'; end if;
end $$;
notify pgrst,'reload schema';
commit;
