-- Existing Booksty schema 01-04 required. Atomic cumulative migration 05-12.
begin;
-- Run once before saving avatars in Booksty 1.6. Safe to repeat.
alter table public.profiles add column if not exists avatar_id text not null default 'lavender';
do $$ begin
  if not exists (select 1 from pg_constraint where conname='booksty_avatar_valid' and conrelid='public.profiles'::regclass) then
    alter table public.profiles add constraint booksty_avatar_valid check (avatar_id in ('lavender','rose','phoenix','unicorn','griffin','ice','chimera','kitsune','leviathan','wyvern','pegasus'));
  end if;
end $$;
grant update(avatar_id) on public.profiles to authenticated;
-- Existing profile_update RLS policy restricts updates to the owner.
notify pgrst, 'reload schema';

-- Keep corrected archived pet XP visible to friends. Existing collection rows keep 30000.
alter table public.pet_collection add column if not exists xp integer not null default 30000 check (xp between 0 and 30000);
-- Polling snapshot: one request instead of six. SECURITY INVOKER preserves existing RLS.
create or replace function public.booksty_notification_snapshot()
returns jsonb language sql stable security invoker set search_path = public as $$
 select jsonb_build_object(
  'friendships', coalesce((select jsonb_agg(jsonb_build_object('requester',requester,'recipient',recipient,'status',status)) from public.friendships where auth.uid() in (requester,recipient)), '[]'::jsonb),
  'marathon_members', coalesce((select jsonb_agg(jsonb_build_object('marathon_id',marathon_id,'user_id',user_id,'status',status)) from public.marathon_members where user_id=auth.uid()), '[]'::jsonb),
  'gifts', coalesce((select jsonb_agg(jsonb_build_object('id',id)) from public.gifts where recipient=auth.uid()), '[]'::jsonb),
  'recommendations', coalesce((select jsonb_agg(jsonb_build_object('id',id)) from public.recommendations where recipient=auth.uid()), '[]'::jsonb),
  'pet_reactions', coalesce((select jsonb_agg(jsonb_build_object('sender',sender,'reaction',reaction)) from public.pet_reactions where recipient=auth.uid()), '[]'::jsonb),
  'user_accessories', coalesce((select jsonb_agg(jsonb_build_object('accessory',accessory)) from public.user_accessories where user_id=auth.uid()), '[]'::jsonb)
 );
$$;
revoke all on function public.booksty_notification_snapshot() from public, anon;
grant execute on function public.booksty_notification_snapshot() to authenticated;
notify pgrst, 'reload schema';
-- Booksty 1.7: private, versioned cloud backups. Run after scripts 01-05.
-- No modifications to existing books, profiles, pets or social tables.
create table if not exists public.booksty_cloud_backups (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  created_at timestamptz not null default now(),
  payload text not null check (length(payload) between 1 and 8388608)
);
create index if not exists booksty_cloud_backups_owner_idx
  on public.booksty_cloud_backups(user_id, created_at desc, id desc);
alter table public.booksty_cloud_backups enable row level security;
revoke all on public.booksty_cloud_backups from public, anon, authenticated;
-- Only scoped RPCs may access this table. Each authenticates via auth.uid().
create or replace function public.booksty_backup_save(zip_base64 text)
returns uuid language plpgsql security definer set search_path = '' as $$
declare owner_id uuid := auth.uid(); new_id uuid;
begin
  if owner_id is null then raise exception 'Authentication required'; end if;
  if zip_base64 is null or length(zip_base64) not between 1 and 8388608 then raise exception 'Backup too large or empty'; end if;
  perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(owner_id::text, 0));
  insert into public.booksty_cloud_backups(user_id,payload) values(owner_id,zip_base64) returning id into new_id;
  -- Keep three newest copies. No in-place overwrite.
  delete from public.booksty_cloud_backups b where b.user_id=owner_id and b.id in (
    select x.id from public.booksty_cloud_backups x where x.user_id=owner_id order by x.created_at desc,x.id desc offset 3
  );
  return new_id;
end $$;
create or replace function public.booksty_backup_list()
returns table(id uuid, created_at timestamptz, encoded_size integer)
language sql stable security definer set search_path = '' as $$
  select b.id,b.created_at,length(b.payload) from public.booksty_cloud_backups b
  where auth.uid() is not null and b.user_id=auth.uid() order by b.created_at desc,b.id desc;
