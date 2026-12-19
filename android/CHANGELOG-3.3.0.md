# Booksty 3.3.0 - handwriting, reading gestures, continuous reading, widgets

This is the COMPLETE Android project built on Booksty 3.2.1 (which already includes
all features of 3.2.0 and 3.1.4). There is no need to install 3.2.0 or 3.2.1 first.

## FB2 reader

- Replaced left/right arrow page navigation with taps on the left and right sides
  (45% of screen width per side). The central 10% does not turn a page.
- Horizontal swipe still works in paged mode; vertical scrolling within a long
  virtual page remains supported.
- Added Reading mode in the Aa menu: Pages or Continuous. Continuous mode renders
  virtual FB2 sections in a vertical feed separated by dashed lines.
- In continuous mode, reaching the next section records the previous one using
  the same anti-duplicate XP mechanism as paged reading. Skipped sections and
  backwards navigation do not earn XP. There is NO reading-time requirement.
- The current book progress still flows through the normal Booksty repository
  to Home, statistics, and the pet. The FB2 character bookmark is local.

## Handwritten annotations

- Tap the pen icon in the reader to turn on drawing over the text. Supports
  stylus and touch, pen, eraser, and undo for the current text section.
- In phone mode the pen can be switched between violet and red. In monochrome
  mode, pen strokes follow the black/white contrast of the reader theme.
- Annotations are saved privately on the device, with normalized coordinates
  per stable FB2 text section; they are restored when the same FB2 is reopened.
- Annotation files are matched to the SHA-256 fingerprint of the decoded FB2
  text to avoid displaying old marks over a different edition.
- Reading gestures and scroll cannot fight pen strokes while drawing is enabled;
  turn drawing off to navigate normally.

**Important limitation:** this is a handwriting overlay tied to stable FB2
fragments, not a fully reflow-aware text-ink anchoring engine. Changing font size,
font family or device width may shift strokes relative to individual words.
For precise placement, keep the same text layout while writing/reviewing notes.
Annotations are not yet included in Booksty cloud sync / portable ZIP export.

## Android launcher widgets

New widget providers (old pet widgets remain unchanged):

| Widget | Sizes | Tap action |
| --- | --- | --- |
| Currently reading book | 1x1 (cover), 2x2, 4x2 | Book progress input |
| Pet + currently reading book | 2x1, 4x2 | Tap pet for pet; tap book for progress input |

- The book is the most recently updated one with status "Reading".
- If a local cover exists, it is shown. Otherwise a placeholder with the title is drawn.
- The book progress action opens the existing Booksty page-entry UI directly,
  offering current pages and +1/+5/+10/+50 controls as applicable to the book.
- Widget refreshes are requested when book status, cover, pages or pet XP change,
  and Android also requests periodic refreshes.
- Widget colors follow Booksty light/dark theme for larger layouts.

## Compatibility

- applicationId is unchanged: com.aistudio.booknest.kvnxrm.
- versionCode 39 / versionName 3.3.0 (3.2.1 was code 38).
- Room schema is unchanged; no SQL migration is required for these Android changes.
- Web/Cloudflare is unchanged.
- Install an APK signed using your EXISTING signing key over the current Android
  installation; do not uninstall the app. A new APK is not provided here.

## Verification

- Passed pure Kotlin checks for FB2 pagination, resume/credit invariants,
  and erasing a handwritten stroke without affecting unrelated strokes.
- Validated widget resource XML / AndroidManifest.xml and presence of widget
  providers, tap and continuous mode code paths.
- Added Robolectric unit tests for annotation persistence/fingerprint guarding;
  these need to run in Android Studio.
- Full Android compilation, on-device touch/stylus input and actual launcher
  widget behavior have NOT been tested (no Android SDK/Gradle/emulator here).
- Treat this as a source build for device testing, not a verified APK release.
