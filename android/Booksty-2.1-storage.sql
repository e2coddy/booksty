-- Booksty 2.1: record storage and immutable private covers. Requires completed 2.0 migration.
-- Legacy archives are retained. Run as project administrator. No user books are deleted by migration.
begin;
insert into storage.buckets(id,name,public,file_size_limit,allowed_mime_types)
values ('booksty-covers-v3','booksty-covers-v3',false,26214400,array['image/jpeg','image/png','image/webp','image/gif'])
on conflict(id) do nothing;
do $$ begin
 if not exists(select 1 from storage.buckets where id='booksty-covers-v3' and not public) then raise exception 'BOOKSTY_COVER_BUCKET_MUST_BE_PRIVATE'; end if;
end $$;
drop policy if exists booksty_v3_cover_read on storage.objects;
create policy booksty_v3_cover_read on storage.objects for select to authenticated using (
 bucket_id='booksty-covers-v3' and auth.uid() is not null and name ~ ('^'||auth.uid()::text||'/[0-9a-f]{64}\.(jpg|png|webp|gif)$'));
drop policy if exists booksty_v3_cover_insert on storage.objects;
create policy booksty_v3_cover_insert on storage.objects for insert to authenticated with check (
 bucket_id='booksty-covers-v3' and auth.uid() is not null and name ~ ('^'||auth.uid()::text||'/[0-9a-f]{64}\.(jpg|png|webp|gif)$'));
-- Additional restrictive policies prevent other broad Storage policies from exposing this bucket.
drop policy if exists booksty_v3_cover_private on storage.objects;
create policy booksty_v3_cover_private on storage.objects as restrictive for select to public using (
 bucket_id<>'booksty-covers-v3' or (auth.uid() is not null and name ~ ('^'||auth.uid()::text||'/[0-9a-f]{64}\.(jpg|png|webp|gif)$')));
drop policy if exists booksty_v3_cover_insert_scope on storage.objects;
create policy booksty_v3_cover_insert_scope on storage.objects as restrictive for insert to public with check (
 bucket_id<>'booksty-covers-v3' or (auth.uid() is not null and name ~ ('^'||auth.uid()::text||'/[0-9a-f]{64}\.(jpg|png|webp|gif)$')));
drop policy if exists booksty_v3_cover_immutable_update on storage.objects;
create policy booksty_v3_cover_immutable_update on storage.objects as restrictive for update to public using (bucket_id<>'booksty-covers-v3') with check (bucket_id<>'booksty-covers-v3');
drop policy if exists booksty_v3_cover_immutable_delete on storage.objects;
create policy booksty_v3_cover_immutable_delete on storage.objects as restrictive for delete to public using (bucket_id<>'booksty-covers-v3');
-- Immutable objects may be referenced by previous versions and backups.
create table if not exists public.booksty_v3_head (
 user_id uuid primary key references auth.users(id) on delete cascade,
 revision bigint not null check(revision>0), digest text not null, device_id uuid not null,
 meta jsonb not null, updated_at timestamptz not null default now()
);
create table if not exists public.booksty_v3_books (
 user_id uuid not null references auth.users(id) on delete cascade,
 book_id text not null, value jsonb not null, primary key(user_id,book_id)
);
create table if not exists public.booksty_v3_previous (
 user_id uuid primary key references auth.users(id) on delete cascade, snapshot jsonb not null
);
create table if not exists public.booksty_v3_conflicts (
 user_id uuid primary key references auth.users(id) on delete cascade,
 local_snapshot jsonb not null, cloud_snapshot jsonb not null, created_at timestamptz not null default now()
);
create table if not exists public.booksty_v3_backups (
 id uuid primary key default gen_random_uuid(), user_id uuid not null references auth.users(id) on delete cascade,
 created_at timestamptz not null default now(), snapshot jsonb not null
);
create index if not exists booksty_v3_backups_owner on public.booksty_v3_backups(user_id,created_at desc,id desc);
alter table public.booksty_v3_head enable row level security;
alter table public.booksty_v3_books enable row level security;
alter table public.booksty_v3_previous enable row level security;
alter table public.booksty_v3_conflicts enable row level security;
alter table public.booksty_v3_backups enable row level security;
revoke all on public.booksty_v3_head, public.booksty_v3_books, public.booksty_v3_previous, public.booksty_v3_conflicts, public.booksty_v3_backups from public,anon,authenticated;
-- Internal helpers. Account identity is always derived from auth.uid() or a verified server request.
create or replace function public.booksty_v3_current(p_user uuid) returns jsonb language sql stable security definer set search_path='' as $$
 select coalesce((select jsonb_build_object('revision',h.revision,'digest',h.digest,'updated_at',h.updated_at,'device_id',h.device_id,'engine',3,
 'state',h.meta||jsonb_build_object('books',coalesce((select jsonb_agg(b.value order by b.book_id) from public.booksty_v3_books b where b.user_id=h.user_id),'[]'::jsonb))) from public.booksty_v3_head h where h.user_id=p_user),
 (select jsonb_build_object('revision',l.revision,'digest',l.digest,'updated_at',l.updated_at,'device_id',l.device_id,'engine',l.engine,'payload',l.payload) from public.booksty_live_library l where l.user_id=p_user),jsonb_build_object('revision',0,'engine',3));
