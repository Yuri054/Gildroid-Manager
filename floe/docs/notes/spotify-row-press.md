# How Spotify's song rows react to a tap (measured 2026-12-14)

Measured from a 120fps screen recording, frame by frame, on the row's background pixels
(page background #111111, about 17,17,17).

- **Playlists and Liked Songs:** nothing. The row's background never changes, not while the finger
  is down and not on release. Only the song turning green and the playing bars show the tap.
- **Albums (and an artist's top songs):** nothing while the finger is down. As it lifts, the row
  dims very slightly (17 to 15) for about 35ms, then goes pure black (0,0,0) for about 17ms, then
  straight back to the page colour, with no fade. In all, about 50ms. The black box covers the whole
  row, 62dp tall, edge to edge, with barely rounded corners.

In Floe (Encore theme) this is `Modifier.songPress` in `ui/components/Rows.kt`: no indication, and
with `flash = true` (album songs, artist Popular rows) a black rounded box for 50ms on tap.
Other themes keep the ripple.
