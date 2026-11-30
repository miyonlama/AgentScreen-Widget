# Agent Widget

An Android home-screen widget whose layout an agent can replace over ADB, without
a visual editor.

## Scope

Controls the widget layer only. Launcher icons, app drawer and wallpaper are out
of scope.

## Install

Built with JDK 17 and Android SDK 37.0:

```
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Open **Agent Widget** once from the launcher. A fresh install is in the stopped
state and ignores broadcasts; launching it clears that state.

Add the widget to the home screen from Nova Launcher > Widgets > Agent Widget.
This is a one-time manual step.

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
- Malformed or visually blank HTML is rejected; the last good PNG is kept.
- WebKit renders HTML to a bitmap; animations and network calls are not
  supported in v1.
