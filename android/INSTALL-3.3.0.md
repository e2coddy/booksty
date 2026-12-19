# Booksty Android 3.3.0 - one-step update

**Full Android source project. No intermediate releases to install.**

1. Back up your currently installed Booksty library and keep the original APK.
2. Open the root of this ZIP (containing `settings.gradle.kts` and `app/build.gradle.kts`)
   as an Android Studio project.
3. Set up Android SDK 36.1 and the Gradle 9.3.1 wrapper/installed Gradle in your
   build environment. The original source export did not include `gradlew` and
   `gradle-wrapper.jar`.
4. Use the same signing key as the Booksty currently installed on your phone.
   Build a single release APK and install it ON TOP of the existing app.
   Do not delete the old app; doing so may delete local FB2s and annotations.
5. No new Supabase SQL migrations or Web deployment are needed.

## Check the new reader

- Open an existing FB2 book. Tap right/left portions to advance/go back.
  Page arrow buttons are gone. Aa -> Reading mode -> Continuous gives a
  vertical feed with dashed page markers; switch back to Pages anytime.
- Tap the pen icon to write directly on the book, erase and undo. Turn the pen
  off to use normal reading gestures. Close and reopen: strokes should persist.
- Switch reader themes and ensure progress/XP do not reset. Check whether
  handwriting placement needs adjustment at your preferred font size.

## Add the new widgets

- Long-press your Android home screen -> Widgets -> Booksty.
- Select Book (1x1/2x2/4x2), or Pet + Book (2x1/4x2).
- The most recently updated book with Reading status is shown. If multiple
  books are actively being read, update the desired book to select it.
- Tap the book image to open the existing Booksty page-entry dialog.
  Tap the pet half of a combo widget to open your pet.

## Current limitations

- Ink is stored in private app files, not synced or exported to cloud/backup.
- Annotation alignment is normalized to fixed-size text fragments, not to
  individual letters. Changing font size may move annotations relative to words.
- A stylus with palm rejection and launcher resizing need real-device testing.
- The release contains SOURCE, not an APK; Android compilation was not possible
  in the current runtime.
