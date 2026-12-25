# App config

- `app.properties`: `versionName`.
- `icon/`: the launcher icon layers. Replace the samples, keeping the file names.

| File | Content |
|---|---|
| `foreground.png` | Logo on a transparent background |
| `background.png` | Fully opaque fill |
| `monochrome.png` | Logo shape for themed icons (Android 13+); only its transparency is used |

Each is a square PNG, 1024x1024 recommended (at least 432x432).
The canvas stands for 108dp and launchers crop it, so keep the logo inside a centred circle
61% of the width (about 626px of 1024). The build generates all sizes.