$$;
create or replace function public.booksty_backup_get(backup_id uuid)
returns text language sql stable security definer set search_path = '' as $$
  select b.payload from public.booksty_cloud_backups b where auth.uid() is not null and b.user_id=auth.uid() and b.id=backup_id;
$$;
revoke all on function public.booksty_backup_save(text) from public, anon;
revoke all on function public.booksty_backup_list() from public, anon;
revoke all on function public.booksty_backup_get(uuid) from public, anon;
grant execute on function public.booksty_backup_save(text) to authenticated;
grant execute on function public.booksty_backup_list() to authenticated;
grant execute on function public.booksty_backup_get(uuid) to authenticated;
-- Optional values: NULL means the user's older app has not published these metrics yet.
alter table public.reading_stats add column if not exists total_xp bigint check(total_xp>=0);
alter table public.reading_stats add column if not exists reading_seconds bigint check(reading_seconds>=0);
-- Booksty 1.7.3: server-only daily quota for Google Books. No library data is modified.
create table if not exists public.booksty_books_quota (
  day date not null,
  bucket text not null,
  requests integer not null default 0 check (requests >= 0),
  primary key(day, bucket)
);
alter table public.booksty_books_quota enable row level security;
revoke all on public.booksty_books_quota from public, anon, authenticated;

create or replace function public.booksty_books_take_quota(p_user uuid)
returns boolean
language plpgsql security definer set search_path = ''
as $$
declare
  today date := (now() at time zone 'UTC')::date;
  global_count integer;
  user_count integer;
begin
  if p_user is null then return false; end if;
  insert into public.booksty_books_quota(day,bucket) values(today,'global') on conflict do nothing;
  -- Serialize reservations across all users, including simultaneous requests.
  select requests into global_count from public.booksty_books_quota where day=today and bucket='global' for update;
  if global_count >= 800 then return false; end if;
  insert into public.booksty_books_quota(day,bucket) values(today,p_user::text) on conflict do nothing;
  select requests into user_count from public.booksty_books_quota where day=today and bucket=p_user::text;
  if user_count >= 40 then return false; end if;
  update public.booksty_books_quota set requests=requests+1 where day=today and bucket in ('global',p_user::text);
  return true;
end;
$$;
revoke all on function public.booksty_books_take_quota(uuid) from public, anon, authenticated;
grant execute on function public.booksty_books_take_quota(uuid) to service_role;
-- Booksty 1.8: automatic Android -> Web publishing and queued Web reading updates.
-- Independent of manual backups. Run once in Supabase SQL Editor.
create table if not exists public.booksty_live_library (
 user_id uuid primary key references auth.users(id) on delete cascade,
 device_id uuid not null, revision bigint not null check(revision>0),
 digest text not null check(length(digest)=64),
 payload text not null check(length(payload) between 1 and 8388608),
 updated_at timestamptz not null default now()
);
create table if not exists public.booksty_live_commands (
 id uuid primary key default gen_random_uuid(),
 user_id uuid not null references auth.users(id) on delete cascade,
 revision bigint not null, book_id text not null check(length(book_id) between 1 and 128),
 book_updated_at bigint not null, device text not null check(device in ('paper','reader','phone')),
 expected_position integer not null check(expected_position>=0),
 target_position integer not null check(target_position>expected_position and target_position<=10000000),
 reading_day date not null, pet_species text not null check(length(pet_species)<=64),
 status text not null default 'pending' check(status in ('pending','applied','conflict')),
 created_at timestamptz not null default now(), finished_at timestamptz
);
create unique index if not exists booksty_live_one_pending on public.booksty_live_commands(user_id) where status='pending';
create index if not exists booksty_live_cmd_user on public.booksty_live_commands(user_id,created_at desc);
alter table public.booksty_live_library enable row level security;
alter table public.booksty_live_commands enable row level security;
revoke all on public.booksty_live_library,public.booksty_live_commands from public,anon,authenticated;
create or replace function public.booksty_live_info() returns jsonb language sql stable security definer set search_path='' as $$
 select jsonb_build_object('revision',coalesce(l.revision,0),'digest',l.digest,'updated_at',l.updated_at,'device_id',l.device_id,
 'command',(select to_jsonb(c)-'user_id' from public.booksty_live_commands c where c.user_id=auth.uid() order by c.created_at desc,c.id desc limit 1))
 from (select auth.uid() as uid) u left join public.booksty_live_library l on l.user_id=u.uid where u.uid is not null;