$$;
create or replace function public.booksty_v3_info() returns jsonb language sql stable security definer set search_path='' as $$
 select (coalesce((select jsonb_build_object('revision',revision,'digest',digest,'updated_at',updated_at,'device_id',device_id,'engine',3) from public.booksty_v3_head where user_id=auth.uid()),
 (select jsonb_build_object('revision',revision,'digest',digest,'updated_at',updated_at,'device_id',device_id,'engine',engine) from public.booksty_live_library where user_id=auth.uid()),jsonb_build_object('revision',0,'engine',3)))||
 jsonb_build_object('command',(select jsonb_build_object('id',r.id,'status','applied','revision',r.revision) from public.booksty_v2_receipts r where r.user_id=auth.uid() order by r.revision desc limit 1)) where auth.uid() is not null;
$$;
create or replace function public.booksty_v3_get() returns jsonb language sql stable security definer set search_path='' as $$
 select public.booksty_v3_current(auth.uid()) where auth.uid() is not null;
$$;
create or replace function public.booksty_v3_previous_get() returns jsonb language sql stable security definer set search_path='' as $$
 select coalesce((select snapshot from public.booksty_v3_previous where user_id=auth.uid()),(select jsonb_build_object('revision',revision,'digest',digest,'updated_at',updated_at,'payload',payload) from public.booksty_v2_previous where user_id=auth.uid())) where auth.uid() is not null;
