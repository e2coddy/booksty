-- Read-only inspection: one JSON output containing metadata, NO application rows.
-- Run in Supabase SQL Editor; this is NOT a migration.
SELECT jsonb_build_object(
 'tables', (SELECT coalesce(jsonb_agg(to_jsonb(t) ORDER BY t.table_name),'[]'::jsonb) FROM (
   SELECT c.relname AS table_name, c.relrowsecurity AS rls_enabled, c.relforcerowsecurity AS rls_forced
   FROM pg_catalog.pg_class c JOIN pg_catalog.pg_namespace n ON n.oid=c.relnamespace
   WHERE n.nspname='public' AND c.relkind IN ('r','p')
 ) t),
 'columns', (SELECT coalesce(jsonb_agg(to_jsonb(c) ORDER BY c.table_name,c.ordinal_position),'[]'::jsonb) FROM (
   SELECT table_name,column_name,ordinal_position,data_type,is_nullable,column_default
   FROM information_schema.columns WHERE table_schema='public'
 ) c),
 'constraints', (SELECT coalesce(jsonb_agg(to_jsonb(x) ORDER BY x.table_name,x.name),'[]'::jsonb) FROM (
   SELECT c.relname AS table_name, con.conname AS name, pg_get_constraintdef(con.oid) AS definition
   FROM pg_catalog.pg_constraint con JOIN pg_catalog.pg_class c ON c.oid=con.conrelid
   JOIN pg_catalog.pg_namespace n ON n.oid=c.relnamespace WHERE n.nspname='public'
 ) x),
 'rpc', (SELECT coalesce(jsonb_agg(to_jsonb(f) ORDER BY f.name,f.arguments),'[]'::jsonb) FROM (
   SELECT p.proname AS name, pg_get_function_identity_arguments(p.oid) AS arguments,
     pg_get_function_result(p.oid) AS return_type, p.prosecdef AS security_definer,
     has_function_privilege('authenticated',p.oid,'EXECUTE') AS authenticated_execute,
     has_function_privilege('anon',p.oid,'EXECUTE') AS anon_execute
   FROM pg_catalog.pg_proc p JOIN pg_catalog.pg_namespace n ON n.oid=p.pronamespace
   WHERE n.nspname='public' AND p.prokind='f'
 ) f),
 'policies', (SELECT coalesce(jsonb_agg(to_jsonb(p) ORDER BY p.schemaname,p.tablename,p.policyname),'[]'::jsonb)
   FROM pg_catalog.pg_policies p WHERE p.schemaname IN ('public','storage')),
 'triggers', (SELECT coalesce(jsonb_agg(to_jsonb(t) ORDER BY t.event_object_schema,t.event_object_table,t.trigger_name),'[]'::jsonb)
   FROM information_schema.triggers t WHERE t.event_object_schema IN ('public','auth')),
 'buckets', (SELECT coalesce(jsonb_agg(to_jsonb(b) ORDER BY b.id),'[]'::jsonb) FROM (
    SELECT id, name, public, file_size_limit, allowed_mime_types FROM storage.buckets
    WHERE id IN ('booksty-covers-v3','booksty-spines')
 ) b)
) AS booksty_schema_inventory;
