# Absolute Zero

A fork of [SuperFreezZ](https://gitlab.com/SuperFreezZ/SuperFreezZ) with a Material 3 UI.
It force-stops apps with root, Shizuku or an accessibility service (chosen in settings), or manually.

## Layout

Non-standard paths, set in `build.gradle`:

- `src/nb/absolute/zero/` - Kotlin sources
  - `backend/` - freezing logic (accessibility service, root, screen-off)
  - `database/` - SharedPreferences and the F-Droid package list
  - `userInterface/` - main list, intro, settings, freeze activity
- `res/`, `AndroidManifest.xml`, `test/`

The namespace and application ID are both `nb.absolute.zero`.
`res/xml/shortcuts.xml` hardcodes it, so change them together.

## Build

- JDK 17, Gradle 8.14.9, AGP 8.5.2, Kotlin 1.9.24, compile/target SDK 34, min SDK 24 (required by Shizuku).
- Version name and launcher icon layers come from `config/` (see `config/README.md`).
  `gradle/launcher-icons.gradle` generates the mipmaps; do not commit any under `res/`.
  `versionCode` is the GitHub run number (`GITHUB_RUN_NUMBER`), or 1 locally.
- There is no Gradle wrapper. Locally: `gradle assembleDebug`.
- CI: `.github/workflows/build.yml` is **manual only** (`workflow_dispatch`). Do not add other triggers.
- Signed release builds need the secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
  Without them CI builds a debug APK, whose key changes between runs.

## Rules

- XML views with Material Components 3. No Compose.
- Use theme attributes for colours so dynamic colour and dark mode work.
- Put new strings in `res/values/strings_neo.xml`. Other locales come from upstream.
- Treat `FreezerService` as fragile: it matches Android Settings class names and button labels.
  Test changes on a real device.
- Shizuku runs through a user service (`IShellService.aidl`, `ShellService.kt`, `FreezeUsingShizuku.kt`).
  Shizuku restarts the service when `versionCode` changes, so local builds need a manual bump.
- Freeze-on-screen-off is registered by `FreezerService`, so it needs the accessibility service even with root or Shizuku.
- Licence is GPL-3.0-or-later (some files MIT). Keep existing copyright headers.
- Never send logs or crash reports to the upstream author's address.
