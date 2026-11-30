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

Add the widget to the home screen from Nova Launcher > Widgets > Agent Widget.
This is a one-time manual step.

## App GUI

The app opens three tabs around a live preview:

- **Templates** - Clock, Prayer and Calendar. Tapping one loads its HTML into the
  editor only. Live `widget.html` changes only when you press **Save** on the Edit
  tab.
- **Edit** - raw `widget.html` text. **Save** writes the file atomically and
  refreshes the widget.
- **Fields** - key/value rows from `data.json`. Add, edit or remove keys, then
  **Apply** to write the file and refresh the widget.

**Refresh** reloads both files from disk. An agent `SET` or a pushed HTML file also
reloads an open editor through a local `STATE_CHANGED` broadcast; no need to leave
the app. GUI edits and agent writes are last-write-wins and atomic.

## Templates

A widget render is a transparent canvas. The three bundled templates draw
their own rounded background as a `.bg` shape with `position:absolute;inset:0`.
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

## Agent API

Layout dir: `/sdcard/Android/data/dev.miyonlama.agentwidget/files/layout/`

```
adb push templates/clock/widget.html /sdcard/Android/data/dev.miyonlama.agentwidget/files/layout/widget.html
adb shell am broadcast -a dev.miyonlama.agentwidget.REFRESH -p dev.miyonlama.agentwidget
adb shell am broadcast -a dev.miyonlama.agentwidget.SET -p dev.miyonlama.agentwidget --es key time --es value 00:16
adb shell am broadcast -a dev.miyonlama.agentwidget.RENDER_TEST -p dev.miyonlama.agentwidget
adb shell am broadcast -a dev.miyonlama.agentwidget.DUMP -p dev.miyonlama.agentwidget
adb pull /sdcard/Android/data/dev.miyonlama.agentwidget/files/last-render.png
```

Values land in `window.agentData` before the HTML renders. `SET` accepts
arbitrary string keys. `DUMP` writes `last-error.txt`; an empty file means the
last render succeeded. `RENDER_TEST` renders at 720x360 without a home-screen
widget, for verification.

Data and layout persist across reboot. A boot receiver triggers a refresh.

## Caveats

- Infinix XOS battery optimization can delay widget updates. Whitelist the app.
- The exported receiver accepts commands from any local app. Do not use on a
  device with untrusted apps.
- A uniform (visually blank) PNG is rejected; the last good PNG is kept.
  HTML itself is not validated or rewritten.
- WebKit renders HTML to a bitmap; animations and network calls are not
  supported in v1.
