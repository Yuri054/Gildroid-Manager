# Scribidib

A daily journal for Android, with a prompt for every day. Part of the Gildroid family, installed
and updated with [Gildroid Manager](../).

- **A prompt for every day**: 200 of them, in nine themes, walked through so none repeats until
  all have come up. Shuffle for another, or write freely.
- **Word to use** (optional): Word Nerd's word of the day or one of your saved words, read from
  Word Nerd's provider (which only answers Gildroid-signed apps), marked once you've used it.
- **Mood and tags** for each entry, a word count, and saving as you type.
- **Photos**: take a photo of a handwritten page, or add pictures from the gallery; full-screen
  viewer with swipe and zoom.
- **Journal**: every entry by month, with full-text search.
- **Calendar**: the days you wrote, your current and longest streak, and totals.
- **Daily reminder** with the day's prompt, skipped once you've written.
- **App lock** with fingerprint, face or screen lock; hidden from screenshots and recent apps.
- **Export and import** as a zip of the entries (JSON) and photos.
- Material 3 in deep green, Material You on Android 12+, light and dark.

Everything is stored on the phone, in SQLite with an FTS4 index for search. No internet permission.
- **Widget**: today's prompt, whether you've written, and the streak; never journal text.

## Building

```bash
cd scribidib
./gradlew assembleDebug testDebugUnitTest
```

Releases are built by the **Scribidib** workflow and tagged `scribidib-v<versionName>`; release
notes come from `release-notes/<versionCode>.md`.