$$;
create or replace function public.booksty_live_get() returns jsonb language sql stable security definer set search_path='' as $$
 select jsonb_build_object('revision',revision,'updated_at',updated_at,'payload',payload) from public.booksty_live_library where user_id=auth.uid();
$$;
create or replace function public.booksty_live_publish(writer uuid, expected_revision bigint, content_digest text, zip_base64 text) returns bigint
language plpgsql security definer set search_path='' as $$
declare u uuid:=auth.uid(); old public.booksty_live_library%rowtype; next_rev bigint;
begin
 if u is null or writer is null then raise exception 'Authentication required'; end if;
 if content_digest is null or content_digest !~ '^[a-f0-9]{64}$' or zip_base64 is null or length(zip_base64) not between 1 and 8388608 then raise exception 'Invalid snapshot'; end if;
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(u::text,8));
 select * into old from public.booksty_live_library where user_id=u;
 if found then
  if old.device_id<>writer then raise exception 'LIVE_OTHER_DEVICE'; end if;
  if old.digest=content_digest then return old.revision; end if;
  if old.revision is distinct from expected_revision then raise exception 'LIVE_REVISION_CONFLICT'; end if;
  next_rev:=old.revision+1;
  update public.booksty_live_library set revision=next_rev,digest=content_digest,payload=zip_base64,updated_at=now() where user_id=u;
 else
  if expected_revision is distinct from 0::bigint then raise exception 'LIVE_REVISION_CONFLICT'; end if;
  next_rev:=1;
  insert into public.booksty_live_library(user_id,device_id,revision,digest,payload) values(u,writer,next_rev,content_digest,zip_base64);
 end if;
 return next_rev;
end $$;
create or replace function public.booksty_live_enqueue(snapshot_revision bigint, target_book text, book_version bigint, reading_device text, from_position integer, to_position integer, entry_day date, species text) returns uuid
language plpgsql security definer set search_path='' as $$
declare u uuid:=auth.uid(); rev bigint; cmd uuid;
begin
 if u is null then raise exception 'Authentication required'; end if;
 if entry_day is null or entry_day < current_date-1 or entry_day > current_date+1 then raise exception 'Invalid reading date'; end if;
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(u::text,8));
 select revision into rev from public.booksty_live_library where user_id=u;
 if rev is null or rev is distinct from snapshot_revision then raise exception 'LIVE_REVISION_CONFLICT'; end if;
 if exists(select 1 from public.booksty_live_commands where user_id=u and status='pending') then raise exception 'LIVE_PENDING'; end if;
 insert into public.booksty_live_commands(user_id,revision,book_id,book_updated_at,device,expected_position,target_position,reading_day,pet_species)
 values(u,rev,target_book,book_version,reading_device,from_position,to_position,entry_day,species) returning id into cmd;
 return cmd;
end $$;
create or replace function public.booksty_live_finish(writer uuid, command_id uuid, outcome text) returns boolean
language plpgsql security definer set search_path='' as $$
declare u uuid:=auth.uid();
begin
 if u is null or outcome is null or outcome not in ('applied','conflict') then raise exception 'Invalid outcome'; end if;
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(u::text,8));
 if not exists(select 1 from public.booksty_live_library where user_id=u and device_id=writer) then raise exception 'LIVE_OTHER_DEVICE'; end if;
 update public.booksty_live_commands set status=outcome,finished_at=now() where id=command_id and user_id=u and status='pending';
 return found;
