# Ideas for later

## Sync phone-only data through the home server

Some things Floe keeps only on the phone, so other devices can't see them: likes on Bandcamp
songs (`data/LocalLikes.kt`, since Bandcamp's Subsonic server keeps no readable likes), and
also listening history, pins, hidden albums and themes.

Ways to share them between devices:

1. **A "Floe sync" playlist on the home server, with the data in its comment.** It works with
   Navidrome today and needs nothing installed. Floe would hide it from its own lists, but other
   apps would show it as an empty playlist. Merge changes by time so two devices don't overwrite
   each other.
2. **Like the home server's copy of a Bandcamp song**, where the same song is there too (matched
   the way `Dedup` matches), so the like syncs natively. Covers only music on both servers.
3. **A Navidrome plugin**: the cleanest result, but the most work, and it needs running on the
   server.

Leaning towards 1, plus 2 where there's a match. Parked on 2026-12-14.
