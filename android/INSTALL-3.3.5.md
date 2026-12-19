# Booksty 3.3.5 - fast pages and table of contents

Updated Android source from the Booksty 3.3.4 release (no intermediate installs required).

## New

- A compact slider below the reading header jumps to any virtual FB2 page. Dragging previews the destination; releasing changes the page once. This works in the paged and continuous modes. The slider can be hidden from Aa settings without hiding the page counter.
- A table-of-contents icon is placed directly left of the handwriting pencil in the header. It opens a scrollable in-reader chapter list populated from FB2 chapter titles/sections. Chapter numbers link to their corresponding virtual text pages. Text-only books without headings still offer the first page.
- Page position remains at the bottom centre of the reader (`current / total`) with no percent-of-book indicator. When Aa settings covers the footer, the selected page is also previewed beside the enabled page-number setting. Hiding page numbers does not hide the quick-jump slider.
- Moving to a later chapter or choosing a later page with the slider credits the not-yet-counted page interval up to the destination through the existing Booksty reading-history API. Revisiting or going backwards does not award XP again. The saved high-water boundary is durable in local FB2 preferences, and the repository separately enforces monotonic progress to prevent repeat credit. Jumping straight to the end credits the crossed interval; the last page must still be marked read to complete the book.
- The document's text anchors, pagination, images, local handwriting and signed-in Booksty cloud sync have not been migrated or deleted.

## Key technical decisions

- Cross-page XP uses *exclusive high-water page index*, not a time threshold. For example, jumping from page 20 to page 100 records the new text range up to page 100, even when passed via a contents shortcut. A subsequent jump backwards to page 20, and return to 100, produces no new XP. Forward travel to page 120 records the additional 20-page range only.
- The interface passes an absolute normalized edition position to the same `recordFb2Page` path as ordinary reading. Its repository transaction handles the XP history and guards against repeated updates. No SQL changes are needed.
- The table of contents uses headings embedded in FB2, not guesswork based on page percentage; section fallback entries are included for unlabelled sections.

## Installation

1. Back up Booksty before making changes; do **not** uninstall the currently installed app.
2. Extract this full Android Studio project into a fresh folder.
3. The official Gradle 9.3.1 Wrapper JAR and both launchers are already included. No separate setup is needed. The first Gradle run downloads its checksum-pinned distribution and project dependencies unless cached.
4. Open the extracted root folder with Android Studio > File > Open. Wait for Gradle sync and build using **Build** (not the AI chat).
5. For an update of the already installed Booksty, sign a release APK with the **original app signing key**. A debug APK using a different key cannot update it without data loss.
6. Launch a book with headings; slide to a later page; test the chapter list, the bottom page counter (including after closing Aa), and whether returning to already credited pages avoids further XP.

## Verification

- The pure Kotlin FB2 contents and high-water smoke test compiles and runs on JVM.
- 14 structural checks for slider, contents overlay, page counter, saved bookmark and XP path pass.
- Full Android/Jetpack Compose compilation, device behavior, update signature and real Supabase synchronization **have not been verified** in this environment because this environment has no Android SDK and the build dependency download is not verified. This archive contains **source code, not an APK**.