end $$;
revoke all on function public.booksty_live_info(),public.booksty_live_get(),public.booksty_live_publish(uuid,bigint,text,text),public.booksty_live_enqueue(bigint,text,bigint,text,integer,integer,date,text),public.booksty_live_finish(uuid,uuid,text) from public,anon;
grant execute on function public.booksty_live_info(),public.booksty_live_get(),public.booksty_live_publish(uuid,bigint,text,text),public.booksty_live_enqueue(bigint,text,bigint,text,integer,integer,date,text),public.booksty_live_finish(uuid,uuid,text) to authenticated;
-- Requires migration 08. Install Android 1.8.1 before submitting new command types.
alter table public.booksty_live_commands add column if not exists kind text not null default 'position' check(kind in ('position','book'));
alter table public.booksty_live_commands add column if not exists book_payload jsonb;
create or replace function public.booksty_live_enqueue_book(snapshot_revision bigint, target_book text, book_version bigint, payload jsonb) returns uuid
language plpgsql security definer set search_path='' as $$
declare u uuid:=auth.uid(); rev bigint; cmd uuid;
begin
 if u is null then raise exception 'Authentication required'; end if;
 if target_book is null or target_book !~ '^[a-fA-F0-9-]{36}$' or book_version is null or book_version < 0 or payload is null or jsonb_typeof(payload) <> 'object' or length(payload::text)>32000 then raise exception 'Invalid book'; end if;
 if payload->>'action' is null or payload->>'action' not in ('save','favorite','delete') then raise exception 'Invalid action'; end if;
 if book_version=0 and payload->>'action'<>'save' then raise exception 'Invalid new book'; end if;
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(u::text,8));
 select revision into rev from public.booksty_live_library where user_id=u;
 if rev is null or rev is distinct from snapshot_revision then raise exception 'LIVE_REVISION_CONFLICT'; end if;
 if exists(select 1 from public.booksty_live_commands where user_id=u and status='pending') then raise exception 'LIVE_PENDING'; end if;
 insert into public.booksty_live_commands(user_id,revision,book_id,book_updated_at,device,expected_position,target_position,reading_day,pet_species,kind,book_payload)
 values(u,rev,target_book,book_version,'paper',0,1,current_date,'','book',payload) returning id into cmd;
 return cmd;
end $$;
revoke all on function public.booksty_live_enqueue_book(bigint,text,bigint,jsonb) from public,anon;
grant execute on function public.booksty_live_enqueue_book(bigint,text,bigint,jsonb) to authenticated;
-- Atomic marathon creation. Only accepted friends may be invited.
create or replace function public.booksty_web_create_marathon(p_title text,p_goal integer,p_invites uuid[]) returns uuid
language plpgsql security definer set search_path='' as $$
declare u uuid:=auth.uid(); m uuid; f uuid;
begin
 if u is null or p_title is null or length(btrim(p_title)) not between 1 and 200 or p_goal is null or p_goal not between 1 and 1000000 or coalesce(cardinality(p_invites),0)>50 then raise exception 'Invalid marathon'; end if;
 foreach f in array coalesce(p_invites,'{}'::uuid[]) loop
  if f is null or f=u or not public.are_friends(u,f) then raise exception 'Only friends may be invited'; end if;
 end loop;
 insert into public.marathons(owner_id,title,goal) values(u,btrim(p_title),p_goal) returning id into m;
 insert into public.marathon_members(marathon_id,user_id,status,baseline) values(m,u,'accepted',coalesce((select pages from public.reading_stats where user_id=u),0));
 foreach f in array coalesce(p_invites,'{}'::uuid[]) loop
  insert into public.marathon_members(marathon_id,user_id,status) values(m,f,'pending') on conflict do nothing;
 end loop;
 return m;
end $$;
revoke all on function public.booksty_web_create_marathon(text,integer,uuid[]) from public,anon;
grant execute on function public.booksty_web_create_marathon(text,integer,uuid[]) to authenticated;
notify pgrst,'reload schema';
-- Requires 08 and 09. Do not deploy until the coordinated release is ready.
alter table public.booksty_live_commands drop constraint if exists booksty_live_commands_kind_check;
alter table public.booksty_live_commands add constraint booksty_live_commands_kind_check check(kind in ('position','book','action'));
create or replace function public.booksty_live_enqueue_action(snapshot_revision bigint, target_book text, book_version bigint, payload jsonb) returns uuid
language plpgsql security definer set search_path='' as $$
declare u uuid:=auth.uid(); rev bigint; cmd uuid; a text;
begin
 if u is null then raise exception 'Authentication required'; end if;
 a:=payload->>'action';
 if target_book is null or target_book !~ '^[a-fA-F0-9-]{36}$' or book_version is null or book_version<0 or payload is null or jsonb_typeof(payload)<>'object' or a is null or a not in ('rename_pet','equip','egg','position','history','cover') then raise exception 'Invalid action'; end if;
 if length(payload::text)>(case when a='cover' then 351000 else 4000 end) then raise exception 'Payload too large'; end if;
 if a in ('position','history','cover') and book_version=0 then raise exception 'Invalid book version'; end if;
 if a='position' and (payload->>'day' is null or (payload->>'day')::date not between current_date-1 and current_date+1) then raise exception 'Invalid reading date'; end if;
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(u::text,8));
 select revision into rev from public.booksty_live_library where user_id=u;
 if rev is null or rev is distinct from snapshot_revision then raise exception 'LIVE_REVISION_CONFLICT'; end if;
 if exists(select 1 from public.booksty_live_commands where user_id=u and status='pending') then raise exception 'LIVE_PENDING'; end if;
 insert into public.booksty_live_commands(user_id,revision,book_id,book_updated_at,device,expected_position,target_position,reading_day,pet_species,kind,book_payload)
 values(u,rev,target_book,book_version,'paper',0,1,current_date,'','action',payload) returning id into cmd;
 return cmd;
