# Booksty 1.5 — combined development preview

Base: Booksty 1.4.1. Android application ID, Room schema version 3, existing migration chain and Supabase tables unchanged. Build versionCode 11. No web version.

## Implemented in source
- Reading / wanted / paused / dropped / read order, then descending last update; all book lists share this ordering.
- Mood from the latest positive dated reading entry (fallback: current pet creation date), six inactivity states, mood drawing and accessibility label, all four widget providers request periodic updates every 30 minutes. Android may delay updates. Mood does not alter XP.
- One / two / three or more taps and long press, temporary mood overlays and text; species-specific affectionate phrases. Existing artwork remains unchanged; not a full sprite animation system.
- Horizontal friends tabs and inbox filters; friends default. Profile button leads to existing profile and separate account settings (name, privacy, copy ID, logout). Force refresh remains. No avatar upload or notification settings yet.
- Statistics: monthly reading calendar with date details, editable page/day and books/year targets, five calculated achievement progress bars, persistent start/pause timer and reading entry submission, month and year summaries. Timer elapsed time is not recorded per historical session. Annual completed-book count inferred from final recorded reading date, only for books with dated history.
- Pet screen: expandable encyclopedia for all 11 species (current stage, completed, locked), simple illustrated room with five furniture items, unlock thresholds and local equipment selection. Furniture is not freely positioned. New diary settings and furniture are device-local SharedPreferences and not included in existing backup export.

## Validation
- Kotlin PSI syntax check of all 38 main Kotlin files: zero syntax errors.
- Pure Kotlin mood tests: 12 cases passed using kotlinc/JVM. JUnit test included, not executed with Gradle.
- Android SDK, Gradle, and emulator absent; full build, Compose type checking, instrumentation, UI screenshots and real widget behavior NOT verified. Source preview, not release APK.
- Existing app database and remote schema untouched. No new SQL required. No existing source files removed.

## Audit / remaining work
- Six primary navigation destinations can be crowded on small phones; verify at 320dp and large system font.
- Social screen still has a single large composable and sequential requests; refactor state and network loading, avoid marking unseen events during failed refresh, verify signed-out and empty states. Account and friend display should be tested with two users.
- Existing historical XP correction across pet changes/cap still requires an auditable per-pet ledger. This update leaves that logic unchanged.
- Existing local reading history does not reconstruct pre-1.4 dates; calendar and period totals cover dated entries only. Timer duration and daily summaries need durable history if desired.
- Full emotion-specific face artwork and animations, persistent achievement unlocks, additional goals, customizable room, avatars, notification preferences, shareable recap cards and comprehensive visual QA remain follow-up tasks.
- New UI uses existing Material theme, but both palettes and large font layouts require device validation.
