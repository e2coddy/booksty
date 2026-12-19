-- Booksty 3.1.3. Show saved real covers in a consented friend's bookshelf.
-- Run ONCE after Booksty 3.1 shelves/visits/spines. Requires the 2.1 private cover bucket.
-- Does not change saved books, photographs, XP, backups, or friendships.
BEGIN;
DO $$ BEGIN
 IF to_regprocedure('public.booksty_friend_shelves(uuid)') IS NULL
    OR to_regclass('public.booksty_v3_books') IS NULL
    OR to_regclass('public.privacy_settings') IS NULL
    OR NOT EXISTS (SELECT 1 FROM storage.buckets WHERE id='booksty-covers-v3' AND NOT public)
 THEN RAISE EXCEPTION 'Booksty 2.1 and 3.1 migrations must be applied before 3.1.3'; END IF;
END $$;

-- Keep the old RPC unchanged for older app builds. The new RPC enriches only
-- entries that the existing, permission-checked RPC has already authorized.
CREATE OR REPLACE FUNCTION public.booksty_friend_shelves_media(p_friend uuid)
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE payload jsonb; enriched jsonb;
BEGIN
 payload:=public.booksty_friend_shelves(p_friend);
 IF coalesce(payload->>'allowed','false') <> 'true' THEN RETURN payload; END IF;
 SELECT coalesce(jsonb_agg(
   jsonb_set(sh.item,'{books}',coalesce((
     SELECT jsonb_agg(
       CASE WHEN coalesce(books.value->>'coverObject','') ~ '^[0-9a-f]{64}\.(jpg|png|webp|gif)$'
         THEN entry.item || jsonb_build_object('coverObject',books.value->>'coverObject')
         ELSE entry.item END ORDER BY entry.position)
     FROM jsonb_array_elements(coalesce(sh.item->'books','[]'::jsonb)) WITH ORDINALITY AS entry(item,position)
     LEFT JOIN public.booksty_v3_books books ON books.user_id=p_friend
         AND books.book_id=(entry.item->>'id')
   ),'[]'::jsonb)) ORDER BY sh.position),'[]'::jsonb) INTO enriched
 FROM jsonb_array_elements(coalesce(payload->'shelves','[]'::jsonb)) WITH ORDINALITY AS sh(item,position);
 RETURN jsonb_set(payload,'{shelves}',enriched);
END $$;
REVOKE ALL ON FUNCTION public.booksty_friend_shelves_media(uuid) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.booksty_friend_shelves_media(uuid) TO authenticated;

-- The exact active cover referenced by a book can be read by its owner or by a
-- confirmed friend, but only while the owner has opted into shelf visits.
-- Any unrelated old/backup cover stays private.
CREATE OR REPLACE FUNCTION public.booksty_friend_cover_can_read(p_name text)
RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path='' AS $$
 SELECT auth.uid() IS NOT NULL
   AND p_name ~ '^[0-9a-f-]{36}/[0-9a-f]{64}\.(jpg|png|webp|gif)$'
   AND (
     split_part(p_name,'/',1)=auth.uid()::text
     OR EXISTS (
       SELECT 1 FROM public.booksty_v3_books b
       JOIN public.privacy_settings settings ON settings.user_id=b.user_id AND settings.show_shelves=true
       WHERE b.user_id::text=split_part(p_name,'/',1)
         AND (b.value->>'coverObject')=split_part(p_name,'/',2)
         AND NOT coalesce((b.value->>'deleted')::boolean,false)
         AND EXISTS (
           SELECT 1 FROM public.friendships friends
           WHERE friends.status='accepted' AND (
             (friends.requester=auth.uid() AND friends.recipient=b.user_id)
             OR (friends.recipient=auth.uid() AND friends.requester=b.user_id)
           )
         )
     )
   );
$$;
REVOKE ALL ON FUNCTION public.booksty_friend_cover_can_read(text) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.booksty_friend_cover_can_read(text) TO authenticated;

-- BOTH the permissive owner/friend policy and the older restrictive privacy
-- guard have to be updated: otherwise the guard will deny friend downloads.
DROP POLICY IF EXISTS booksty_v3_cover_read ON storage.objects;
CREATE POLICY booksty_v3_cover_read ON storage.objects FOR SELECT TO authenticated
USING (bucket_id='booksty-covers-v3' AND public.booksty_friend_cover_can_read(name));
DROP POLICY IF EXISTS booksty_v3_cover_private ON storage.objects;
CREATE POLICY booksty_v3_cover_private ON storage.objects AS RESTRICTIVE FOR SELECT TO public
USING (bucket_id<>'booksty-covers-v3' OR (auth.uid() IS NOT NULL AND public.booksty_friend_cover_can_read(name)));
COMMIT;