end $$;
revoke all on function public.booksty_live_enqueue_action(bigint,text,bigint,jsonb) from public,anon;
grant execute on function public.booksty_live_enqueue_action(bigint,text,bigint,jsonb) to authenticated;
notify pgrst,'reload schema';
-- Booksty coordinated cloud migration. Requires schema 01-07; 08-10 are bundled.
-- Never overwrite or drop an existing library. Pending legacy actions require processing before migration.
do $$ begin
 if exists (select 1 from public.booksty_live_commands where status='pending') then
  raise exception 'BOOKSTY_PENDING_LEGACY_COMMANDS: open old Android and allow pending actions to finish before migration';
 end if;
end $$;
alter table public.booksty_live_library add column if not exists engine integer not null default 1 check(engine in (1,2));
create table if not exists public.booksty_v2_receipts (
 user_id uuid not null references auth.users(id) on delete cascade,
 id uuid not null, revision bigint not null check(revision>0), created_at timestamptz not null default now(), primary key(user_id,id)
);
create index if not exists booksty_v2_receipt_recent on public.booksty_v2_receipts(user_id,revision desc);
create table if not exists public.booksty_v2_previous (
 user_id uuid primary key references auth.users(id) on delete cascade,
 revision bigint not null, digest text not null, payload text not null, updated_at timestamptz not null
);
alter table public.booksty_v2_receipts enable row level security;
alter table public.booksty_v2_previous enable row level security;
revoke all on public.booksty_v2_receipts,public.booksty_v2_previous from public,anon,authenticated;
-- Internal helpers only: never permit a client to specify a different user.
create or replace function public.booksty_v2_update_social(p_user uuid,p_summary jsonb) returns void
language plpgsql security definer set search_path='' as $$
declare item jsonb; pet jsonb:=p_summary->'pet';
begin
 if p_summary is null or jsonb_typeof(p_summary)<>'object' or jsonb_typeof(p_summary->'reading')<>'array' or jsonb_typeof(p_summary->'collection')<>'array' or jsonb_typeof(pet)<>'object' then raise exception 'INVALID_SUMMARY'; end if;
 insert into public.reading_stats(user_id,pages,books,total_xp,reading_seconds,updated_at)
 values(p_user,(p_summary->>'pages')::bigint,(p_summary->>'books')::integer,(p_summary->>'total_xp')::bigint,(p_summary->>'reading_seconds')::bigint,now())
 on conflict(user_id) do update set pages=excluded.pages,books=excluded.books,total_xp=excluded.total_xp,reading_seconds=excluded.reading_seconds,updated_at=now();
 insert into public.pets(user_id,species_id,name,xp,equipped)
 values(p_user,pet->>'species_id',pet->>'name',(pet->>'xp')::integer,array(select jsonb_array_elements_text(pet->'equipped')))
 on conflict(user_id) do update set species_id=excluded.species_id,name=excluded.name,xp=excluded.xp,equipped=excluded.equipped;
 insert into public.current_reading(user_id,books) values(p_user,p_summary->'reading') on conflict(user_id) do update set books=excluded.books;
 for item in select value from jsonb_array_elements(p_summary->'collection') loop
  insert into public.pet_collection(user_id,species_id,name,xp) values(p_user,item->>'species_id',item->>'name',(item->>'xp')::integer)
  on conflict(user_id,species_id) do update set name=excluded.name,xp=excluded.xp;
 end loop;
