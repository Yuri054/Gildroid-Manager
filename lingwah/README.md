# Lingwah

Language lessons with an Anki backend. Part of the Gildroid family, installed and updated with
[Gildroid Manager](../).

- **Path**: each course is split into lessons of six words and units of five lessons
  (`data/Path.kt`). A lesson is done once all its words have been started.
- **Exercises** (`data/Exercises.kt`): lessons introduce each word, then ask for its meaning,
  match pairs, and recall each word (pick it, hear it, type it). Reviews pick an exercise by how
  well the card is known. Typed answers allow missing accents, capitals and articles as "almost".
- **Ratings**: a wrong answer is Again; nearly right or slower than 15 s is Hard; right is Good;
  typed right in under 5 s on a card at 7+ days is Easy. Finishing a lesson starts each new word's
  learning steps (Good, or Again if it was missed).
- **XP**: 10 a lesson (+5 if perfect), 1 per right review answer, 5 for practice; a daily goal
  and a streak counting any day with study.

- **Courses**: German and French, the most useful words first (`app/src/main/assets/courses/*.tsv`:
  word, meaning, part of speech, notes). Nouns carry their article; German nouns their plural.
- **Scheduling** follows Anki's SM-2: learning steps of 1 and 10 minutes, graduating at 1 day
  (4 for Easy), ease starting at 250%, Hard ×1.2, Easy bonus ×1.3, lapses relearn in 10 minutes
  and lose 20% ease, about 5% interval fuzz, and days that start at 4 am. See `data/Scheduler.kt`.
- **Queue**: learning cards when due, then reviews, then learning cards due within 20 minutes.
  New words come from lessons only. One card per word (cards from 1.0's reverse direction are kept
  but not studied).
- Pronunciation with the phone's text-to-speech; gender colours; reminder.
- **Backup**: Settings → Backup saves cards, the answer log, XP and settings to a JSON
  file and restores it, replacing what's there.
- **Widget**: cards to review, today's XP against the goal, and the study streak.

## Adding a language

Add `courses/<code>.tsv` and an entry to `Courses.all`. The unit tests check every course file.

## Building

```bash
cd lingwah
./gradlew assembleDebug testDebugUnitTest
```

Releases are built by the **Lingwah** workflow and tagged `lingwah-v<versionName>`.
