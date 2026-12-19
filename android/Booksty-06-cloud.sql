-- Booksty 1.7: private, versioned cloud backups. Run after scripts 01-05.
-- No modifications to existing books, profiles, pets or social tables.
begin;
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
commit;
