# Gildroid monorepo

Android apps (Kotlin, Jetpack Compose) and Gildroid Manager, which installs them from this
repository's GitHub releases. Each app has its own folder and workflow in `.github/workflows`.

- **Floe** (`floe/`): read `floe/docs/HANDOFF.md` before working on it. It has the release
  steps, the signing certificate to check, how the user likes changes measured against
  Spotify, what's unreleased, and where things are in the code. `floe/docs/DEVELOPMENT.md` is
  the full development guide (architecture, conventions, gotchas) and `floe/docs/CODEMAP.md`
  maps every file.
- There's no Android SDK in the cloud container: CI compiles. Push with `[skip ci]` unless
  you mean to compile-check, and don't build or release unless asked.
- Never print signing secrets, never force-push, no pull requests unless asked.
