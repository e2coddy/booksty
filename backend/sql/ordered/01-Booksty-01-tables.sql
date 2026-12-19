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

create table public.reading_stats(user_id uuid primary key references public.profiles(id) on delete cascade, pages bigint not null default 0 check(pages>=0), books integer not null default 0 check(books>=0), updated_at timestamptz not null default now());

create table public.pets(user_id uuid primary key references public.profiles(id) on delete cascade, species_id text not null check(species_id in ('lavender','rose','phoenix','unicorn','griffin','ice','chimera','kitsune','leviathan','wyvern','pegasus')), name text not null check(char_length(name) between 1 and 80), xp integer not null default 0 check(xp between 0 and 30000), equipped text[] not null default '{}');

create table public.pet_collection(user_id uuid references public.profiles(id) on delete cascade, species_id text check(species_id in ('lavender','rose','phoenix','unicorn','griffin','ice','chimera','kitsune','leviathan','wyvern','pegasus')), name text not null, primary key(user_id,species_id));

create table public.pet_reactions(sender uuid references public.profiles(id) on delete cascade, recipient uuid references public.profiles(id) on delete cascade, reaction text check(reaction in ('heart','love','star','fire')), primary key(sender,recipient,reaction), check(sender<>recipient));

create table public.gifts(id uuid primary key default gen_random_uuid(), sender uuid not null references public.profiles(id) on delete cascade, recipient uuid not null references public.profiles(id) on delete cascade, accessory text not null check(accessory in ('friendship_star','constellation_ribbon','unity_pendant')), created_at timestamptz not null default now(), unique(sender,recipient,accessory), check(sender<>recipient));

create table public.user_accessories(user_id uuid references public.profiles(id) on delete cascade, accessory text, primary key(user_id,accessory));

create table public.recommendations(id uuid primary key default gen_random_uuid(), sender uuid not null references public.profiles(id) on delete cascade, recipient uuid not null references public.profiles(id) on delete cascade, title text not null check(char_length(title) between 1 and 300), author text not null default '', message text not null default '' check(char_length(message)<=2000), created_at timestamptz not null default now());

create table public.marathons(id uuid primary key default gen_random_uuid(), owner_id uuid not null references public.profiles(id) on delete cascade, title text not null, goal integer not null check(goal between 1 and 1000000), created_at timestamptz not null default now(), ends_at timestamptz);

create table public.marathon_members(marathon_id uuid references public.marathons(id) on delete cascade, user_id uuid references public.profiles(id) on delete cascade, status text not null default 'pending' check(status in ('pending','accepted')), baseline bigint not null default 0 check(baseline>=0), primary key(marathon_id,user_id));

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
commit;
