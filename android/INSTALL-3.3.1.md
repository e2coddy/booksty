# Booksty 3.3.1 — integrated Android release

This is the COMPLETE Android project, based on Booksty 3.3.0 and inclusive of all
3.2.0/3.2.1 FB2 functionality and 3.1.4 shelves and sync fixes. Do NOT install
intermediate versions. There is NO compiled APK in this package.

## New: copy a friend's cover and real book spine along with a book

1. Run `Booksty-3.3.1-friend-media-permission.sql` in the same Supabase project.
   The previous 3.1, 3.1.3 and 2.1 migrations must already be present.
2. The FRIEND first opts in: Profile > allow friends to see shelves >
   allow friends to copy my covers and spines > Save profile. Opt-in is OFF by default.
3. Sign in as an accepted friend, open Friends > Friend profile > Visit shelves,
   select a book > Steal. The UI shows an editable NEW book.
4. If the owner opted in and the files are available, the original private cover
   is copied to your local book and its real spine is queued for your own Storage.
   Then press Save. Without opt-in, the metadata alone can still be copied.
5. The normal Booksty V3 live sync uploads the independent cover with the book.
   After the new book is committed, the queued spine is copied under YOUR account
   and registered to YOUR book. It does not depend on continued sharing after
   a successful copy. A network interruption leaves a retryable pending transfer.
6. Replacing the cover inside the editor keeps your chosen cover. Cancelling the
   new-book editor removes its temporary cover. Neither option edits the friend's book.

Only bibliographic metadata, selected cover and selected spine are transferred.
No notes, quotes, history, FB2 files, XP, diary data or other private fields are copied.
Server verification requires accepted friendship, explicit bookshelf visibility,
explicit independent photo-copy consent and an active source book. A read-only
friend bookshelf alone does NOT grant permission to copy through the app.

## New device: automatic recovery of YOUR saved images

- Sign in with the SAME Booksty account and keep internet access while the
  first V3 synchronization runs. Own custom covers are uploaded to the private
  `booksty-covers-v3` bucket by the pre-existing V3 sync and restored from there.
- Your real spines are kept in the private `booksty-spines` bucket and referenced
  by `booksty_spine_photos` in the database. After a cloud library download, this
  release automatically prefetches up to 120 own spine photographs; opening the
  shelf fetches the rest as needed.
- The shelf now retries spine discovery when downloaded books first appear.
  This fixes replacement-device cases where it looked before the library loaded.
- On the OLD device, verify the live-sync status is successful BEFORE switching.
  Unsynced local images cannot be recovered from a device you no longer have.
- You can open the same account on more than one device; no direct device-to-device
  transfer and no new account are required.

## Preserved Booksty 3.3.0 changes

FB2 reader with left/right tap zones, vertical scroll mode with dashed section
separators, handwritten annotations using a pen/eraser/undo and the new book + pet
widgets, including 2x1 pet/book. The FB2 page/XP ledger and book progress remain
attached to the original library entries. See `CHANGELOG-3.3.0.md` for details.

## Installation

1. Back up your existing Booksty library and Supabase project.
2. Run the new SQL once (idempotent for schema objects, but back up beforehand).
   Do NOT re-run older migrations unless they are absent.
3. Extract this ZIP, open its root in Android Studio and build a signed APK with
   the SAME application ID and previous signing key (versionCode 40, versionName 3.3.1).
4. Install directly on top of Booksty 3.1.4 or newer. Do not uninstall the app.
5. Log into Booksty, check cloud sync, then enable friend photo copying as needed.
6. Cloudflare Web does NOT need a new deployment for this Android release, but
   the new photo-copy toggle is presently implemented in the Android profile only.

## Checks and limitations

- Kotlin standard-library tests for friend media path validation and stable
  per-book target naming passed. ZIP integrity and migration-structure checks passed.
- Existing V3 private-cover and existing spine upload/lookup APIs are reused.
- The SQL was NOT applied to a live Supabase project; real RLS and transfer between
  two authenticated accounts must be tested after running the migration.
- The Android SDK/Gradle Wrapper environment is unavailable here; a signed APK
  and real-device visual/gesture testing are NOT part of this artifact.
- Photos copied before the owner revokes permission belong to your book. New
  copy requests require fresh consent. Images already visible to a friend can
  still be manually photographed or screenshotted, as with any shared picture.
- Annotations and FB2 source files still remain local to the Android device;
  they are not included in image cloud restoration.
