# Floe themes

A theme is a JSON file that changes how Floe looks: its colours, fonts, corners and the
layout of a few parts of the app. Choose one in **Settings → Look → Theme**, or use
**Import a theme** to add your own. **Export this theme** saves the one in use as a file,
which is the easiest way to start: export, edit, import.

The built-in themes are theme files too:
[`floe-classic.json`](app/src/main/assets/themes/floe-classic.json) (Floe's original look) and
[`nightglow.json`](app/src/main/assets/themes/nightglow.json).

## The file

```json
{
  "format": "floe-theme",
  "version": 1,
  "id": "sea-glass",
  "name": "Sea Glass",
  "author": "You",
  "description": "One line shown in the theme list.",
  "dynamicColor": false,
  "fonts": { "title": "serif", "titleWeight": 700, "body": "default" },
  "corners": { "extraSmall": 4, "small": 8, "medium": 12, "large": 16, "extraLarge": 28, "group": 24 },
  "layout": {
    "headerAlign": "start",
    "headerButtons": "plain",
    "settings": "flat",
    "glow": "none",
    "miniPlayer": "cover",
    "navBar": "container",
    "cards": "plain",
    "rows": "plain",
    "glowStrength": 55,
    "glowMotion": "still",
    "accent": "theme",
    "edges": "flat",
    "homeHeader": "greeting",
    "avatar": "settings",
    "searchField": "filled",
    "playButton": "accent",
    "playerButtons": "tonal",
    "listHeader": "cover",
    "player": "standard",
    "likedCover": "accent",
    "text": "standard"
  },
  "gradient": ["#4C8DF6", "#9B72CB", "#D96570"],
  "colors": {
    "dark":  { "primary": "#8FCDF6", "background": "#0F1418" },
    "light": { "primary": "#23698C", "background": "#F6FAFE" }
  }
}
```

Only `format`, `name` and at least one of `colors.dark` / `colors.light` are needed;
everything else has a default (Floe Classic's layout and Material's own colours).

- **id**: kept with the theme; importing a theme with the same id replaces it. Made from the
  name if left out. A theme can't replace a built-in one (its id gets `-custom` added).
- **colors.dark / colors.light**: either or both. With both, Settings offers light, dark or
  follow the system; with one, the theme always uses it. Colours are `#RRGGBB` or
  `#AARRGGBB`, named after Material 3's colour roles:
  `primary onPrimary primaryContainer onPrimaryContainer inversePrimary secondary onSecondary
  secondaryContainer onSecondaryContainer tertiary onTertiary tertiaryContainer
  onTertiaryContainer background onBackground surface onSurface surfaceVariant
  onSurfaceVariant surfaceTint inverseSurface inverseOnSurface error onError errorContainer
  onErrorContainer outline outlineVariant scrim surfaceBright surfaceDim
  surfaceContainerLowest surfaceContainerLow surfaceContainer surfaceContainerHigh
  surfaceContainerHighest`. Roles left out take Material's default for dark or light.
- **dynamicColor**: `true` lets "Colours from your wallpaper" (Android 12+) replace the
  theme's colours.
- **fonts**: `title` (big headings and the tab titles) and `body` (everything else), each
  `default`, `sans`, `serif` or `mono`; `titleWeight` 100 to 900.
- **corners**: radii in dp for Material's shape sizes (cards, sheets, buttons) and `group`
  for grouped settings.
- **layout**:
  - `headerAlign`: `start` or `center`, the title in a screen's bar.
  - `headerButtons`: `plain` icons or `circle` (in filled circles).
  - `settings`: `flat` lists or `groups` (rounded cards under quiet labels).
  - `glow`: `none`, `cover` (a soft light rising from the bottom in the playing song's
    colours), `accent` (in the theme's primary colour) or `wave` (the background deepening
    down into `primaryContainer`, with ribbons of light across the middle).
  - `miniPlayer`: `cover` (tinted by the cover), `plain` (a rounded pill in the theme's
    colours) or `deep` (a deep shade of the cover's colour with white text, compact).
  - `navBar`: `container` (a raised bar), `background` (on the background) or `fade` (a compact
    bar with no panel or selection pill, just a darkening toward the bottom; screens scroll
    on underneath it and the mini player).
  - `cards`: `plain` (covers with text under them) or `filled` (each in a rounded card),
    for the album, playlist and artist cards on Home and in Library, and the quick tiles.
  - `rows`: `plain` lists or `cards` (each row in a rounded card), for Library's list view
    and artist and playlist rows.
  - `glowStrength`: 0 to 100, how bright the glow is.
  - `glowMotion`: `still`, or `drift` (while music plays, a `cover` glow's washes of light
    wander and shift through the hues around the cover's, and `wave` ribbons roll).
  - `accent`: `theme` (the player's buttons in the theme's primary colour) or `cover` (the
    play button, heart, seek bar, shuffle and repeat, the mini player's heart and progress line,
    and the playing song in lists take the playing song's cover colour; grey covers keep the
    theme's).
  - `edges`: how cards, rows, quick tiles, settings groups and the mini player are edged:
    `flat`; `bevel` (raised, light along the top and left and shadowed along the bottom and
    right; best with small corners); or `gloss` (a sheen over the top half and a fine light rim).
  - `homeHeader`: `greeting` ("Good evening" and a settings button) or `chips` (the account's
    initial and All, Albums and Playlists chips that filter Home).
  - `avatar`: `settings` (a settings button on the right of Home and Search) or `initial` (the
    account's initial on the left, which opens Settings).
  - `searchField`: `filled` (in the theme's colours) or `light` (white with dark text).
  - `playButton`: `accent` (the player's play button in `primary`) or `light` (white, dark icon).
  - `playerButtons`: `tonal` (the player's like and more buttons in circles) or `plain` icons.
  - `listHeader`: Liked songs' and playlists' tops: `cover` (a big cover) or `find` (a field to
    find songs; Liked songs gets a wash of `tertiaryContainer` and a Sort button: recently added,
    title, artist or album; playlists show who made them). With `find`, albums, playlists and Liked
    songs also move as you scroll: the cover shrinks under the bar, the bar fills in with the
    title, and the play button stops under it.
  - `player`: `standard` (everything on one screen) or `scroll` (in the cover's colour, swipe the
    cover to change songs, and scroll on to a lyrics preview and the artist; the queue opens as a
    sheet with Shuffle, Repeat and Timer).
  - `likedCover`: Liked songs' cover: `accent` (the accent colours with a heart) or `wash`
    (`tertiaryContainer` fading corner to corner into `tertiary`, with a white heart).
  - `text`: `standard` (Material's letter spacing) or `tight` (letters set closer, for a denser,
    bolder look).
- **gradient**: two to four colours. With one, the Home greeting, the play buttons (their icon in black or white, whichever reads better), the mini
  player's progress line, icon covers and the Vibe banner use it. Leave it out for none.

A file Floe can't use is refused with what's wrong, such as an unknown colour name or a
value that isn't a colour.
