# Booksty Android 1.8.2 / Web 0.4 — development build

Not a production release. The web client adds pet commands, reading history corrections, actual timer sessions, cover uploads and catalog cover fetching, goals, achievements, analytics, share cards, wardrobe, room, sanctuary, encyclopedia and notifications. The Android repository validates web commands and records idempotency receipts. Android versionCode 25; Android 14 compatibility configuration retained.

The main Android device remains authoritative. The website submits a single pending command at a time; it requires the Android app to be opened and connected before progress and XP can be applied. Browser goal and room settings and notification read state are local. Web pet art is a separate simplified SVG implementation. Cloud backup restore, fully independent web editing, multi-phone sync, and exact Android visual parity are not delivered. Android widgets are platform-specific. No production SQL or Edge Function was executed.

Verification: 69 repository checks with fake Android/Room storage, 25 model checks, 27 web model checks, Kotlin syntax parsing (60 files), mocked browser interaction checks. APK build and real end-to-end Cloudflare/Supabase testing are not performed.
