-- Booksty 3.3.1: independent opt-in for copying an owner's book images.
-- Run after 3.1, 3.1.3 and 2.1 Storage migrations; take a backup first.
-- Viewer permissions are unchanged. Only active-book image references can be copied.
BEGIN;
DO $$ BEGIN
 IF to_regclass('public.privacy_settings') IS NULL OR
    to_regclass('public.friendships') IS NULL OR
    to_regclass('public.booksty_v3_books') IS NULL OR
    to_regclass('public.booksty_spine_photos') IS NULL OR
    to_regprocedure('public.booksty_friend_shelves_media(uuid)') IS NULL
 THEN RAISE EXCEPTION 'Booksty 3.1.3 friend media migration is required first'; END IF;
END $$;
ALTER TABLE public.privacy_settings
  ADD COLUMN IF NOT EXISTS allow_shelf_media_copy boolean NOT NULL DEFAULT false;

CREATE OR REPLACE FUNCTION public.booksty_friend_media_for_copy(p_friend uuid,p_book_id text)
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE owner_book jsonb; spine text; cover text;
BEGIN
 IF auth.uid() IS NULL OR p_friend IS NULL OR
    p_book_id IS NULL OR p_book_id !~ '^[0-9a-f-]{36}$' OR
    auth.uid() = p_friend THEN
   RETURN jsonb_build_object('allowed',false);
 END IF;
 IF NOT EXISTS(
    SELECT 1 FROM public.friendships f WHERE f.status='accepted' AND
    ((f.requester=auth.uid() AND f.recipient=p_friend) OR
     (f.recipient=auth.uid() AND f.requester=p_friend))
 ) OR NOT EXISTS (
    SELECT 1 FROM public.privacy_settings ps WHERE ps.user_id=p_friend
      AND ps.show_shelves IS TRUE AND ps.allow_shelf_media_copy IS TRUE
 ) THEN RETURN jsonb_build_object('allowed',false); END IF;
 SELECT b.value INTO owner_book FROM public.booksty_v3_books b
 WHERE b.user_id=p_friend AND b.book_id=p_book_id
   AND NOT coalesce((b.value->>'deleted')::boolean,false);
 IF owner_book IS NULL THEN RETURN jsonb_build_object('allowed',false); END IF;
 SELECT sp.object_name INTO spine FROM public.booksty_spine_photos sp
 WHERE sp.user_id=p_friend AND sp.book_id=p_book_id;
 cover:=coalesce(owner_book->>'coverObject','');
 IF cover !~ '^[0-9a-f]{64}\.(jpg|png|webp|gif)$' THEN cover:=''; END IF;
 IF spine IS NULL OR spine !~ ('^'||p_friend::text||'/'||p_book_id||'/[0-9a-f-]{36}\.jpg$') THEN spine:=''; END IF;
 RETURN jsonb_build_object('allowed',true,'coverObject',cover,'spineObject',coalesce(spine,''));
END $$;
REVOKE ALL ON FUNCTION public.booksty_friend_media_for_copy(uuid,text) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.booksty_friend_media_for_copy(uuid,text) TO authenticated;
COMMIT;