end $$;
revoke all on function public.booksty_v2_update_social(uuid,jsonb) from public,anon,authenticated;
create or replace function public.booksty_v2_info() returns jsonb
language sql stable security definer set search_path='' as $$
 select jsonb_build_object('revision',coalesce(l.revision,0),'digest',l.digest,'updated_at',l.updated_at,'device_id',l.device_id,'engine',coalesce(l.engine,2),
 'command',(select jsonb_build_object('id',r.id,'status','applied','revision',r.revision) from public.booksty_v2_receipts r where r.user_id=auth.uid() order by r.revision desc limit 1))
 from (select auth.uid() as uid) u left join public.booksty_live_library l on l.user_id=u.uid where u.uid is not null;
$$;
create or replace function public.booksty_v2_get() returns jsonb language sql stable security definer set search_path='' as $$
 select jsonb_build_object('revision',revision,'updated_at',updated_at,'digest',digest,'payload',payload) from public.booksty_live_library where user_id=auth.uid();
$$;
create or replace function public.booksty_v2_previous_get() returns jsonb language sql stable security definer set search_path='' as $$
 select jsonb_build_object('revision',revision,'updated_at',updated_at,'payload',payload) from public.booksty_v2_previous where user_id=auth.uid();
$$;
-- Atomic compare-and-swap used by Android and the authenticated Edge Function.
create or replace function public.booksty_v2_write(p_user uuid,p_writer uuid,p_expected bigint,p_digest text,p_payload text,p_summary jsonb) returns bigint
language plpgsql security definer set search_path='' as $$
declare old public.booksty_live_library%rowtype; next_rev bigint;
begin
 if p_user is null or p_writer is null or p_expected is null or p_expected<0 or p_digest is null or p_digest !~ '^[a-f0-9]{64}$' or p_payload is null or length(p_payload) not between 1 and 8388608 then raise exception 'INVALID_SNAPSHOT'; end if;
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(p_user::text,8));
 select * into old from public.booksty_live_library where user_id=p_user;
 if found then
  if old.revision is distinct from p_expected then raise exception 'LIVE_REVISION_CONFLICT'; end if;
  if old.digest=p_digest and old.engine=2 then return old.revision; end if;
  insert into public.booksty_v2_previous(user_id,revision,digest,payload,updated_at) values(p_user,old.revision,old.digest,old.payload,old.updated_at)
  on conflict(user_id) do update set revision=excluded.revision,digest=excluded.digest,payload=excluded.payload,updated_at=excluded.updated_at;
  next_rev:=old.revision+1;
  update public.booksty_live_library set revision=next_rev,device_id=p_writer,digest=p_digest,payload=p_payload,updated_at=now(),engine=2 where user_id=p_user;
 else
  if p_expected<>0 then raise exception 'LIVE_REVISION_CONFLICT'; end if;
  next_rev:=1;
  insert into public.booksty_live_library(user_id,device_id,revision,digest,payload,engine) values(p_user,p_writer,next_rev,p_digest,p_payload,2);
 end if;
 perform public.booksty_v2_update_social(p_user,p_summary);
 return next_rev;
end $$;
revoke all on function public.booksty_v2_write(uuid,uuid,bigint,text,text,jsonb) from public,anon,authenticated;
create or replace function public.booksty_v2_android_commit(p_writer uuid,p_expected bigint,p_digest text,p_payload text,p_summary jsonb) returns bigint
language plpgsql security definer set search_path='' as $$
begin
 if auth.uid() is null then raise exception 'AUTH_REQUIRED'; end if;
 return public.booksty_v2_write(auth.uid(),p_writer,p_expected,p_digest,p_payload,p_summary);
end $$;
create or replace function public.booksty_v2_server_read(p_user uuid,p_id uuid) returns jsonb language sql stable security definer set search_path='' as $$
 select jsonb_build_object('revision',coalesce(l.revision,0),'payload',l.payload,
 'receipt',(select r.revision from public.booksty_v2_receipts r where r.user_id=p_user and r.id=p_id),
 'gifts',coalesce((select jsonb_agg(a.accessory) from public.user_accessories a where a.user_id=p_user),'[]'::jsonb))
 from (select p_user as uid) u left join public.booksty_live_library l on l.user_id=u.uid;
$$;
create or replace function public.booksty_v2_server_commit(p_user uuid,p_id uuid,p_expected bigint,p_digest text,p_payload text,p_summary jsonb) returns bigint
language plpgsql security definer set search_path='' as $$
declare rev bigint;
begin
 if p_user is null or p_id is null then raise exception 'INVALID_COMMAND'; end if;
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(p_user::text,8));
 select revision into rev from public.booksty_v2_receipts where user_id=p_user and id=p_id;
 if found then return rev; end if;
 rev:=public.booksty_v2_write(p_user,'00000000-0000-0000-0000-000000000001'::uuid,p_expected,p_digest,p_payload,p_summary);
 insert into public.booksty_v2_receipts(user_id,id,revision) values(p_user,p_id,rev);
 return rev;