$$;
create or replace function public.booksty_v3_validate(p_user uuid,p_state jsonb) returns void language plpgsql security definer set search_path='' as $$
declare b jsonb; cover text; cover_file text;
begin
 if p_user is null or p_state is null or jsonb_typeof(p_state) is distinct from 'object' or p_state->>'format' is distinct from 'booknest-backup' or p_state->>'version' is distinct from '5' or jsonb_typeof(p_state->'books') is distinct from 'array' or jsonb_typeof(p_state->'pet') is distinct from 'object' then raise exception 'INVALID_SNAPSHOT'; end if;
 -- Metadata only; a safety ceiling, not a limit on the sum of cover sizes.
 if octet_length(p_state::text)>16777216 or jsonb_array_length(p_state->'books')>10000 then raise exception 'METADATA_TOO_LARGE'; end if;
 if exists(select 1 from jsonb_array_elements(p_state->'books') x where jsonb_typeof(x) is distinct from 'object' or coalesce(x->>'id','') !~ '^[A-Za-z0-9_-]{1,128}$' or jsonb_typeof(x->'title') is distinct from 'string' or nullif(x->>'cover','') is not null) then raise exception 'INVALID_BOOK'; end if;
 if (select count(distinct x->>'id') from jsonb_array_elements(p_state->'books') x)<>jsonb_array_length(p_state->'books') then raise exception 'DUPLICATE_BOOK'; end if;
 for b in select value from jsonb_array_elements(p_state->'books') loop
  cover:=nullif(b->>'coverObject',''); cover_file:=nullif(b->>'coverFile','');
  if (cover is null)<>(cover_file is null) then raise exception 'INVALID_COVER_REFERENCE'; end if;
  if cover is not null then
   if cover !~ '^[0-9a-f]{64}\.(jpg|png|webp|gif)$' or cover_file !~ '^covers/[A-Za-z0-9_-]+\.(jpg|jpeg|png|webp|gif)$' then raise exception 'INVALID_COVER_REFERENCE'; end if;
   if not exists(select 1 from storage.objects o where o.bucket_id='booksty-covers-v3' and o.name=p_user::text||'/'||cover) then raise exception 'COVER_NOT_UPLOADED'; end if;
  end if;
 end loop;
end $$;
create or replace function public.booksty_v3_missing_covers(p_objects text[]) returns jsonb language plpgsql stable security definer set search_path='' as $$
declare u uuid:=auth.uid();
begin
 if u is null or p_objects is null or cardinality(p_objects)>10000 or exists(select 1 from unnest(p_objects) x where x is null or x !~ '^[0-9a-f]{64}\.(jpg|png|webp|gif)$') then raise exception 'INVALID_COVER_REFERENCE'; end if;
 return coalesce((select jsonb_agg(x) from (select distinct x from unnest(p_objects) x where not exists(select 1 from storage.objects o where o.bucket_id='booksty-covers-v3' and o.name=u::text||'/'||x)) m),'[]'::jsonb);
end $$;
create or replace function public.booksty_v3_write(p_user uuid,p_writer uuid,p_expected bigint,p_digest text,p_state jsonb,p_summary jsonb) returns bigint language plpgsql security definer set search_path='' as $$
declare old jsonb; next_rev bigint;
begin
 if p_user is null or p_writer is null or p_expected is null or p_expected<0 or p_digest is null or p_digest !~ '^[0-9a-f]{64}$' then raise exception 'INVALID_SNAPSHOT'; end if;
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(p_user::text,8));
 old:=public.booksty_v3_current(p_user);
 if (old->>'revision')::bigint is distinct from p_expected then raise exception 'LIVE_REVISION_CONFLICT'; end if;
 perform public.booksty_v3_validate(p_user,p_state);
 if old->>'engine'='3' and old->>'digest'=p_digest then return p_expected; end if;
 -- An existing ID must be retained, including tombstones. Refuse silent deletion caused by incomplete clients.
 if old->>'engine'='3' and exists(select 1 from public.booksty_v3_books b where b.user_id=p_user and not exists(select 1 from jsonb_array_elements(p_state->'books') x where x->>'id'=b.book_id)) then raise exception 'MISSING_BOOK_RECORD'; end if;
 if p_expected>0 then
  insert into public.booksty_v3_previous(user_id,snapshot) values(p_user,old) on conflict(user_id) do update set snapshot=excluded.snapshot;
 end if;
 next_rev:=p_expected+1;
 insert into public.booksty_v3_head(user_id,revision,digest,device_id,meta) values(p_user,next_rev,p_digest,p_writer,p_state-'books')
 on conflict(user_id) do update set revision=excluded.revision,digest=excluded.digest,device_id=excluded.device_id,meta=excluded.meta,updated_at=now();
 -- Individual records are written only if changed; tombstones are retained in the supplied state.
 insert into public.booksty_v3_books(user_id,book_id,value) select p_user,x->>'id',x from jsonb_array_elements(p_state->'books') x
 on conflict(user_id,book_id) do update set value=excluded.value where booksty_v3_books.value is distinct from excluded.value;
 perform public.booksty_v2_update_social(p_user,p_summary);
 return next_rev;
