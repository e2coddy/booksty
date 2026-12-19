# Booksty 1.7.6

- Merged all 1.7.5 theme changes with the Google Books integration from 1.7.3, retaining Open Library. Both sources selected by default, Russian language default, ISBN deduplication and independent source failures preserved.
- Google Books uses the signed-in user's Supabase JWT; the Google API key remains only in the deployed function's secrets. No key field in the app. The included SQL and Edge Function are byte-identical to the setup files already supplied to the owner. No additional migration is needed after the completed setup.
- Existing application ID, signing configuration, Room schema, minimum SDK 24, target SDK 36 and universal ABI configuration unchanged. Version code 20. Use the existing Android build environment and signing key to update in place.
- Fixed missing API stand-in in the JVM catalog smoke harness; not an Android runtime change.

## Verification
- 15 model + 27 repository checks passed with JVM test storage.
- Kotlin PSI: 59 files, zero syntax errors (not Android compilation).
- 330 theme role checks for 22 light/dark palettes passed.
- 14 catalog model checks passed with JVM stubs.
- 14 mocked Edge Function tests passed, including authentication and quota rejection.
- No live Google or Supabase request, Android build, or device visual test was performed. Actual Google quotas and deployment must be verified on a signed-in device.

## On-device test
1. Build a universal APK with the original signing key. Make a backup, then install over the existing version.
2. Sign in to Booksty. Add book > Find book; select Russian and search for a known title. Verify both source labels appear. Test with Google only and Open Library only.
3. Sign out if safe to do so; verify Open Library remains available without a session. Google Books must require sign-in.
4. Check the icy theme in light and dark mode on the diary and home screen.
