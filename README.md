# Agent Widget

An Android home-screen widget that a human edits in the app and an agent controls
over ADB. Both paths write the same files.

## Scope

Controls the widget layer only. Launcher icons, app drawer and wallpaper are out
of scope.

## Install

Built with JDK 17 and Android SDK 37.0:

```
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Open **Agent Widget** from the launcher. A fresh install is in the stopped state
and ignores broadcasts; launching it clears that state.

Add Agent Widget from Nova Launcher > Widgets > Agent Widget as often as needed.
Each addition opens configuration. Choose Clock, Calendar, Spotify demo, or custom
layout, then tap **Add widget**. Canceling leaves existing widgets unchanged.

## App GUI

The app lists installed widget IDs above a live preview. Select an ID to scope the
preview, template, HTML editor, and fields to that widget. Selection persists
across app restarts.

- **Templates** - Clock, Prayer, Calendar, and Spotify demo. A template stages its
  HTML and data. Live files change only when you press **Save** or **Add widget**.
- **Edit** - raw `widget.html` text. **Save** writes the selected instance atomically
  and refreshes it.
- **Fields** - key/value rows from `data.json`. Add, edit or remove keys, then
  **Apply** to write and refresh the selected instance.

**Refresh** reloads selected files from disk. An agent `SET` or pushed HTML file
also reloads an open editor through a local `STATE_CHANGED` broadcast. GUI edits
and agent writes are last-write-wins and atomic. Reconfiguring an installed
widget starts from its current HTML, data, and assets. Canceling leaves them alone.

## Templates

Each bundled template draws its own rounded background as a `.bg` shape with
`position:absolute;inset:0`. Renders use a transparent canvas.
Text and spacing use `clamp()` with `vw`/`vh`, so the layout recomposes at
each frame size instead of scaling one fixed bitmap. Renders follow the size
Nova reports; `RENDER_TEST` stays at 720x360 as a fixed ADB check. Widget
height never drops below one quarter of the width; content taller than the
frame is clipped.

Custom templates must use the same model: a transparent `html,body` root, a
viewport meta tag, a background shape, and relative sizing. Keep one
`widget.html` with plain HTML and put data in a flat string map in
`data.json`. The renderer injects `window.agentData` and does not rewrite or
validate agent HTML. An opaque template with fixed pixel sizes still renders,
but it will letterbox or clip when the frame size differs.

### Images, fonts, and visual styles

Put local images and fonts in `layout/assets/` beside `widget.html`. Reference
them with relative URLs; renderer serves only supported local files from this
folder. It blocks remote, `file:`, and `content:` requests. Supported types:
PNG, JPEG, WebP, TTF, OTF, WOFF, and WOFF2. Use normal CSS for gradients,
transparency, borders, rounded masks, shadows, text outlines, image filters,
and responsive sizing:

```css
@font-face {
  font-family: WidgetDisplay;
  src: url("assets/Display.woff2") format("woff2");
  font-display: swap;
}
.photo-card {
  background: linear-gradient(0deg, #08090cbb, transparent 70%),
    url("assets/photo.jpg") center / cover;
  border: 1px solid #ffffff33;
  border-radius: 18px;
  box-shadow: 0 8px 24px #0009;
  overflow: hidden;
}
.outlined-time {
  color: #ffffff22;
  -webkit-text-stroke: 1px #fff;
  text-shadow: 0 4px 16px #0009;
}
```

Upload a local `assets` directory recursively, then refresh widget:

```sh
adb shell mkdir -p /sdcard/Android/data/dev.miyonlama.agentwidget/files/layout/assets
adb push assets/ /sdcard/Android/data/dev.miyonlama.agentwidget/files/layout/assets/
adb shell am broadcast -a dev.miyonlama.agentwidget.REFRESH -p dev.miyonlama.agentwidget
```

Use `-s <device-serial>` with ADB when multiple devices are connected.
Animations do not appear in the captured bitmap; render static states instead.

### Spotify demo template

`templates/spotify/` contains a static now-playing capsule with original local
book-cover art, a bundled Space Grotesk font, warm gradients, a thin progress
bar, and five decorative dots. The app bundles it as **Spotify demo**. It is not
a Spotify integration and has no playback controls, login, or audio.

Data stays a flat string map with `title`, `artist`, `badge`, `elapsed`, `remaining`, and percentage `progress`. Run its behavior and asset checks with:

```sh
node --test templates/spotify/widget.test.mjs
```

For device QA, back up `layout/`, `widgets/`, and render diagnostics first.
Prefer selecting **Spotify demo** during widget configuration. For ADB-only tests,
push fixture files into one instance workspace and target `RENDER_TEST`.


## Agent API

Legacy layout dir: `/sdcard/Android/data/dev.miyonlama.agentwidget/files/layout/`

Instance layout dir:
`/sdcard/Android/data/dev.miyonlama.agentwidget/files/widgets/<appWidgetId>/layout/`

Push HTML to one instance and refresh only that ID:

```sh
adb -s <device-serial> push templates/clock/widget.html /sdcard/Android/data/dev.miyonlama.agentwidget/files/widgets/<id>/layout/widget.html
adb -s <device-serial> shell am broadcast -a dev.miyonlama.agentwidget.REFRESH -p dev.miyonlama.agentwidget --ei appWidgetId <id>
```

Discover installed IDs (the ID appears before its provider in the output):

```sh
adb -s <device-serial> shell dumpsys appwidget | grep -B 2 -A 2 "AgentWidgetProvider"
```

```
adb push templates/clock/widget.html /sdcard/Android/data/dev.miyonlama.agentwidget/files/layout/widget.html
adb shell am broadcast -a dev.miyonlama.agentwidget.REFRESH -p dev.miyonlama.agentwidget
adb shell am broadcast -a dev.miyonlama.agentwidget.SET -p dev.miyonlama.agentwidget --es key time --es value 00:16
adb shell am broadcast -a dev.miyonlama.agentwidget.RENDER_TEST -p dev.miyonlama.agentwidget
adb shell am broadcast -a dev.miyonlama.agentwidget.DUMP -p dev.miyonlama.agentwidget
adb pull /sdcard/Android/data/dev.miyonlama.agentwidget/files/last-render.png
```

Values land in `window.agentData` before the HTML renders. `SET` accepts
arbitrary string keys. A targeted `DUMP` reads that instance's error file; an
ID-less `DUMP` reads legacy diagnostics. An empty file means the last render
succeeded. `RENDER_TEST` renders at 720x360 without changing home-screen views.
Targeted `RENDER_TEST` and `DUMP` read the existing workspace; they do not create one.

Target one instance with `--ei appWidgetId <id>`:

```sh
adb -s <device-serial> shell am broadcast -a dev.miyonlama.agentwidget.SET -p dev.miyonlama.agentwidget --ei appWidgetId <id> --es key time --es value 00:16
adb -s <device-serial> shell am broadcast -a dev.miyonlama.agentwidget.REFRESH -p dev.miyonlama.agentwidget --ei appWidgetId <id>
adb -s <device-serial> shell am broadcast -a dev.miyonlama.agentwidget.RENDER_TEST -p dev.miyonlama.agentwidget --ei appWidgetId <id>
adb -s <device-serial> shell am broadcast -a dev.miyonlama.agentwidget.DUMP -p dev.miyonlama.agentwidget --ei appWidgetId <id>
```

An explicit ID must belong to an installed widget and affects only that instance.
Without an ID, `SET` updates legacy data and legacy-backed widgets; `REFRESH`
updates all installed instances. `RENDER_TEST` and `DUMP` keep their legacy paths.

Data and layout persist across reboot. A boot receiver triggers a refresh.

## Caveats

- Infinix XOS battery optimization can delay widget updates. Whitelist the app.
- The exported receiver accepts commands from any local app. Do not use on a
  device with untrusted apps.
- A uniform (visually blank) PNG is rejected; the last good PNG is kept.
  HTML itself is not validated or rewritten.
- WebKit renders HTML to a bitmap; animations and network calls are not
  supported in v1.

Existing widgets keep legacy files in `files/layout/`. When configuration, a
targeted edit, or a targeted write first needs an instance workspace, its HTML,
data, and assets copy to `files/widgets/<appWidgetId>/layout/`. New configured
widgets always use separate workspaces. Each instance also stores its own
`last-render.png` and `last-error.txt`. A failure or timeout in one instance does
not replace others.
