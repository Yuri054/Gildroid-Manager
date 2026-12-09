# Mule

An all-round guitar companion for Android: a tuner, a place to keep your riffs (as sound or
video), a pitch finder and a metronome. Part of the Gildroid family, installed and updated
with [Gildroid Manager](../).

- **Tuner**: a big dial from -100 to +100 cents with the in-tune zone lit at the top, and the
  needle turning green within ±5 cents. Tunings to pick from: standard, drop D, half step down,
  D standard, drop C, DADGAD, open G, open D, open E, 7-string, bass, or chromatic, plus your
  own: name them and set each string a semitone at a time (1 to 12 strings, B0 to C7), hearing
  each as you go. It shows the nearest string and how far off it is, even more than a semitone
  away, and plays any string as a reference to tune by ear. A4 can be set from 415 to 466 Hz.
  Tunings with a string at C2 or lower switch to a deeper detector (93 ms windows at half rate)
  that hears down to 28 Hz.
- **Riffs**: record with the mic (16-bit WAV) or film yourself with the camera app (MP4). Name
  them, add the key, tempo, tuning, tags and notes; search, filter by tag, starred, sounds or
  videos, and sort by date, title, key or length.
- **Practice a riff**: a waveform to tap or drag through, A–B loop, loop the whole riff, back
  5 seconds, and slow it down to 50%, 75% or 90% without changing the pitch.
- **Listen** (the pitch finder): sing or play and watch the notes scroll by on a note lane, with
  the notes heard and a guess at the key. Record from there to keep it as a riff with its notes.
  "Find the notes" works out the notes of any sound riff afterwards.
- **Metronome**: 30–300 bpm, 1–12 beats per bar with an accented first beat, tap tempo. The clicks
  are written sample by sample into one audio stream, so the beat stays steady.
- **Practice streak**: a day counts after a minute of tuning, playing into the pitch finder,
  recording, playing riffs back or the metronome. Shared (numbers only) with Gildroid Home.
- **Backup and restore** as a zip of every recording, video, detail and setting.
- **Two app icons** to pick from in Settings: an open book with a guitar pick, like the rest of
  the Gildroid apps (the default), or a horseshoe through a pick. They're two activity-aliases,
  one switched on at a time.
- Material 3 in tobacco brown, Material You on Android 12+, light and dark.

Pitch detection is the YIN method on 46 ms windows every 23 ms, with the unprocessed mic where
the phone offers it. Keys are guessed with Krumhansl–Schmuckler key profiles.

Everything stays on the phone. Mule asks only for the microphone; video riffs are filmed by the
camera app, which saves them into Mule's own folder, so Mule never needs the camera permission.
No internet permission.

## Building

```bash
cd mule
./gradlew assembleDebug testDebugUnitTest
```

Releases are built by the **Mule** workflow and tagged `mule-v<versionName>`; release notes
come from `release-notes/<versionCode>.md`.
