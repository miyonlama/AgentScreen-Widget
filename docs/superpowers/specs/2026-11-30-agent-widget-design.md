# Agent Widget — design

Date: 2026-11-30
Status: proposed

## Intent

The user wants a home-screen widget whose appearance an AI agent can change
without GUI taps or screenshot-driven interaction. Today KWGT/KLWP own the
widget layer through a closed preset format and a visual editor. An agent can
push values into Kustom via broadcasts, but cannot safely redesign layout.
This project removes the visual editor from the loop: layout lives in plain
text files, the agent edits them, pushes them over ADB, and the widget
re-renders.

The reference image is a full launcher screen. This project covers only the
widget layer. Launcher icons and the wallpaper background stay untouched.

## Goals

- Agent can replace widget layout by editing an HTML file and pushing it.
- Agent can push dynamic values by ADB broadcast.
- Agent can verify the result without a GUI screenshot (pull rendered PNG).
- Widget renders through Android App Widgets, installable on the user's Infinix.
- Build happens in GitHub Actions; no local Android SDK needed.

## Non-goals

- Custom launcher, icon packs, app-drawer changes.
- Live-wallpaper rendering or wallpaper background changes.
- KWGT/KLWP preset compatibility.
- In-app visual editor.
- Click actions / tappable zones in v1.
- Network data fetching in v1; all data comes from the agent.

## Anti-goals

- Breaking the Classroom Notes static site.
- Requiring root, overlay permission, or a local SDK install.
- Shipping a widget that needs a foreground service always running.

## Constraints

- Android App Widgets cannot host a WebView. Kustom renders to a bitmap and
  ships it through RemoteViews. We do the same.
- Widget update work must finish within roughly 9 seconds to avoid ANR.
- RemoteViews bitmap size is capped; tall content needs a list/collection.
- AGP 9.2.1 requires JDK 17. This machine has Java 11 JRE, no JDK, no Gradle,
  no `gh` CLI. Four Android devices are connected over ADB.
- Infinix XOS may delay widget updates under battery saver.
- Android 17 / API 37 widget rules apply: RemoteViews bitmap cap is `6 * width * height` bytes from boot-time display metrics, images must be downsampled to widget size, bitmaps go in memory via `setImageViewBitmap`, and `updateAppWidget` (not partial) is used when replacing images. No `startForegroundService` from the widget receiver.
- Target device identified over ADB: Infinix X6728B, Android 15 / API 35,
  720x1600. Two other connected devices are HONOR LGN-LX2, also API 35.
  Verification uses the Infinix entry.

## Approaches

1. Fork `gonodono/web-widgets` (MIT, Kotlin, active June 2026). It already
   solves offscreen WebView to bitmap via `VirtualWebShooter` on a
   `VirtualDisplay` (no overlay permission) and has ready-state strategies.
   It is a demo: no file-driven layout, no ADB API, no templates.
2. Fork `sadellie/sukko` (GPL-3.0, 192 stars, active May 2026). A real KWGT
   alternative with layers, scripts, click actions and preset import. But it
   is labeled experimental, not for daily use, Android 12+, and warns against
   non-AOSP ROMs. Infinix XOS is that risk. Large KMP/Compose codebase and GPL.
3. Generate KWGT `preset.json` files by hand. Public examples exist, but the
   format is undocumented and fragile, needs KWGT Pro, and import still needs
   a GUI tap.

**Chosen: approach 1.** MIT keeps licensing simple, the hard rendering problem
is already solved, and the remaining work is a thin agent layer. Approach 2
adds device risk and a large codebase. Approach 3 is brittle.

## Decisions made (builder calls)

- Location: a separate project root at `C:/Users/YOUR_USER/agent-widget`, outside
  the Classroom Notes repo. Nothing in Classroom Notes is modified.
- Build: GitHub Actions workflow at `.github/workflows/agent-widget.yml`.
  JDK 17 + Android SDK 37, `./gradlew :app:assembleDebug`, upload debug APK.
  Debug signing is fine for ADB install.
- Widget framework: `RemoteViews`, not Glance. Simpler bitmap path and direct
  `PendingIntent` support later.
- Upstream shooter classes are vendored into the app module (no published
  artifact exists). MIT license and attribution kept in `LICENSES.md`.
- New package: `dev.miyonlama.agentwidget`. Keep upstream package for vendored
  shooter files to minimize diff.
- Layout source: app-specific external files dir, no permission needed for
  `adb push`:
  `/sdcard/Android/data/dev.miyonlama.agentwidget/files/layout/`
  Files: `widget.html` (HTML/CSS/JS inline) and `data.json`.
- Agent API (all over ADB):
  - `adb push widget.html <layout dir>/widget.html`
  - `adb shell am broadcast -a dev.miyonlama.agentwidget.REFRESH -p dev.miyonlama.agentwidget`
  - `adb shell am broadcast -a dev.miyonlama.agentwidget.SET -p dev.miyonlama.agentwidget --es key <key> --es value <value>`
  - `adb shell am broadcast -a dev.miyonlama.agentwidget.DUMP -p dev.miyonlama.agentwidget`
    writes the last render to `files/last-render.png`, then `adb pull`.
- `SET` merges key/value into `data.json` and triggers a refresh.
- Before capture, WebView receives `window.agentData = <json>` via
  `evaluateJavascript`, so the HTML can render agent-supplied values.
- Default delay strategy: `DrawIdling`, with `Time` as fallback.
- Starter templates: clock, prayer-times card, calendar card. Each is a
  standalone `widget.html` with values read from `window.agentData`.
- Verification: install on the Infinix device, push template, `REFRESH`,
  `DUMP`, pull PNG, inspect. No GUI screenshot needed.
- Builder calls on points the design left open:
  - Layout and data persist in app files; widget survives process death.
    A `RECEIVE_BOOT_COMPLETED` receiver triggers `REFRESH` on boot.
  - Templates render responsively to the actual widget size from
    `AppWidgetManager` options. No fixed cell size in v1.
  - `DUMP` returns the last *successful* PNG; failed edits never overwrite it.
  - A `last-error.txt` file in the files dir records render failures, so an
    agent can diagnose a broken template without GUI.
  - `SET` accepts arbitrary string keys; templates read `window.agentData`.
    No fixed schema in v1.
  - CI network access is assumed. Sources are vendored, so no upstream clone
    is needed at build time.
  - v1 is a personal tool for this user, not a consumer-facing app.

## Implementation outline (left to the builder)

1. Copy `web-widgets` Gradle scaffolding and shooter sources into the
   project root. Rename app module, package and applicationId.
2. Add a `WidgetConfig` store for `widget.html` / `data.json` with safe
   defaults when files are missing.
3. Extend `WebShooter.shoot()` with an optional JS injection string.
4. Implement `AgentWidgetProvider : AppWidgetProvider` with `goAsync()`,
   broadcast actions `REFRESH`, `SET`, `DUMP`, and a 9s timeout.
5. Implement `RemoteViews` with one full-bleed `ImageView`; keep an error and
   busy view from upstream.
6. Add the three starter HTML templates and a README with the ADB commands.
7. Add the GitHub Actions workflow and verify the artifact builds.
8. Add boot receiver and `last-error.txt` write path.
9. Install on the Infinix device and verify through `DUMP` + `adb pull`.

## Risks

- Device ROM: XOS may kill or delay widget updates. Document; no code fix in v1.
- Render readiness is heuristic in upstream; complex animated pages can
  capture early. Templates stay static.
- CI requires repository Actions to be enabled and push access to work.