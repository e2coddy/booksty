-- Booksty 3.0.1 FIX (2026-12-12): ordered physical bookshelf layout, stored separately from book metadata.
-- Requires the 3.0 child-mode migration. Does not touch books, pages, pets or XP.
BEGIN;
ALTER TABLE public.booksty_v2_preferences DROP CONSTRAINT IF EXISTS booksty_v2_preferences_pref_key_check;
ALTER TABLE public.booksty_v2_preferences ADD CONSTRAINT booksty_v2_preferences_pref_key_check
  CHECK(pref_key IN ('goals','furniture','palette','dark','seen','child','shelves'));
create or replace function public.booksty_v2_pref_put(p_key text,p_value jsonb,p_expected bigint) returns bigint
language plpgsql security definer set search_path='' as $$
declare u uuid:=auth.uid(); old public.booksty_v2_preferences%rowtype; r bigint; s jsonb; e jsonb; shelf_names text[]:='{}'; shelf_ids text[]:='{}'; seen_books text[]:='{}'; sid text; shelfname text; bid text;
begin
 -- Check required arguments separately from the size rule to avoid a CASE expression
 -- inside the PL/pgSQL IF condition (which caused 42601 during compilation).
 if u is null or p_expected is null or p_expected < 0 or p_value is null
    or p_key is null or p_key not in ('goals','furniture','palette','dark','child','shelves') then
  raise exception 'INVALID_PREFERENCE';
 end if;
 if (p_key = 'shelves' and length(p_value::text) > 150000)
    or (p_key <> 'shelves' and length(p_value::text) > 4000) then
  raise exception 'INVALID_PREFERENCE';
 end if;
 case p_key
 when 'goals' then
  if jsonb_typeof(p_value)<>'object' or coalesce(p_value->>'daily','') !~ '^[0-9]{1,6}$' or coalesce(p_value->>'annual','') !~ '^[0-9]{1,6}$' then raise exception 'INVALID_PREFERENCE'; end if;
  if (p_value->>'daily')::integer not between 1 and 100000 or (p_value->>'annual')::integer not between 1 and 100000 then raise exception 'INVALID_PREFERENCE'; end if;
  p_value:=jsonb_build_object('daily',(p_value->>'daily')::integer,'annual',(p_value->>'annual')::integer);
 when 'palette' then if jsonb_typeof(p_value)<>'string' or (p_value#>>'{}') not in ('auto','lavender','rose','phoenix','unicorn','griffin','ice','chimera','kitsune','leviathan','wyvern','pegasus') then raise exception 'INVALID_PREFERENCE'; end if;
 when 'dark' then if jsonb_typeof(p_value)<>'boolean' then raise exception 'INVALID_PREFERENCE'; end if;
 when 'child' then if jsonb_typeof(p_value)<>'boolean' then raise exception 'INVALID_PREFERENCE'; end if;
 when 'shelves' then
  if jsonb_typeof(p_value)<>'object' or p_value->>'version'<>'1' or jsonb_typeof(p_value->'shelves')<>'array' then raise exception 'INVALID_SHELVES'; end if;
  if jsonb_array_length(p_value->'shelves') not between 1 and 40 then raise exception 'INVALID_SHELVES'; end if;
  for s in select value from jsonb_array_elements(p_value->'shelves') loop
   if jsonb_typeof(s)<>'object' or jsonb_typeof(s->'books')<>'array' then raise exception 'INVALID_SHELVES'; end if;
   sid:=s->>'id'; shelfname:=btrim(s->>'name');
   if sid is null or sid !~ '^[a-zA-Z0-9_-]{1,48}$' or shelfname is null or length(shelfname) not between 1 and 64
    or sid=any(shelf_ids) or lower(shelfname)=any(shelf_names) then raise exception 'INVALID_SHELVES'; end if;
   shelf_ids:=array_append(shelf_ids,sid); shelf_names:=array_append(shelf_names,lower(shelfname));
   if jsonb_array_length(s->'books')>3000 then raise exception 'INVALID_SHELVES'; end if;
   for e in select value from jsonb_array_elements(s->'books') loop
    if jsonb_typeof(e)<>'string' then raise exception 'INVALID_SHELVES'; end if;
    bid:=e#>>'{}';
    if length(bid) not between 1 and 64 or bid=any(seen_books) then raise exception 'INVALID_SHELVES'; end if;
    seen_books:=array_append(seen_books,bid);
   end loop;
  end loop;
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
-- The existing secure preference RPC is used by Android and Web.
REVOKE ALL ON FUNCTION public.booksty_v2_pref_put(text,jsonb,bigint) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.booksty_v2_pref_put(text,jsonb,bigint) TO authenticated;
NOTIFY pgrst,'reload schema';
COMMIT;
