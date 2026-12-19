# Booksty 3.3.1

- Added explicit opt-in field `privacy_settings.allow_shelf_media_copy` (default false).
- Added protected `booksty_friend_media_for_copy` RPC, checking accepted friendship,
  visibility, opt-in and active book before returning actual saved image names.
- Android Steal flow can import original (SHA256-verified) friend covers, not just
  preview thumbnails; files become independent owned cover files and sync via V3.
- A durable per-account retry queue copies friend spines into the receiving user's
  private Storage path, only after the new book's V3 metadata has committed.
- Stable UUID target names make retries idempotent, including interrupted uploads.
- Explicit cancel cleans an unsaved friend cover, while an in-flight save preserves it.
- Personal spine photos win over a pending friend copy if manually replaced.
- New-device V3 download triggers background prefetch for saved own spines (120),
  and the library retries spine lookup when downloaded books first appear.
- Booksty 3.3.0 handwriting, navigation modes and launcher widgets are retained.
