begin;
create table public.profiles (
 id uuid primary key references auth.users(id) on delete cascade,
 booksty_id text not null unique default replace(gen_random_uuid()::text,'-',''),
 display_name text not null check (char_length(display_name) between 1 and 80),
 created_at timestamptz not null default now()
);
create table public.privacy_settings (
 user_id uuid primary key references public.profiles(id) on delete cascade,
 show_stats boolean not null default true, show_pets boolean not null default true
);
create table public.friendships (
 requester uuid references public.profiles(id) on delete cascade,
 recipient uuid references public.profiles(id) on delete cascade,
 status text not null default 'pending' check(status in ('pending','accepted')),
 primary key(requester,recipient), check(requester<>recipient)
);
create unique index friendships_pair on public.friendships(least(requester,recipient),greatest(requester,recipient));
create function public.are_friends(a uuid,b uuid) returns boolean language sql stable security definer set search_path='' as $$ select exists(select 1 from public.friendships f where f.status='accepted' and ((f.requester=a and f.recipient=b) or (f.requester=b and f.recipient=a))) $$;
revoke all on function public.are_friends(uuid,uuid) from public;
grant execute on function public.are_friends(uuid,uuid) to authenticated;
create table public.reading_stats(user_id uuid primary key references public.profiles(id) on delete cascade, pages bigint not null default 0 check(pages>=0), books integer not null default 0 check(books>=0), updated_at timestamptz not null default now());
create table public.pets(user_id uuid primary key references public.profiles(id) on delete cascade, species_id text not null check(species_id in ('lavender','rose','phoenix','unicorn','griffin','ice','chimera','kitsune','leviathan','wyvern','pegasus')), name text not null check(char_length(name) between 1 and 80), xp integer not null default 0 check(xp between 0 and 30000), equipped text[] not null default '{}');
create table public.pet_collection(user_id uuid references public.profiles(id) on delete cascade, species_id text check(species_id in ('lavender','rose','phoenix','unicorn','griffin','ice','chimera','kitsune','leviathan','wyvern','pegasus')), name text not null, primary key(user_id,species_id));
create table public.pet_reactions(sender uuid references public.profiles(id) on delete cascade, recipient uuid references public.profiles(id) on delete cascade, reaction text check(reaction in ('heart','love','star','fire')), primary key(sender,recipient,reaction), check(sender<>recipient));
create table public.gifts(id uuid primary key default gen_random_uuid(), sender uuid not null references public.profiles(id) on delete cascade, recipient uuid not null references public.profiles(id) on delete cascade, accessory text not null check(accessory in ('friendship_star','constellation_ribbon','unity_pendant')), created_at timestamptz not null default now(), unique(sender,recipient,accessory), check(sender<>recipient));
create table public.user_accessories(user_id uuid references public.profiles(id) on delete cascade, accessory text, primary key(user_id,accessory));
create function public.grant_gift() returns trigger language plpgsql security definer set search_path='' as $$ begin insert into public.user_accessories values(new.recipient,new.accessory) on conflict do nothing; return new; end $$;
create trigger gift_granted after insert on public.gifts for each row execute function public.grant_gift();
create table public.recommendations(id uuid primary key default gen_random_uuid(), sender uuid not null references public.profiles(id) on delete cascade, recipient uuid not null references public.profiles(id) on delete cascade, title text not null check(char_length(title) between 1 and 300), author text not null default '', message text not null default '' check(char_length(message)<=2000), created_at timestamptz not null default now());
create table public.marathons(id uuid primary key default gen_random_uuid(), owner_id uuid not null references public.profiles(id) on delete cascade, title text not null, goal integer not null check(goal between 1 and 1000000), created_at timestamptz not null default now(), ends_at timestamptz);
create table public.marathon_members(marathon_id uuid references public.marathons(id) on delete cascade, user_id uuid references public.profiles(id) on delete cascade, status text not null default 'pending' check(status in ('pending','accepted')), baseline bigint not null default 0 check(baseline>=0), primary key(marathon_id,user_id));
create function public.in_marathon(m uuid,u uuid) returns boolean language sql stable security definer set search_path='' as $$ select exists(select 1 from public.marathon_members where marathon_id=m and user_id=u and status='accepted') $$;
revoke all on function public.in_marathon(uuid,uuid) from public;
grant execute on function public.in_marathon(uuid,uuid) to authenticated;
create function public.can_share(u uuid, kind text) returns boolean language sql stable security definer set search_path='' as $$ select u=auth.uid() or (public.are_friends(u,auth.uid()) and coalesce((select case when kind='stats' then show_stats else show_pets end from public.privacy_settings where user_id=u),true)) $$;
revoke all on function public.can_share(uuid,text) from public;
grant execute on function public.can_share(uuid,text) to authenticated;
alter table public.profiles enable row level security;
revoke all on public.profiles from anon, authenticated;
alter table public.privacy_settings enable row level security;
revoke all on public.privacy_settings from anon, authenticated;
alter table public.friendships enable row level security;
revoke all on public.friendships from anon, authenticated;
alter table public.reading_stats enable row level security;
revoke all on public.reading_stats from anon, authenticated;
alter table public.pets enable row level security;
revoke all on public.pets from anon, authenticated;
alter table public.pet_collection enable row level security;
revoke all on public.pet_collection from anon, authenticated;
alter table public.pet_reactions enable row level security;
revoke all on public.pet_reactions from anon, authenticated;
alter table public.gifts enable row level security;
revoke all on public.gifts from anon, authenticated;
alter table public.user_accessories enable row level security;
revoke all on public.user_accessories from anon, authenticated;
alter table public.recommendations enable row level security;
revoke all on public.recommendations from anon, authenticated;
alter table public.marathons enable row level security;
revoke all on public.marathons from anon, authenticated;
alter table public.marathon_members enable row level security;
revoke all on public.marathon_members from anon, authenticated;
grant select,insert,update on public.profiles to authenticated;
create policy profile_read on public.profiles for select to authenticated using(true);
create policy profile_insert on public.profiles for insert to authenticated with check(id=auth.uid());
create policy profile_update on public.profiles for update to authenticated using(id=auth.uid()) with check(id=auth.uid());
grant select,insert,update on public.privacy_settings to authenticated;
create policy privacy_own on public.privacy_settings for all to authenticated using(user_id=auth.uid()) with check(user_id=auth.uid());
grant select,insert,delete on public.friendships to authenticated;
grant update(status) on public.friendships to authenticated;
create policy friend_read on public.friendships for select to authenticated using(auth.uid() in (requester,recipient));
create policy friend_request on public.friendships for insert to authenticated with check(requester=auth.uid() and status='pending');
create policy friend_accept on public.friendships for update to authenticated using(recipient=auth.uid() and status='pending') with check(recipient=auth.uid() and status='accepted');
create policy friend_remove on public.friendships for delete to authenticated using(auth.uid() in (requester,recipient));
grant select,insert,update,delete on public.reading_stats to authenticated;
create policy own_write on public.reading_stats for all to authenticated using(user_id=auth.uid()) with check(user_id=auth.uid());
create policy friend_read on public.reading_stats for select to authenticated using(public.can_share(user_id,'stats'));
grant select,insert,update,delete on public.pets to authenticated;
create policy own_write on public.pets for all to authenticated using(user_id=auth.uid()) with check(user_id=auth.uid());
create policy friend_read on public.pets for select to authenticated using(public.can_share(user_id,'pets'));
grant select,insert,update,delete on public.pet_collection to authenticated;
create policy own_write on public.pet_collection for all to authenticated using(user_id=auth.uid()) with check(user_id=auth.uid());
create policy friend_read on public.pet_collection for select to authenticated using(public.can_share(user_id,'pets'));
grant select,insert on public.pet_reactions to authenticated;
create policy participant_read on public.pet_reactions for select to authenticated using(auth.uid() in (sender,recipient));
create policy friend_send on public.pet_reactions for insert to authenticated with check(sender=auth.uid() and public.are_friends(sender,recipient));
grant select,insert on public.gifts to authenticated;
create policy participant_read on public.gifts for select to authenticated using(auth.uid() in (sender,recipient));
create policy friend_send on public.gifts for insert to authenticated with check(sender=auth.uid() and public.are_friends(sender,recipient));
grant select,insert on public.recommendations to authenticated;
create policy participant_read on public.recommendations for select to authenticated using(auth.uid() in (sender,recipient));
create policy friend_send on public.recommendations for insert to authenticated with check(sender=auth.uid() and public.are_friends(sender,recipient));
grant delete on public.pet_reactions to authenticated;
create policy reaction_remove on public.pet_reactions for delete to authenticated using(sender=auth.uid());
grant select on public.user_accessories to authenticated;
create policy accessory_read on public.user_accessories for select to authenticated using(user_id=auth.uid());
grant select,insert on public.marathons to authenticated;
create policy marathon_create on public.marathons for insert to authenticated with check(owner_id=auth.uid());
create policy marathon_read on public.marathons for select to authenticated using(owner_id=auth.uid() or public.in_marathon(id,auth.uid()) or exists(select 1 from public.marathon_members mm where mm.marathon_id=id and mm.user_id=auth.uid()));
grant select,insert on public.marathon_members to authenticated;
grant update(status,baseline) on public.marathon_members to authenticated;
create policy member_read on public.marathon_members for select to authenticated using(user_id=auth.uid() or public.in_marathon(marathon_id,auth.uid()));
create policy member_invite on public.marathon_members for insert to authenticated with check(exists(select 1 from public.marathons m where m.id=marathon_id and m.owner_id=auth.uid()) and ((user_id=auth.uid() and status='accepted') or (public.are_friends(auth.uid(),user_id) and status='pending')));
create policy member_accept on public.marathon_members for update to authenticated using(user_id=auth.uid() and status='pending') with check(user_id=auth.uid() and status='accepted');
commit;
