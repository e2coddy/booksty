-- Booksty 3.1: private spine photographs and opt-in visits to friends' shelves.
-- Prerequisites: 2.1.3 RPC, 3.0 child mode, 3.0.1 bookshelf layout.
-- Rollback: transaction aborts atomically on any SQL error. Make a database backup first.
BEGIN;
DO $$ BEGIN
 IF to_regclass('public.booksty_v3_books') IS NULL OR to_regclass('public.booksty_v2_preferences') IS NULL
    OR to_regprocedure('public.booksty_v2_pref_put(text,jsonb,bigint)') IS NULL OR to_regclass('public.friendships') IS NULL
    OR to_regclass('public.privacy_settings') IS NULL THEN
  RAISE EXCEPTION 'Booksty 2.1.3 and 3.0.1 migrations must be applied first';
 END IF;
END $$;

-- Hide private shelves until the account owner intentionally enables sharing.
ALTER TABLE public.privacy_settings ADD COLUMN IF NOT EXISTS show_shelves boolean NOT NULL DEFAULT false;

-- Spine images are intentionally separate from the v3 book JSON, XP ledger and cover.
CREATE TABLE IF NOT EXISTS public.booksty_spine_photos (
 user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
 book_id text NOT NULL CHECK (book_id ~ '^[0-9a-f-]{36}$'),
 object_name text NOT NULL,
 updated_at timestamptz NOT NULL DEFAULT now(),
 PRIMARY KEY(user_id,book_id),
 UNIQUE(object_name),
 CONSTRAINT booksty_spine_name_format CHECK (object_name ~ '^[0-9a-f-]{36}/[0-9a-f-]{36}/[0-9a-f-]{36}\.jpg$')
);
CREATE INDEX IF NOT EXISTS booksty_spine_photos_user_idx ON public.booksty_spine_photos(user_id);
ALTER TABLE public.booksty_spine_photos ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON TABLE public.booksty_spine_photos FROM PUBLIC, anon;
GRANT SELECT ON TABLE public.booksty_spine_photos TO authenticated;
DROP POLICY IF EXISTS booksty_spine_photos_own ON public.booksty_spine_photos;
CREATE POLICY booksty_spine_photos_own ON public.booksty_spine_photos FOR SELECT TO authenticated
 USING(user_id=auth.uid());

INSERT INTO storage.buckets(id,name,public,file_size_limit,allowed_mime_types)
 VALUES ('booksty-spines','booksty-spines',false,4194304,ARRAY['image/jpeg'])
 ON CONFLICT(id) DO NOTHING;

-- A definer RPC only returns non-private book metadata. No notes, reading history, quotes,
-- XP, personal cover files or original storage paths are copied into another account.
CREATE OR REPLACE FUNCTION public.booksty_friend_shelves(p_friend uuid) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE
 caller uuid := auth.uid(); consent boolean; layout jsonb; sh jsonb; items jsonb;
 result jsonb:='[]'::jsonb; requested jsonb; seen_books text[]:='{}'; shelf_ids text[]:='{}'; total integer:=0;
