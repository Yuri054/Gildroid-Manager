# Ordelees

A simple calorie tracker in the Gildroid style: Material 3, fast, and private.
Your diary stays on the phone.

- **Diary**: breakfast, lunch, dinner and snacks, with calories left, and protein,
  carbs and fat against your goals. Tap an entry to change or delete it; copy a meal
  from the day before.
- **Foods**: about 13,000 common foods and dishes from USDA FoodData Central
  (SR Legacy and FNDDS) built in, searchable offline; millions of packaged products
  from [Open Food Facts](https://openfoodfacts.org) by name or barcode; your own foods
  per serving or per 100 g; quick add for just the calories.
- **Describe a meal**: type what you ate or take a photo, and Google's Gemini lists
  the foods with portions, calories and macros for you to check and edit before
  they're logged. Uses your own Gemini API key (free from aistudio.google.com/apikey),
  added in Settings; the model can be changed there too.
- **Goals**: worked out from sex, age, height, weight and activity (Mifflin–St Jeor),
  at the pace you choose, or set by hand. Macro split presets or your own.
- **Weight**: log a weight a day; a smoothed trend line shows where you're heading.
- **Strava**: activities from the last two weeks come in as exercise. Strava only lets
  a new API application's owner connect, so Ordelees uses your own: create one at
  strava.com/settings/api with the callback domain `localhost`, and enter its client
  ID and secret in Settings.
- **Backup**: Settings → Data saves everything (not the Gemini key or Strava sign-in)
  to a JSON file and restores it, replacing what's there. The diary also exports as CSV.
- **Widget**: calories left today, a bar for what's eaten, and the logging streak.

## Food data

`app/src/main/assets/foods.tsv.gz` is made by `tools/usda_to_tsv.py` from the USDA
downloads, in the "Ordelees food data" workflow, which prints it in its log. After
changing it, bump `Ordelees.USDA_VERSION` so phones copy it in again.

## Building

CI builds, tests and runs it on emulators (`.github/workflows/ordelees.yml`).
"Run workflow" publishes release `ordelees-v<versionName>`, which Gildroid Manager
installs from.
