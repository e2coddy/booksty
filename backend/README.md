# Backend Supabase

Read docs/DATABASE.md first. sql/ordered contains the reconstruction of historical SQL for a fresh test project. sql/history contains alternatives, duplicates and superseded files, not a second set of instructions. No migrations have been applied during preparing this export.

supabase/functions contains deployment candidates sourced from the latest separate server files: cloud cover-only 2.1.3 and optional Google Books web-enabled. This is not a downloaded snapshot of deployed Functions. In particular android/supabase/functions/booksty-cloud/index.ts is an older server implementation embedded in the Android source archive, not the version to deploy alongside web 3.1.5. Compare against production before deploying anything.

No service-role key, user token, database password or APK signing key is supplied. The clients retain the original project URL and publishable client key. The screenshot/production database dump and Storage data are not included.