BEGIN
 IF caller IS NULL OR p_friend IS NULL THEN RAISE EXCEPTION 'AUTH_REQUIRED'; END IF;
 IF caller=p_friend OR NOT EXISTS(
    SELECT 1 FROM public.friendships f WHERE f.status='accepted' AND
    ((f.requester=caller AND f.recipient=p_friend) OR (f.recipient=caller AND f.requester=p_friend))
 ) THEN RETURN jsonb_build_object('allowed',false,'shelves','[]'::jsonb); END IF;
 SELECT show_shelves INTO consent FROM public.privacy_settings WHERE user_id=p_friend;
 IF coalesce(consent,false)=false THEN RETURN jsonb_build_object('allowed',false,'shelves','[]'::jsonb); END IF;
 SELECT value INTO layout FROM public.booksty_v2_preferences WHERE user_id=p_friend AND pref_key='shelves';
 IF layout IS NULL OR jsonb_typeof(layout->'shelves') IS DISTINCT FROM 'array' THEN
   SELECT coalesce(jsonb_agg(b.book_id::text ORDER BY b.value->>'title'),'[]'::jsonb) INTO requested
   FROM public.booksty_v3_books b WHERE b.user_id=p_friend AND NOT coalesce((b.value->>'deleted')::boolean,false);
   layout:=jsonb_build_object('version',1,'shelves',jsonb_build_array(jsonb_build_object('id','main','name','Моя полка','books',requested)));
 END IF;
 FOR sh IN SELECT value FROM jsonb_array_elements(layout->'shelves') LOOP
  EXIT WHEN total>=500;
  IF jsonb_typeof(sh->'books') IS DISTINCT FROM 'array' THEN CONTINUE; END IF;
  SELECT coalesce(jsonb_agg(jsonb_build_object(
      'id',b.book_id::text,'title',left(b.value->>'title',300),
      'author',left(coalesce(b.value->>'author',''),300),
      'isbn',left(coalesce(b.value->>'isbn',''),32),
      'pages',least(10000000,greatest(0,CASE WHEN length(b.value->>'pages')<=8 AND b.value->>'pages'~'^[0-9]+$' THEN (b.value->>'pages')::integer ELSE 0 END)),
      'spineObject',sp.object_name
  ) ORDER BY v.ord),'[]'::jsonb) INTO items
  FROM jsonb_array_elements_text(sh->'books') WITH ORDINALITY AS v(bid,ord)
  JOIN public.booksty_v3_books b ON b.user_id=p_friend AND b.book_id::text=v.bid
     AND NOT coalesce((b.value->>'deleted')::boolean,false)
  LEFT JOIN public.booksty_spine_photos sp ON sp.user_id=p_friend AND sp.book_id=b.book_id
  WHERE v.ord<=500;
  total:=total+jsonb_array_length(items);
  SELECT coalesce(array_agg(x),ARRAY[]::text[]) INTO shelf_ids FROM jsonb_array_elements_text(sh->'books') AS x;
  seen_books:=seen_books||shelf_ids;
  result:=result||jsonb_build_array(jsonb_build_object('id',left(coalesce(sh->>'id','main'),48),
                    'name',left(coalesce(sh->>'name','Полка'),64),'books',items));
 END LOOP;
 -- A newly saved book might not yet be in the older shelf preference. Keep it visible.
 IF total<500 AND jsonb_array_length(result)>0 THEN
  SELECT coalesce(jsonb_agg(jsonb_build_object(
      'id',b.book_id,'title',left(b.value->>'title',300),
      'author',left(coalesce(b.value->>'author',''),300),
      'isbn',left(coalesce(b.value->>'isbn',''),32),
      'pages',least(10000000,greatest(0,CASE WHEN length(b.value->>'pages')<=8 AND b.value->>'pages'~'^[0-9]+$' THEN (b.value->>'pages')::integer ELSE 0 END)),
      'spineObject',sp.object_name
  ) ORDER BY b.value->>'title'),'[]'::jsonb) INTO items
  FROM (
     SELECT book_id,value FROM public.booksty_v3_books
     WHERE user_id=p_friend AND NOT book_id=ANY(seen_books)
       AND NOT coalesce((value->>'deleted')::boolean,false)
     ORDER BY value->>'title' LIMIT (500-total)
  ) b
  LEFT JOIN public.booksty_spine_photos sp ON sp.user_id=p_friend AND sp.book_id=b.book_id;
  IF jsonb_array_length(items)>0 THEN
   result:=jsonb_set(result,'{0,books}',(result->0->'books')||items);
  END IF;
 END IF;
 RETURN jsonb_build_object('allowed',true,'shelves',result);
END $$;
REVOKE ALL ON FUNCTION public.booksty_friend_shelves(uuid) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.booksty_friend_shelves(uuid) TO authenticated;

CREATE OR REPLACE FUNCTION public.booksty_spine_register(p_book_id text,p_object_name text)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE u uuid:=auth.uid();
BEGIN
 IF u IS NULL THEN RAISE EXCEPTION 'AUTH_REQUIRED'; END IF;
 IF p_book_id IS NULL OR p_book_id !~ '^[0-9a-f-]{36}$' OR p_object_name IS NULL
  OR p_object_name !~ ('^'||u::text||'/'||p_book_id::text||'/[0-9a-f-]{36}\.jpg$')
  OR NOT EXISTS (SELECT 1 FROM public.booksty_v3_books b WHERE b.user_id=u AND b.book_id=p_book_id
                 AND NOT coalesce((b.value->>'deleted')::boolean,false)) THEN
  RAISE EXCEPTION 'INVALID_SPINE';
 END IF;
 IF NOT EXISTS (SELECT 1 FROM storage.objects o WHERE o.bucket_id='booksty-spines' AND o.name=p_object_name
        AND lower(coalesce(o.metadata->>'mimetype',''))='image/jpeg') THEN
  RAISE EXCEPTION 'SPINE_NOT_UPLOADED';
 END IF;
 INSERT INTO public.booksty_spine_photos(user_id,book_id,object_name)
 VALUES (u,p_book_id,p_object_name)
 ON CONFLICT(user_id,book_id) DO UPDATE SET object_name=excluded.object_name,updated_at=now();
