# Gildroid monorepo

Android apps (Kotlin, Jetpack Compose) and Gildroid Manager, which installs them from this
repository's GitHub releases. Each app has its own folder and workflow in `.github/workflows`.

- **Floe** (`floe/`): read `floe/docs/HANDOFF.md` before working on it. It has the release
  steps, the signing certificate to check, how the user likes changes measured against
  Spotify, what's unreleased, and where things are in the code.
- **Floe Monochrome** (`floe-monochrome/`): a separate app (package
  `io.github.yuri054.floe.monochrome`, tags `floe-monochrome-v…`, workflow
  `floe-monochrome.yml`) with Monochrome streaming. Changes to `floe/` aren't copied into it
  unless the user asks, except backups, syncing and the shared cache, downloads and listening
  history (`data/FloeBackup.kt`, `data/Sync.kt`, `data/SyncDoc.kt`, `data/SharedCache.kt`,
  `data/SharedDownloads.kt`, `data/SharedPlays.kt`), which must stay the same in both so they can
  swap data. Its `docs/HANDOFF.md` came with it from Floe:
  release it the same way, but with this folder, workflow and tag.
- There's no Android SDK in the cloud container: CI compiles. Push with `[skip ci]` unless
  you mean to compile-check, and don't build or release unless asked.
- Never print signing secrets, never force-push, no pull requests unless asked.
