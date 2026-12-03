# Gothic home theme

A monochrome cathedral home screen for Nova Launcher and Agent Widget. Includes a smoky sample agenda and two independent silver-frame photo widgets.

## Files

- `wallpaper.png`: 720 × 1600 home wallpaper.
- `agenda/`: local HTML and flat string data. Every event is sample content, explicitly labeled in the widget.
- `lilies/` and `candles/`: local HTML with framed monochrome photographic assets.
- `theme.test.mjs`: portable fixture, safe-text binding, and asset checks.

## Install

Back up Nova and Agent Widget first. Set `wallpaper.png` as the home wallpaper. Create or choose three Agent Widget instances and upload each component directory’s contents into that instance’s `layout/` directory. Refresh each widget using its actual installed ID.

```sh
adb -s <device> push agenda/. /sdcard/Android/data/dev.miyonlama.agentwidget/files/widgets/<id>/layout/
adb -s <device> shell am broadcast -a dev.miyonlama.agentwidget.REFRESH -p dev.miyonlama.agentwidget --ei appWidgetId <id>
node --test themes/gothic/theme.test.mjs
```

Keep the agenda across the top, lilies at middle left, candles at lower right, and working app shortcuts in the remaining cells. The agenda is an editable static sample; it does not read your calendar or update the date automatically. The glass effect uses transparency and gradients rather than live wallpaper blur.

## Assets

Photographs are credited in `ASSETS.md`. Frames were drawn locally. The existing installed icon pack stays on the device and is not distributed in this theme.

## Restore

The pre-theme Nova export and original widget workspaces are saved at `C:/Users/YOUR_USER/AppData/Local/Temp/opencode/gothic-home-before/`. Restore `original.novabackup` through Nova Settings → Backup & restore. If widget IDs change, use the saved appwidget listing and copied workspace files to restore the matching content.

Exception: the original Spotify instance 44 used an owner-only directory that ADB could not read. Its complete directory was preserved on the phone as `widgets/44-before-gothic` rather than copied locally. After restoring the original Nova setup, finish any pending widget setup and rediscover the ID assigned to its Spotify widget. Preserve any workspace already at that ID under an unused name, rename `widgets/44-before-gothic` to `widgets/<restored-Spotify-id>`, and target REFRESH for that ID. Do not delete the preserved directory.

## Verified Infinix setup — 2026-12-01

The finished setup is installed on the Infinix X6728B at `DEVICE_SERIAL`, using Nova Launcher in portrait at 720 × 1600. Nova assigned widget IDs **46** (agenda), **47** (lilies), and **48** (candles). The actual rendered bitmaps are 688 × 388, 328 × 388, and 328 × 388 pixels respectively.

The dock uses black with 35% transparency and matching rounded corners at 55%. Pinterest, Phone, Messages, and ChatGPT each passed a real tap-and-launch check. Targeted refreshes changed only the requested widget's render, and all three instances finished without `last-error.txt`. The agenda text, sample disclosure, photo frames, wallpaper crop, and dock were inspected on the physical screen without clipping.

Final recovery files are saved at `C:/Users/YOUR_USER/AppData/Local/Temp/opencode/gothic-home-after/`:

- `final.novabackup`: the exported finished Nova layout and settings, including the dark dock.
- `home.png` and `preserved-page.png`: verified home screen and preserved original content.
- `wallpaper.png` and `widgets/`: wallpaper and copied readable widget workspaces, including IDs 46–48.
- `verification.json`, `shortcut-results.json`, and `refresh-results.json`: device details and recorded checks.

Restore `final.novabackup` through Nova Settings → Backup & restore, then apply the saved wallpaper to the home screen. Nova may allocate new widget IDs during restore; finish any pending widget setup and rediscover the hosted IDs before copying each saved `layout/` and sending a targeted refresh. The transformation script reproduces the grid and shortcut placement; the final exported backup also preserves the dock styling completed through Nova's UI.

Verification passed: 53 Android unit tests, 9 theme/Spotify fixture tests, the Nova transformation test, and `git diff --check`. The final export passed ZIP/SQLite integrity checks and preserved all 16 original shortcut and folder records. The original Nova archive's SHA-256 still matches its untouched copy on the phone. Physical visual verification covers the current portrait configuration; other devices and orientations were not visually tested.
