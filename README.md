# Gildroid

The **Gildroid** family of Android apps, and **Gildroid Manager**, the app that installs and keeps
them up to date. All Kotlin, Jetpack Compose and Material 3, with Material You theming.

## The apps

| App | What it is | Where | Releases |
|---|---|---|---|
| **Gildroid Manager** | Installs and updates every Gildroid app from GitHub releases | [`app/`](app/) | `v1.3` … |
| **[Floe](floe/)** | A music player for your Navidrome or Subsonic server, Spotify-style | [`floe/`](floe/) | `floe-v…` |
| **Floe desktop** | Floe for Windows, macOS and Linux (built on Feishin) | private repository `floe-desktop` | `floe-desktop-v…` |
| **[Floe Monochrome](floe-monochrome/)** | Floe as a separate app, with Monochrome streaming | [`floe-monochrome/`](floe-monochrome/) | `floe-monochrome-v…` |
| **[Gildroid Home](home/)** | A home screen (launcher) built around the Gildroid apps | [`home/`](home/) | `home-v…` |
| **[Lingwah](lingwah/)** | Learn German and French with flashcards, the Anki way | [`lingwah/`](lingwah/) | `lingwah-v…` |
| **[Mule](mule/)** | A guitar companion: tuner, riffs, pitch finder and metronome | [`mule/`](mule/) | `mule-v…` |
| **[Ordelees](ordelees/)** | A simple calorie tracker with goals and a weight log | [`ordelees/`](ordelees/) | `ordelees-v…` |
| **[Scribidib](scribidib/)** | A daily journal with a prompt for every day | [`scribidib/`](scribidib/) | `scribidib-v…` |
| **[Word Nerd](https://github.com/Yuri054/Word-Nerd)** | A dictionary of obscure & enchanting words | own repository | |
| **[Buchmory](https://github.com/Yuri054/Buchmory)** | Track your reading progress and history | own repository | |

To get them, install Gildroid Manager from the [latest release](../../releases/latest) and pick the
apps you want. Each app folder is its own Gradle project with its own README, release notes and
workflow in [`.github/workflows/`](.github/workflows/); running an app's workflow builds, signs and
publishes a release tagged with its prefix, which the manager then offers as an update.

## Repository layout

```
app/              Gildroid Manager (the root Gradle project)
catalog-v2.json   The app list the manager reads (catalog.json: for manager 1.0 and 1.1)
release-notes/    The manager's release notes, by versionCode
themes/           Gildroid-styled themes for the Symfonium music player
floe/ floe-monochrome/ home/ lingwah/ mule/ ordelees/ scribidib/
                  One Gradle project per app, each with app/, release-notes/ and a README
.github/workflows/build.yml (the manager) and one workflow per app
```

To move an app to a repository of its own later:

```bash
git subtree split --prefix=<folder> -b <folder>-only   # its history, as a branch
```

then push that branch to the new repository, and change the app's `repo` (and drop its
`tagPrefix`) in the catalog.

# Gildroid Manager

## Features

- **One list of every Gildroid app**, grouped into *Updates*, *Installed* and *Available*, with each
  app's installed and latest version. Pull down to check for updates.
- **Install, update, open and uninstall** apps. **Update all** updates everything at once
  (two downloads at a time; the manager updates itself last).
- **App pages** with the description, the release notes of the latest version (rendered Markdown),
  release date, download size, and links to the GitHub releases and Android's App info.
- **Background checks** about twice a day (Settings), with a notification when updates are out.
- **Updates itself** — Gildroid Manager is in its own catalog.
- Material You dynamic colour on Android 12+ (with a gold fallback palette), light/dark/system theme,
  edge-to-edge, and a themed adaptive icon.

## How it works

- **Catalog**: the app list is built in, and refreshed from [`catalog-v2.json`](catalog-v2.json) on
  the `main` branch, so a new Gildroid app appears without updating the manager. Each entry names the
  app's GitHub repository and package name. ([`catalog.json`](catalog.json) is what versions 1.0 and
  1.1 read; it only lists apps that have a repository of their own.)
- **Releases**: each app's newest GitHub release is read from the GitHub API; the first `.apk`
  asset is the one installed. An app that shares a repository has a `tagPrefix`, and only releases
  tagged with it count (Scribidib's are `scribidib-v1.0` and so on). Apps without a release yet are
  hidden. Responses are cached with their ETags and revalidated, so the app
  opens instantly with the last known state and unchanged releases don't count against GitHub's
  60-requests-an-hour limit.
- **Installing** uses Android's `PackageInstaller` session API. The APK is streamed straight from
  GitHub into the install session — no temporary file. On Android 12+, apps that Gildroid Manager
  installed are updated without a confirmation prompt.
- Apps must be signed with the same key as the installed copy. If you installed a build signed with a
  different key, uninstall it once and install it from Gildroid Manager.

## Optimisation

- Few dependencies: Compose, Material 3, core-ktx and profileinstaller. No navigation, image,
  networking, JSON, DataStore or WorkManager libraries — the platform's `HttpURLConnection`,
  `org.json`, `SharedPreferences` and `JobScheduler` do those jobs.
- R8 full mode with resource shrinking; Compose's baseline profiles are installed on first launch.
- Startup does no network or disk work on the main thread; the window background matches the theme
  so there is no flash. The highest refresh rate the screen supports is requested.
- Download progress is reported in whole percents; app icons are decoded off the main thread and
  cached; list items have stable keys and content types.

## Adding an app

Add an entry to [`catalog-v2.json`](catalog-v2.json) (and to `catalog.json` if it has its own repository):

```json
{
  "id": "my-app",
  "name": "My App",
  "summary": "One line about it",
  "description": "A paragraph about it.",
  "repo": "Yuri054/My-App",
  "package": "com.example.myapp",
  "accent": "#4FA3A5"
}
```

Also add it to `Catalog.builtIn` (and, for a bundled icon, to `AppIcon.kt`) in the next release —
a unit test checks that both lists match. Its GitHub releases need an `.apk` asset and a `vX.Y` tag
matching the app's `versionName`.

## Building

Requires JDK 17+ and the Android SDK (platform 35).

```bash
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease      # signed if keystore.properties exists, else with the debug key
./gradlew testDebugUnitTest    # unit tests
```

`minSdk` 26, `targetSdk`/`compileSdk` 35.

## Releasing

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Write the notes in `release-notes/<versionCode>.md`, and push.
3. Run the **Build** workflow from the Actions tab. It runs the tests, builds and signs
   `GildroidManager-<versionName>.apk`, and publishes release `v<versionName>` as the latest release.

Signing uses four repository secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and
`KEY_PASSWORD`. Every release must be signed with the same key, or Android won't install it as an
update. Keep a backup of the keystore.

## Project layout

```
app/src/main/java/com/gildroid/manager/
├── GildroidApp.kt        Application; creates the repository on first use
├── MainActivity.kt       Navigation, install permission, confirmation prompts
├── data/
│   ├── Catalog.kt        The app list (built in + catalog.json)
│   ├── Release.kt        GitHub release parsing, version comparison
│   ├── HttpCache.kt      GET with an ETag cache
│   ├── Installer.kt      PackageInstaller sessions and their results
│   ├── AppRepository.kt  State of every app; refresh, install, update all
│   ├── UpdateCheckJob.kt Background check and notification
│   └── Settings.kt       Preferences
└── ui/
    ├── screens/          Apps list, app page, settings
    ├── components/       App icon, Markdown, buttons, helpers
    └── theme/            Material 3 theme
```
