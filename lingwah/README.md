# Lingwah

Flashcards for learning languages, the Anki way. Part of the Gildroid family, installed and
updated with [Gildroid Manager](../).

- **Courses**: German and French, the most useful words first (`app/src/main/assets/courses/*.tsv`:
  word, meaning, part of speech, notes). Nouns carry their article; German nouns their plural.
- **Scheduling** follows Anki's SM-2: learning steps of 1 and 10 minutes, graduating at 1 day
  (4 for Easy), ease starting at 250%, Hard ×1.2, Easy bonus ×1.3, lapses relearn in 10 minutes
  and lose 20% ease, about 5% interval fuzz, and days that start at 4 am. See `data/Scheduler.kt`.
- **Queue**: learning cards when due, reviews with new cards spread among them, then learning
  cards due within 20 minutes; a word's two directions are never studied on the same day.
- Pronunciation with the phone's text-to-speech; gender colours; daily limits; streaks; reminder.

## Adding a language

Add `courses/<code>.tsv` and an entry to `Courses.all`. The unit tests check every course file.

## Building

```bash
cd lingwah
./gradlew assembleDebug testDebugUnitTest
```

Releases are built by the **Lingwah** workflow and tagged `lingwah-v<versionName>`.
