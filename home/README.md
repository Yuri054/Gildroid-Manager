# Gildroid Home

A home screen (launcher) built around the Gildroid apps. Part of the Gildroid family,
installed and updated with [Gildroid Manager](../).

- **Home screen**, straight on the wallpaper in serif type: the clock, date, battery and
  next alarm, Word Nerd's word of the day (read from Word Nerd's provider, which only
  Gildroid-signed apps can query), a list of up to eight favourite apps, and a row of the
  installed Gildroid apps (their colour icons, or flat white glyphs from
  `res/drawable/glyph_*.xml`). You choose which Gildroid apps the row shows, and can move the row
  to any line of the screen (hold an app in it, then Move the row). Favourites can show as icons and names, names only, or not
  at all. The next alarm follows `ACTION_NEXT_ALARM_CLOCK_CHANGED`.
- **Weather** (`data/Weather.kt`): current conditions from Open-Meteo (no key), for the
  approximate location (rounded to 0.01°, about a kilometre) or a place found with
  Open-Meteo's geocoding. Fetched at most every 30 minutes while home shows, and cached.
- **App drawer**: swipe up from anywhere on the home screen; it follows your finger. The
  home screen watches touches before its children do (the initial pointer pass) and takes
  over once a drag is clearly vertical, so a swipe that starts on an app still works. Alphabetical grid with search
  (prefix, word-start, initials, then anywhere; accents ignored).
- **Menus**: long-press an app for its shortcuts (when Gildroid Home is the default home
  app), home screen, hide, app info and uninstall; long-press the home screen for wallpaper and
  settings.

## Performance

- The app list from the last run is cached in a file, so the drawer is full at once
  after a restart; `LauncherApps` callbacks keep it current, debounced.
- Icons are rendered once at display size into an LRU cache (a sixth of the heap, at
  most 64 MB), preloaded off the main thread, home screen first. Changed apps' icons
  are evicted individually. Only real memory pressure trims the cache.
- The drawer's position is an `Animatable` read only in `graphicsLayer` and `offset`
  blocks, so dragging and its spring never recompose. Lazy grid items are keyed with one
  content type for slot reuse.
- Rotation, dark mode and keyboard changes don't recreate the activity; the window
  shows the wallpaper with no starting window; R8 full mode; a baseline profile for
  the app's own code alongside Compose's.

## Building

```bash
cd home
./gradlew assembleDebug testDebugUnitTest
```

Releases are built by the **Gildroid Home** workflow and tagged `home-v<versionName>`.
