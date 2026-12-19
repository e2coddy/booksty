-- Requires 08 and 09. Do not deploy until the coordinated release is ready.
begin;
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
commit;
