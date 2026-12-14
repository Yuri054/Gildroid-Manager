# To do next

## Song rows light up when pressed (Encore theme) — from 2026-12-14

Floe 1.5.5 took the grey press highlight off Your Library's rows. Song rows still light up when
tapped, in playlists, albums and Liked songs: a grey box stays over the whole row
(`notes/liked-songs-row-highlight.jpg`, where Rókátanc in Liked songs is lit up).

What's wanted, as on Spotify:

- **Playlists and Liked songs:** no highlight at all when a song row is pressed.
- **Albums, and an artist's top songs:** a highlight, but only a very, very brief darkening of the
  row's box, not the grey ripple there now.

Where to look: `SongRow` in `app/src/main/java/com/floe/app/ui/components/Rows.kt` uses
`combinedClickable` with the default ripple. 1.5.5 did the same fix for `LibraryRow` in
`ui/components/Shelves.kt` and `rememberLibraryPress` in `ui/screens/LibraryMenu.kt`. Use
`indication = null` and, for albums and top songs, a short dark overlay of your own. Keep the
ripple on the non-Encore themes. Then release as the next 1.5.x patch.