END $$;
REVOKE ALL ON FUNCTION public.booksty_spine_register(text,text) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.booksty_spine_register(text,text) TO authenticated;

CREATE OR REPLACE FUNCTION public.booksty_spine_remove(p_book_id text)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
BEGIN
 IF auth.uid() IS NULL THEN RAISE EXCEPTION 'AUTH_REQUIRED'; END IF;
 DELETE FROM public.booksty_spine_photos WHERE user_id=auth.uid() AND book_id=p_book_id;
END $$;
REVOKE ALL ON FUNCTION public.booksty_spine_remove(text) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.booksty_spine_remove(text) TO authenticated;

-- Function runs with definer privileges but always derives the viewer from auth.uid().
CREATE OR REPLACE FUNCTION public.booksty_spine_can_read(p_name text) RETURNS boolean
LANGUAGE sql STABLE SECURITY DEFINER SET search_path='' AS $$
SELECT auth.uid() IS NOT NULL AND EXISTS(
 SELECT 1 FROM public.booksty_spine_photos sp
 JOIN public.booksty_v3_books b ON b.user_id=sp.user_id AND b.book_id=sp.book_id
 WHERE sp.object_name=p_name AND NOT coalesce((b.value->>'deleted')::boolean,false)
 AND (sp.user_id=auth.uid() OR (
   coalesce((SELECT pr.show_shelves FROM public.privacy_settings pr WHERE pr.user_id=sp.user_id),false)
   AND EXISTS(SELECT 1 FROM public.friendships f WHERE f.status='accepted' AND
     ((f.requester=auth.uid() AND f.recipient=sp.user_id) OR
      (f.recipient=auth.uid() AND f.requester=sp.user_id)))
 ))
);
$$;
REVOKE ALL ON FUNCTION public.booksty_spine_can_read(text) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.booksty_spine_can_read(text) TO authenticated;

DROP POLICY IF EXISTS booksty_spines_insert ON storage.objects;
CREATE POLICY booksty_spines_insert ON storage.objects FOR INSERT TO authenticated
WITH CHECK (bucket_id='booksty-spines' AND split_part(name,'/',1)=auth.uid()::text
 AND name ~ '^[0-9a-f-]{36}/[0-9a-f-]{36}/[0-9a-f-]{36}\.jpg$');
DROP POLICY IF EXISTS booksty_spines_read ON storage.objects;
CREATE POLICY booksty_spines_read ON storage.objects FOR SELECT TO authenticated
USING (bucket_id='booksty-spines' AND public.booksty_spine_can_read(name));
-- Restrictive policies guard against any unrelated permissive Storage policies.
DROP POLICY IF EXISTS booksty_spines_upload_guard ON storage.objects;
CREATE POLICY booksty_spines_upload_guard ON storage.objects AS RESTRICTIVE FOR INSERT TO authenticated
WITH CHECK (bucket_id<>'booksty-spines' OR
 (split_part(name,'/',1)=auth.uid()::text AND name ~ '^[0-9a-f-]{36}/[0-9a-f-]{36}/[0-9a-f-]{36}\.jpg$'));
DROP POLICY IF EXISTS booksty_spines_visibility_guard ON storage.objects;
CREATE POLICY booksty_spines_visibility_guard ON storage.objects AS RESTRICTIVE FOR SELECT TO authenticated
USING (bucket_id<>'booksty-spines' OR public.booksty_spine_can_read(name));
DROP POLICY IF EXISTS booksty_spines_write_guard ON storage.objects;
CREATE POLICY booksty_spines_write_guard ON storage.objects AS RESTRICTIVE FOR UPDATE TO authenticated
USING (bucket_id<>'booksty-spines' OR split_part(name,'/',1)=auth.uid()::text)
WITH CHECK (bucket_id<>'booksty-spines' OR split_part(name,'/',1)=auth.uid()::text);
DROP POLICY IF EXISTS booksty_spines_delete_guard ON storage.objects;
CREATE POLICY booksty_spines_delete_guard ON storage.objects AS RESTRICTIVE FOR DELETE TO authenticated
USING (bucket_id<>'booksty-spines' OR split_part(name,'/',1)=auth.uid()::text);
DROP POLICY IF EXISTS booksty_spines_delete ON storage.objects;
CREATE POLICY booksty_spines_delete ON storage.objects FOR DELETE TO authenticated
USING (bucket_id='booksty-spines' AND split_part(name,'/',1)=auth.uid()::text);
NOTIFY pgrst,'reload schema';
COMMIT;
