# Plan 3: playback, more than one device, and listening

Asked for on 2026-12-22 ("make a plan for all of this and work on it"), for both Floe and Floe
Monochrome. The user hasn't asked for a release. Server behaviour below was checked against
Navidrome 0.58.0. Status is at the end of each part.

## 0. The five failing emulator checks

All five are stale tests, not bugs. The test looked for a setting with a fixed number of swipes, and
Settings has grown past that (three checks); it now scrolls until the page stops moving. And Your
Library's Hidden pill, and the filter with it, goes once nothing's hidden, where the test expected
an empty Hidden list (two checks).

## 1. Playback

**Volume levelling.** OpenSubsonic's `replayGain` on each song (Navidrome sends the file's
ReplayGain tags). Settings > Playback > Volume levelling: Off, Loud, Normal, Quiet, aiming at -11,
-14 and -19 LUFS (ReplayGain's own reference is -18). It only turns songs down, never up past
the file's own level, so nothing clips: a song quieter than the aim stays as it is, and Quiet evens
out the most. An album played in order uses its album gain, so its songs keep their balance. Songs
without tags are left alone.

**Crossfade.** ExoPlayer can't overlap songs. Near a song's end a second, hidden player plays the
song's tail, fading out, while the real one goes on to the next song and fades it in. Session, queue
and notification only ever see the real one. 0 (off) to 12 seconds. Not between songs of one album
played in order, for songs the server converts to Opus (they can't be sought in, so the tail can't
start near the end), on repeat one, in spoken word or radio, in short songs, or before "stop at the
end of the song". `player/Mixer.kt` owns the volume for both, and for the DJ's talking.

## 2. Across devices

**Pick up where you left off.** `savePlayQueue` (at most 200 songs around the one that's on, home
server's only) when the music stops and now and then; `getPlayQueue` when Floe opens. If another
device saved it more recently than this one played, a card over the mini player offers to carry on.
Devices are told apart by the client name ("Floe on Pixel 8"), which Navidrome gives back as `changedBy`.

**Sync.** Two bookmarks of yours on your home server hold the data in their comments (gzip, base64,
sent by POST). It was going to be a hidden playlist, but Navidrome sends every playlist's comment
with every list of playlists, so a year of history would have slowed each look at the library;
bookmarks are only sent when asked for, and there's nothing to hide. Off until turned on. Each thing
is a key with a value and the time it changed; the latest change wins, so two devices can change
different things without losing either. What's gone here since the last sync is marked gone, not
forgotten. In it: pins, custom order, hidden albums, imported themes, phone-kept likes, playlist
folders, songs hidden in playlists, playlists left out of your taste, followed podcasts, places in
episodes and audiobooks, saved audiobooks. Listening history is the second bookmark, the last 400
days, joined by song and start time. Ids from your other servers are written with a hash of the
server's address in place of this phone's key for it.

## 3. Listening

**Automatic downloads.** Downloaded lists (Liked songs, playlists) are brought up to date when Floe
opens and by the daily worker, not only when their page is open. Podcasts: keep the newest 1, 3, 5
or 10 unheard episodes of a show. On Wi-Fi only unless you say otherwise.

**Internet radio.** Your server's stations, from a tile in Search: play live, with the song's
name where the station sends it; add and remove (Navidrome lets admins only).

**Podcasts.** Chapters from the feed (`podcast:chapters`, Podlove's) or in the file (ID3), in the
episode's notes and from the player. A Podcasts pill in Search.

**The DJ.** Sets of songs from your listening and songs like them, with a line said by the phone's
own voice over the start of each set: written by Gemini with your key, else from a few of Floe's
own. "Change it up" skips to a new set.

## Status

2026-12-22: all of it is written, in both apps, and released as 1.10.0 in each. The desktop has its half of "Pick up
where you left off" (the Floe repository, `linux/src/player/handover.rs`). Never tried on a real
phone: how a crossfade, the levels and the DJ's voice sound can only be judged there.