end $$;
create or replace function public.booksty_v3_android_commit(p_writer uuid,p_expected bigint,p_digest text,p_state jsonb,p_summary jsonb) returns bigint language plpgsql security definer set search_path='' as $$
begin
 if auth.uid() is null then raise exception 'AUTH_REQUIRED'; end if;
 return public.booksty_v3_write(auth.uid(),p_writer,p_expected,p_digest,p_state,p_summary);
end $$;
create or replace function public.booksty_v3_server_read(p_user uuid,p_id uuid) returns jsonb language sql stable security definer set search_path='' as $$
 select public.booksty_v3_current(p_user)||jsonb_build_object('receipt',(select revision from public.booksty_v2_receipts where user_id=p_user and id=p_id),'gifts',coalesce((select jsonb_agg(accessory) from public.user_accessories where user_id=p_user),'[]'::jsonb));
$$;
create or replace function public.booksty_v3_server_commit(p_user uuid,p_id uuid,p_expected bigint,p_digest text,p_state jsonb,p_summary jsonb) returns bigint language plpgsql security definer set search_path='' as $$
declare rev bigint;
begin
 if p_user is null or p_id is null then raise exception 'INVALID_COMMAND'; end if;
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(p_user::text,8));
 select revision into rev from public.booksty_v2_receipts where user_id=p_user and id=p_id;
 if found then return rev; end if;
 rev:=public.booksty_v3_write(p_user,'00000000-0000-0000-0000-000000000001'::uuid,p_expected,p_digest,p_state,p_summary);
 insert into public.booksty_v2_receipts(user_id,id,revision) values(p_user,p_id,rev);
 return rev;
end $$;
create or replace function public.booksty_v3_conflict_save(p_expected bigint,p_local jsonb) returns boolean language plpgsql security definer set search_path='' as $$
declare u uuid:=auth.uid(); cloud jsonb;
begin
 if u is null then raise exception 'AUTH_REQUIRED'; end if;
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(u::text,8));
 cloud:=public.booksty_v3_current(u);
 if (cloud->>'revision')::bigint is distinct from p_expected or p_expected<=0 then raise exception 'LIVE_REVISION_CONFLICT'; end if;
 perform public.booksty_v3_validate(u,p_local);
 insert into public.booksty_v3_conflicts(user_id,local_snapshot,cloud_snapshot) values(u,jsonb_build_object('state',p_local),cloud)
 on conflict(user_id) do update set local_snapshot=excluded.local_snapshot,cloud_snapshot=excluded.cloud_snapshot,created_at=now();
 return true;
end $$;
create or replace function public.booksty_v3_conflict_get(p_side text) returns jsonb language sql stable security definer set search_path='' as $$
 select coalesce((select case p_side when 'local' then local_snapshot when 'cloud' then cloud_snapshot end from public.booksty_v3_conflicts where user_id=auth.uid()),(select jsonb_build_object('payload',case p_side when 'local' then local_payload when 'cloud' then cloud_payload end) from public.booksty_v2_conflicts where user_id=auth.uid())) where auth.uid() is not null;
$$;
-- Optional backups use the same metadata/cover references. Legacy backups remain readable.
create or replace function public.booksty_v3_backup_save(p_state jsonb default null) returns uuid language plpgsql security definer set search_path='' as $$
declare u uuid:=auth.uid(); s jsonb; new_id uuid;
begin
 if u is null then raise exception 'AUTH_REQUIRED'; end if;
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(u::text,0));
 if p_state is null then s:=public.booksty_v3_current(u); if (s->>'revision')::bigint=0 then raise exception 'LIBRARY_NOT_INITIALIZED'; end if;
 else perform public.booksty_v3_validate(u,p_state); s:=jsonb_build_object('state',p_state); end if;
 insert into public.booksty_v3_backups(user_id,snapshot) values(u,s) returning id into new_id;
 -- Retain three new-format copies. Never prune older-format backups during migration.
 delete from public.booksty_v3_backups b where b.user_id=u and b.id in (select x.id from public.booksty_v3_backups x where x.user_id=u order by x.created_at desc,x.id desc offset 3);
 return new_id;
