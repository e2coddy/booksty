-- Requires migration 08. Install Android 1.8.1 before submitting new command types.
begin;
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
commit;