end $$;
revoke all on function public.booksty_v2_info(),public.booksty_v2_get(),public.booksty_v2_previous_get(),public.booksty_v2_android_commit(uuid,bigint,text,text,jsonb) from public,anon;
grant execute on function public.booksty_v2_info(),public.booksty_v2_get(),public.booksty_v2_previous_get(),public.booksty_v2_android_commit(uuid,bigint,text,text,jsonb) to authenticated;
revoke all on function public.booksty_v2_server_read(uuid,uuid),public.booksty_v2_server_commit(uuid,uuid,bigint,text,text,jsonb) from public,anon,authenticated;
grant execute on function public.booksty_v2_server_read(uuid,uuid),public.booksty_v2_server_commit(uuid,uuid,bigint,text,text,jsonb) to service_role;
-- Legacy clients must not write snapshots or enqueue operations after switching protocols.
revoke execute on function public.booksty_live_publish(uuid,bigint,text,text),public.booksty_live_enqueue(bigint,text,bigint,text,integer,integer,date,text),public.booksty_live_finish(uuid,uuid,text),public.booksty_live_enqueue_book(bigint,text,bigint,jsonb),public.booksty_live_enqueue_action(bigint,text,bigint,jsonb) from public,anon,authenticated;
notify pgrst,'reload schema';

-- Shared account preferences are independent of book revisions.
create table if not exists public.booksty_v2_preferences (
 user_id uuid not null references auth.users(id) on delete cascade,
 pref_key text not null check(pref_key in ('goals','furniture','palette','dark','seen')),
 value jsonb not null,
 revision bigint not null default 1 check(revision>0),
 primary key(user_id,pref_key)
);
alter table public.booksty_v2_preferences enable row level security;
revoke all on public.booksty_v2_preferences from public,anon,authenticated;
create or replace function public.booksty_v2_prefs_get() returns jsonb language sql stable security definer set search_path='' as $$
 select coalesce(jsonb_object_agg(pref_key,jsonb_build_object('value',value,'revision',revision)),'{}'::jsonb) from public.booksty_v2_preferences where user_id=auth.uid() and pref_key<>'seen';
$$;
create or replace function public.booksty_v2_pref_put(p_key text,p_value jsonb,p_expected bigint) returns bigint
language plpgsql security definer set search_path='' as $$
declare u uuid:=auth.uid(); old public.booksty_v2_preferences%rowtype; r bigint;
begin
 if u is null or p_expected is null or p_expected<0 or p_value is null or length(p_value::text)>4000 or p_key is null or p_key not in ('goals','furniture','palette','dark') then raise exception 'INVALID_PREFERENCE'; end if;
 case p_key
 when 'goals' then
  if jsonb_typeof(p_value)<>'object' or coalesce(p_value->>'daily','') !~ '^[0-9]{1,6}$' or coalesce(p_value->>'annual','') !~ '^[0-9]{1,6}$' then raise exception 'INVALID_PREFERENCE'; end if;
  if (p_value->>'daily')::integer not between 1 and 100000 or (p_value->>'annual')::integer not between 1 and 100000 then raise exception 'INVALID_PREFERENCE'; end if;
  p_value:=jsonb_build_object('daily',(p_value->>'daily')::integer,'annual',(p_value->>'annual')::integer);
 when 'palette' then if jsonb_typeof(p_value)<>'string' or (p_value#>>'{}') not in ('auto','lavender','rose','phoenix','unicorn','griffin','ice','chimera','kitsune','leviathan','wyvern','pegasus') then raise exception 'INVALID_PREFERENCE'; end if;
 when 'dark' then if jsonb_typeof(p_value)<>'boolean' then raise exception 'INVALID_PREFERENCE'; end if;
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
-- Read markers from both devices are united, but removed events are pruned from the set.
create or replace function public.booksty_v2_seen_merge(p_seen jsonb) returns jsonb
language plpgsql security definer set search_path='' as $$
declare u uuid:=auth.uid(); old jsonb; result jsonb;
begin
 if u is null or p_seen is null or jsonb_typeof(p_seen)<>'array' or length(p_seen::text)>250000 then raise exception 'INVALID_SEEN'; end if;
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(u::text,9));
 select value into old from public.booksty_v2_preferences where user_id=u and pref_key='seen';
 with active(k) as (
  select 'q:'||requester::text from public.friendships where recipient=u and status='pending'
  union select 'm:'||marathon_id::text from public.marathon_members where user_id=u and status='pending'
  union select 'g:'||id::text from public.gifts where recipient=u
  union select 'r:'||id::text from public.recommendations where recipient=u
  union select 'p:'||sender::text||':'||reaction from public.pet_reactions where recipient=u
  union select 'f:'||recipient::text from public.friendships where requester=u and status='accepted'
 ), supplied(k) as (select value from jsonb_array_elements_text(coalesce(old,'[]'::jsonb)) union select value from jsonb_array_elements_text(p_seen))
 select coalesce(jsonb_agg(a.k order by a.k),'[]'::jsonb) into result from active a join supplied s using(k);
 insert into public.booksty_v2_preferences(user_id,pref_key,value) values(u,'seen',result)
 on conflict(user_id,pref_key) do update set value=excluded.value,revision=booksty_v2_preferences.revision+1;
 return result;
