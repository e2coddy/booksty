-- Booksty 1.7.3: server-only daily quota for Google Books. No library data is modified.
begin;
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
commit;
