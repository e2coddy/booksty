-- Booksty 3.0 - enable account-wide child XP multiplier for future page entries.
-- Run after 2.1.3. No existing books, XP or history are rewritten.
BEGIN;
ALTER TABLE public.booksty_v2_preferences DROP CONSTRAINT IF EXISTS booksty_v2_preferences_pref_key_check;
ALTER TABLE public.booksty_v2_preferences ADD CONSTRAINT booksty_v2_preferences_pref_key_check
  CHECK(pref_key IN ('goals','furniture','palette','dark','seen','child'));
create or replace function public.booksty_v2_pref_put(p_key text,p_value jsonb,p_expected bigint) returns bigint
language plpgsql security definer set search_path='' as $$
declare u uuid:=auth.uid(); old public.booksty_v2_preferences%rowtype; r bigint;
begin
 if u is null or p_expected is null or p_expected<0 or p_value is null or length(p_value::text)>4000 or p_key is null or p_key not in ('goals','furniture','palette','dark','child') then raise exception 'INVALID_PREFERENCE'; end if;
 case p_key
 when 'goals' then
  if jsonb_typeof(p_value)<>'object' or coalesce(p_value->>'daily','') !~ '^[0-9]{1,6}$' or coalesce(p_value->>'annual','') !~ '^[0-9]{1,6}$' then raise exception 'INVALID_PREFERENCE'; end if;
  if (p_value->>'daily')::integer not between 1 and 100000 or (p_value->>'annual')::integer not between 1 and 100000 then raise exception 'INVALID_PREFERENCE'; end if;
  p_value:=jsonb_build_object('daily',(p_value->>'daily')::integer,'annual',(p_value->>'annual')::integer);
 when 'palette' then if jsonb_typeof(p_value)<>'string' or (p_value#>>'{}') not in ('auto','lavender','rose','phoenix','unicorn','griffin','ice','chimera','kitsune','leviathan','wyvern','pegasus') then raise exception 'INVALID_PREFERENCE'; end if;
 when 'dark' then if jsonb_typeof(p_value)<>'boolean' then raise exception 'INVALID_PREFERENCE'; end if;
 when 'child' then if jsonb_typeof(p_value)<>'boolean' then raise exception 'INVALID_PREFERENCE'; end if;
 when 'furniture' then
  if jsonb_typeof(p_value)<>'array' then raise exception 'INVALID_PREFERENCE'; end if;
  if jsonb_array_length(p_value)>12 or exists(select 1 from jsonb_array_elements_text(p_value) as e(v) where v not in ('rug','plant','shelf','lamp','window','bed','desk','fireplace','trophy','curtain','lights','moon')) then raise exception 'INVALID_PREFERENCE'; end if;
  select coalesce(jsonb_agg(x order by x),'[]'::jsonb) into p_value from (select distinct value x from jsonb_array_elements_text(p_value)) q;
 end case;
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(u::text,9));
 select * into old from public.booksty_v2_preferences where user_id=u and pref_key=p_key;
 if found then
  if old.value=p_value then return old.revision; end if;
  if old.revision<>p_expected then raise exception 'PREFERENCE_CONFLICT'; end if;
  r:=old.revision+1; update public.booksty_v2_preferences set value=p_value,revision=r where user_id=u and pref_key=p_key;
 else
  if p_expected<>0 then raise exception 'PREFERENCE_CONFLICT'; end if;
  r:=1; insert into public.booksty_v2_preferences(user_id,pref_key,value,revision) values(u,p_key,p_value,r);
 end if;
 return r;
end $$;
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
  if coalesce((select (value#>>'{}')::boolean from public.booksty_v2_preferences where user_id=auth.uid() and pref_key='child'),false) then rate:=rate*2; end if;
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
-- Explicit access for the existing authenticated RPC path.
REVOKE ALL ON FUNCTION public.booksty_v2_pref_put(text,jsonb,bigint) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.booksty_v2_pref_put(text,jsonb,bigint) TO authenticated;
NOTIFY pgrst,'reload schema';
COMMIT;