end $$;
create or replace function public.booksty_v2_server_backup(p_user uuid,p_backup uuid) returns text language sql stable security definer set search_path='' as $$
 select payload from public.booksty_cloud_backups where user_id=p_user and id=p_backup;
$$;
revoke all on function public.booksty_v2_prefs_get(),public.booksty_v2_pref_put(text,jsonb,bigint),public.booksty_v2_seen_merge(jsonb) from public,anon;
grant execute on function public.booksty_v2_prefs_get(),public.booksty_v2_pref_put(text,jsonb,bigint),public.booksty_v2_seen_merge(jsonb) to authenticated;
revoke all on function public.booksty_v2_server_backup(uuid,uuid) from public,anon,authenticated;
grant execute on function public.booksty_v2_server_backup(uuid,uuid) to service_role;
-- The old clients could overwrite fresh server social statistics. New clients publish these only within a cloud commit.
revoke insert,update,delete on public.reading_stats,public.pets,public.current_reading,public.pet_collection from authenticated;
notify pgrst,'reload schema';
-- Explicit conflict recovery: preserve both versions before choosing one. Does not prune manual backups.
create table if not exists public.booksty_v2_conflicts (
 user_id uuid primary key references auth.users(id) on delete cascade,
 cloud_revision bigint not null,
 local_payload text not null check(length(local_payload) between 1 and 8388608),
 cloud_payload text not null check(length(cloud_payload) between 1 and 8388608),
 created_at timestamptz not null default now()
);
alter table public.booksty_v2_conflicts enable row level security;
revoke all on public.booksty_v2_conflicts from public,anon,authenticated;
create or replace function public.booksty_v2_conflict_save(p_expected bigint,p_local text) returns boolean language plpgsql security definer set search_path='' as $$
declare u uuid:=auth.uid(); cloud public.booksty_live_library%rowtype;
begin
 if u is null or p_local is null or length(p_local) not between 1 and 8388608 then raise exception 'INVALID_SNAPSHOT'; end if;
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(u::text,8));
 select * into cloud from public.booksty_live_library where user_id=u;
 if not found or cloud.revision is distinct from p_expected then raise exception 'LIVE_REVISION_CONFLICT'; end if;
 insert into public.booksty_v2_conflicts(user_id,cloud_revision,local_payload,cloud_payload) values(u,cloud.revision,p_local,cloud.payload)
 on conflict(user_id) do update set cloud_revision=excluded.cloud_revision,local_payload=excluded.local_payload,cloud_payload=excluded.cloud_payload,created_at=now();
 return true;
end $$;
create or replace function public.booksty_v2_conflict_get(p_side text) returns text language sql stable security definer set search_path='' as $$
 select case p_side when 'local' then local_payload when 'cloud' then cloud_payload else null end from public.booksty_v2_conflicts where user_id=auth.uid();
$$;
revoke all on function public.booksty_v2_conflict_save(bigint,text),public.booksty_v2_conflict_get(text) from public,anon;
grant execute on function public.booksty_v2_conflict_save(bigint,text),public.booksty_v2_conflict_get(text) to authenticated;
notify pgrst,'reload schema';

commit;
