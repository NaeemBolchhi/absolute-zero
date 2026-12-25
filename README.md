<div align="center">
<img src="config/icon/absolute-zero.png" alt="Logo" height="192" />
</div>

<h1 align="center">Absolute Zero</h1>

<div align="center">

[![Release](https://img.shields.io/github/v/release/NaeemBolchhi/absolute-zero?style=for-the-badge&label=Release)](https://github.com/NaeemBolchhi/absolute-zero/releases/latest)
[![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://www.android.com/)
[![License](https://img.shields.io/badge/License-GPL_v3-blue?style=for-the-badge&logo=gnu)](LICENSE)

</div>

<div align="center">

<a href="https://apps.obtainium.imranr.dev/redirect.html?r=obtainium://add/https://github.com/NaeemBolchhi/absolute-zero">
<img src="https://raw.githubusercontent.com/ImranR98/Obtainium/refs/heads/main/assets/graphics/badge_obtainium.png"
alt="Get it on Obtainium" align="center" height="80" />
</a>

</div>

Force-stop background apps on demand.

Absolute Zero is a fork of [SuperFreezZ](https://gitlab.com/SuperFreezZ/SuperFreezZ) with a Material 3 interface. It adds Shizuku integration (alongside existing Root and Accessibility modes) and runs on Android 7.0 and newer.

"Freezing" here means force-stopping. Apps are not disabled or uninstalled, and they can start again later.

## Features

- **Three freeze methods:** root, Shizuku or an accessibility service, with manual freezing as a fallback
- **A mode for each app:** Always, Smart or Never
- **One-tap freezing** of every pending app, or tap a single app to freeze it
- **Freeze when the screen turns off** (optional)
- **Launcher shortcuts:** *Freeze* and *Freeze & screen off*
- **Material 3 interface** with search, filters, sorting, dark mode and dynamic colour
- **No internet permission**

## Freeze methods

Choose one under **Settings > Freeze method**.

| Method | What you need | How it works |
|---|---|---|
| Root | A rooted device | Force-stops apps in the background |
| Shizuku | The [Shizuku](https://shizuku.rikka.app/) app or a compatible fork, running with permission granted | Force-stops apps in the background, without root |
| Accessibility | The Absolute Zero accessibility service enabled | Opens each app's info page and taps **Force stop** and **OK** for you |

If the accessibility service is off, you can freeze manually: Absolute Zero opens each app's info page and you tap the buttons yourself.

The accessibility service only watches the system Settings app. Because it relies on the layout of that app, it may not work on every manufacturer's version of Android.

On Android 13 or later, a sideloaded app may be blocked from enabling the service. Open Absolute Zero's **App info**, tap the ⋮ menu and choose **Allow restricted settings**.

## Freeze modes

| Mode | Behaviour |
|---|---|
| Always | Freeze whenever the app is running |
| Smart | Freeze only if the app has not been used recently (7 days by default) |
| Never | Leave the app out of batch freezing |

- Smart needs **Usage access**. Without it, apps set to Smart are treated as Never.
- Smart skips known F-Droid apps unless you turn on freezing them in Settings.
- By default, user apps are set to Smart and system apps to Never.
- System apps, the launcher and Absolute Zero itself are hidden by default.

## Usage

1. Install the APK and follow the intro.
2. Choose a freeze method and grant what it needs.
3. Grant Usage access if you want Smart mode.
4. Set a mode for each app.
5. Tap the **Freeze** button.

Tap an app to freeze just that one. Long-press it to open its app info.

### Freeze when the screen turns off

This needs the accessibility service to be enabled, even if you freeze with root or Shizuku. If you are not using Shizuku, you may also need to turn off **Power button instantly locks** in the system settings and let Absolute Zero modify system settings.

## A note on battery life

Force-stopping apps often can drain the battery *faster*, because starting them again uses power. Freeze apps you rarely use, do not trust or find annoying, rather than everything.

## Building

### On GitHub

1. Fork this repository.
2. Open **Actions > Build APK > Run workflow**.
3. Download the APK from the run's artifacts.

For a signed release build, add repository secrets (check AGENTS.md).

### Locally

You need JDK 17, the Android SDK (API 34) and Gradle 8.14.9. There is no Gradle wrapper.

```sh
gradle assembleDebug
```

The APK is written to `build/outputs/apk/debug/`.

The version name and launcher icon are set in [`config/`](config/README.md).

## Licence

GPL-3.0-or-later. See [`LICENSE`](LICENSE). Some files and libraries use other licences, listed in [Credits and third-party licenses](Credits%20and%20third-party%20licenses.md).

Absolute Zero is based on the work of Hocuri and the SuperFreezZ contributors.
