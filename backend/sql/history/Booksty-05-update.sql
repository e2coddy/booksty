-- Run once before saving avatars in Booksty 1.6. Safe to repeat.
begin;
alter table public.profiles add column if not exists avatar_id text not null default 'lavender';
do $$ begin
  if not exists (select 1 from pg_constraint where conname='booksty_avatar_valid' and conrelid='public.profiles'::regclass) then
    alter table public.profiles add constraint booksty_avatar_valid check (avatar_id in ('lavender','rose','phoenix','unicorn','griffin','ice','chimera','kitsune','leviathan','wyvern','pegasus'));
  end if;
end $$;
grant update(avatar_id) on public.profiles to authenticated;
-- Existing profile_update RLS policy restricts updates to the owner.
notify pgrst, 'reload schema';
commit;

-- Keep corrected archived pet XP visible to friends. Existing collection rows keep 30000.
begin;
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
commit;
