# Booksty 1.7.5 - Unified themes

- Complete Material 3 tonal roles generated from the selected palette for light and dark mode, including highest/lowest containers, tertiary colors, text, outlines and surface tint.
- Calendar distinguishes reading days, empty days and selected day with explicit foreground colors and a legend.
- Statistics ring, favorite heart, header accent, room walls and selected textile colors follow the theme. Original pet and collectible artwork retains its colors.
- Custom widget backgrounds remain independent. No database or server migration. Version code 19; existing signing and ABI configuration retained. Open Library remains the only catalog.
- Standalone JVM tests validate 330 checks across 22 palettes, including contrast >= 4.5 for tested foreground/background pairs.
- APK compilation and actual Android rendering not verified: no Android SDK or Gradle available. On-device QA: switch all palettes and light/dark modes, check calendar, cards, charts, navigation, room, friends, dialogs, large font and narrow screen. Verify automatic palette and custom widget backgrounds.