end $$;
create or replace function public.booksty_v3_backup_list() returns table(id uuid,created_at timestamptz,encoded_size integer) language sql stable security definer set search_path='' as $$
 select u.id,u.created_at,u.encoded_size from (select b.id,b.created_at,length(b.snapshot::text) as encoded_size from public.booksty_v3_backups b where b.user_id=auth.uid()
 union all select b.id,b.created_at,length(b.payload) from public.booksty_cloud_backups b where b.user_id=auth.uid()) u order by u.created_at desc,u.id desc;
$$;
create or replace function public.booksty_v3_backup_read(p_user uuid,p_backup uuid) returns jsonb language sql stable security definer set search_path='' as $$
 select coalesce((select snapshot from public.booksty_v3_backups where user_id=p_user and id=p_backup),(select jsonb_build_object('payload',payload) from public.booksty_cloud_backups where user_id=p_user and id=p_backup));
$$;
create or replace function public.booksty_v3_backup_get(p_backup uuid) returns jsonb language sql stable security definer set search_path='' as $$
 select public.booksty_v3_backup_read(auth.uid(),p_backup) where auth.uid() is not null;
$$;
revoke all on function public.booksty_v3_current(uuid),public.booksty_v3_validate(uuid,jsonb),public.booksty_v3_write(uuid,uuid,bigint,text,jsonb,jsonb),public.booksty_v3_backup_read(uuid,uuid) from public,anon,authenticated;
revoke all on function public.booksty_v3_server_read(uuid,uuid),public.booksty_v3_server_commit(uuid,uuid,bigint,text,jsonb,jsonb) from public,anon,authenticated;
grant execute on function public.booksty_v3_server_read(uuid,uuid),public.booksty_v3_server_commit(uuid,uuid,bigint,text,jsonb,jsonb),public.booksty_v3_backup_read(uuid,uuid) to service_role;
revoke all on function public.booksty_v3_info(),public.booksty_v3_get(),public.booksty_v3_previous_get(),public.booksty_v3_missing_covers(text[]),public.booksty_v3_android_commit(uuid,bigint,text,jsonb,jsonb),public.booksty_v3_conflict_save(bigint,jsonb),public.booksty_v3_conflict_get(text),public.booksty_v3_backup_save(jsonb),public.booksty_v3_backup_list(),public.booksty_v3_backup_get(uuid) from public,anon;
grant execute on function public.booksty_v3_info(),public.booksty_v3_get(),public.booksty_v3_previous_get(),public.booksty_v3_missing_covers(text[]),public.booksty_v3_android_commit(uuid,bigint,text,jsonb,jsonb),public.booksty_v3_conflict_save(bigint,jsonb),public.booksty_v3_conflict_get(text),public.booksty_v3_backup_save(jsonb),public.booksty_v3_backup_list(),public.booksty_v3_backup_get(uuid) to authenticated;
-- Stop stale clients from reading a frozen v2 library or overwriting newer v3 records.
revoke execute on function public.booksty_v2_info(),public.booksty_v2_get(),public.booksty_v2_previous_get(),public.booksty_v2_android_commit(uuid,bigint,text,text,jsonb),public.booksty_v2_conflict_save(bigint,text) from public,anon,authenticated;
revoke execute on function public.booksty_v2_server_read(uuid,uuid),public.booksty_v2_server_commit(uuid,uuid,bigint,text,text,jsonb) from public,anon,authenticated,service_role;
notify pgrst,'reload schema';
commit;
