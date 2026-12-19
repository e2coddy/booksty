-- Booksty 1.8: automatic Android -> Web publishing and queued Web reading updates.
-- Independent of manual backups. Run once in Supabase SQL Editor.
begin;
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
commit;
