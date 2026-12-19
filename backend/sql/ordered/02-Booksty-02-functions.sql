begin;
create or replace function public.are_friends(a uuid,b uuid) returns boolean language sql stable security definer set search_path='' as $$ select exists(select 1 from public.friendships f where f.status='accepted' and ((f.requester=a and f.recipient=b) or (f.requester=b and f.recipient=a))) $$;
create or replace function public.in_marathon(m uuid,u uuid) returns boolean language sql stable security definer set search_path='' as $$ select exists(select 1 from public.marathon_members mm where mm.marathon_id=m and mm.user_id=u and mm.status='accepted') $$;
create or replace function public.can_share(u uuid, kind text) returns boolean language sql stable security definer set search_path='' as $$ select u=auth.uid() or (public.are_friends(u,auth.uid()) and coalesce((select case when kind='stats' then show_stats when kind='pets' then show_pets else false end from public.privacy_settings where user_id=u),false)) $$;
create or replace function public.grant_gift() returns trigger language plpgsql security definer set search_path='' as $$ begin insert into public.user_accessories(user_id,accessory) values(new.recipient,new.accessory) on conflict do nothing; return new; end $$;
create or replace function public.init_booksty_profile() returns trigger language plpgsql security definer set search_path='' as $$ begin
insert into public.profiles(id,display_name) values(new.id,left(coalesce(nullif(btrim(new.raw_user_meta_data->>'display_name'),''),'Reader'),80)) on conflict(id) do nothing;
insert into public.privacy_settings(user_id) values(new.id) on conflict do nothing;
insert into public.reading_stats(user_id) values(new.id) on conflict do nothing;
return new; end $$;
revoke all on function public.are_friends(uuid,uuid), public.in_marathon(uuid,uuid), public.can_share(uuid,text), public.grant_gift(), public.init_booksty_profile() from public, anon, authenticated;
drop trigger if exists gift_granted on public.gifts;
create trigger gift_granted after insert on public.gifts for each row execute function public.grant_gift();
drop trigger if exists booksty_user_created on auth.users;
create trigger booksty_user_created after insert on auth.users for each row execute function public.init_booksty_profile();
insert into public.profiles(id,display_name) select id,left(coalesce(nullif(btrim(raw_user_meta_data->>'display_name'),''),'Reader'),80) from auth.users on conflict(id) do nothing;
insert into public.privacy_settings(user_id) select id from public.profiles on conflict do nothing;
insert into public.reading_stats(user_id) select id from public.profiles on conflict do nothing;
commit;
