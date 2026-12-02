# Agent Widget Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build an Android home-screen widget whose HTML layout and data an AI agent can replace and verify entirely over ADB.

**Architecture:** Fork the MIT-licensed `gonodono/web-widgets` offscreen WebView renderer, vendor its shooter classes into a new `app` module, and wrap them in an `AppWidgetProvider` that renders HTML to a bitmap for `RemoteViews`. Layout and data live in app-specific external files; three ADB broadcasts (`REFRESH`, `SET`, `DUMP`) drive and verify updates without GUI.

**Tech Stack:** Kotlin 2.4.0, Android Gradle Plugin 9.2.1, Gradle wrapper, JDK 17, Android SDK 37, `RemoteViews`, `WebView` on `VirtualDisplay`, JUnit4, GitHub Actions.

**Spec:** `docs/superpowers/specs/2026-11-30-agent-widget-design.md`

## Global Constraints

- AGP `9.2.1`, Kotlin `2.4.0`, `compileSdk 37`, `minSdk 26`, Java 17 source/target.
- Application ID and package: `dev.miyonlama.agentwidget`.
- Vendored upstream shooter files keep package `dev.gonodono.webwidgets`.
- Upstream license is MIT; attribution must stay in `LICENSES.md`.
- Widget update work must finish within 9 seconds to avoid ANR.
- ADB API actions: `dev.miyonlama.agentwidget.REFRESH`, `.SET`, `.DUMP`.
- `SET` extras: `key`, `value` (both `--es` strings).
- Layout dir: `/sdcard/Android/data/dev.miyonlama.agentwidget/files/layout/`.
- Files: `widget.html`, `data.json`; outputs: `last-render.png`, `last-error.txt`.
- `DUMP` never overwrites `last-render.png` with a failed render.
- No GUI screenshot may be required for verification; `DUMP` + `adb pull` is the path.
- Target device: Infinix X6728B, Android 15 / API 35, 720x1600.
- Static site files at repo root must remain untouched.

## Review Focus

- **Broken HTML template** — a bad edit must leave the last good PNG intact and write `last-error.txt`. Test: Task 4 device step pushes malformed HTML, runs `DUMP`, asserts `last-render.png` unchanged and `last-error.txt` non-empty.
- **Missing layout or data file on first boot** — widget must show a default, never crash. Test: Task 2 unit tests `readLayout(filesDir)`/`readData(filesDir)` on a temp dir with no files return the pinned defaults.
- **Corrupt `data.json`** — `SET` must recover instead of discarding the new key. Test: Task 2 unit test `merge` with `"{ not json"` returns `{"key":"value"}`.
- **Quotes and newlines in `--es value`** — must be escaped correctly in JSON and JS. Test: Task 2 unit tests `merge_escapesQuotesAndNewlines` and `script_escapesClosingScriptTag`.
- **Tiny and large widget sizes** — bitmap must match the reported widget size, stay within the `6 * width * height` RemoteViews cap, and be sent with a full `updateAppWidget`. Test: Task 4 device step checks PNG dimensions for a 2x2 and a 4x4 widget and that no bitmap-memory exception appears in logcat.

---

### Task 1: Project scaffold, vendored renderer, and CI build

**Files:**
- Create: `settings.gradle.kts`
- Create: `build.gradle.kts`
- Create: `gradle.properties`
- Create: `gradle/libs.versions.toml`
- Create: `gradle/wrapper/gradle-wrapper.jar`, `gradle-wrapper.properties`, `gradlew`, `gradlew.bat`
- Create: `app/build.gradle.kts`
- Create: `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/kotlin/dev/gonodono/webwidgets/shooter/{WebShooter.kt,WebShot.kt,DelayStrategy.kt,VirtualWebShooter.kt,OverlayWebShooter.kt}`
- Create: `LICENSES.md`
- Create: `.github/workflows/agent-widget.yml`

**Interfaces:**
- Consumes: nothing.
- Produces: buildable `:app:assembleDebug` task and a debug APK artifact `agent-widget-debug.apk`; upstream classes `createWebShooter(context)`, `WebShooter`, `WebShot`, `DelayStrategy` available to later tasks.

- [ ] **Step 1: Copy Gradle scaffolding from upstream**

Copy `settings.gradle.kts`, root `build.gradle.kts`, `gradle.properties`, `gradle/`, `gradlew*` from `gonodono/web-widgets` into ``. Rename module `demo` to `app` in `settings.gradle.kts`.

- [ ] **Step 2: Write `app/build.gradle.kts`**

Keep upstream plugin versions and SDK values from Global Constraints, including `targetSdk = 37`. Do not add AGP migration flags (`android.builtInKotlin`, `android.newDsl`, etc.) to `gradle.properties`. Set `namespace` and `applicationId` to `dev.miyonlama.agentwidget`. Keep `compose = false`; remove Compose dependencies and the Kotlin Compose plugin. Keep `androidx.core.ktx`, `androidx.core.remoteviews`, `androidx.window`, and add `org.jetbrains.kotlinx:kotlinx-coroutines-android` (version pinned in `libs.versions.toml`). Keep `buildConfig = true`. Add `testImplementation("junit:junit:4.13.2")` and `testImplementation` for `org.json:json` (version pinned in `libs.versions.toml`).

- [ ] **Step 3: Vendoring shooter sources**

Copy the five shooter files listed in Files from upstream. In the vendored `WebShooter.kt`, delete the `import dev.gonodono.webwidgets.appSettings` line and change `createWebShooter` to `virtual: Boolean = true` so no `Common.kt` / `BuildConfig` dependency is needed. Do not vendor `WebShooterUtils.kt`. Add `LICENSES.md` containing the upstream MIT license text and the source URL `https://github.com/gonodono/web-widgets`.

- [ ] **Step 4: Write `AndroidManifest.xml`**

Declare `<application>` with `android:label="Agent Widget"`, an `<receiver>` for `.AgentWidgetProvider` with `android:exported="true"`, `APPWIDGET_UPDATE` in its intent filter, metadata `android.appwidget.provider` pointing to `@xml/widget_info`, and the three `.REFRESH`, `.SET`, `.DUMP` actions in the same filter. Add `RECEIVE_BOOT_COMPLETED` permission.

- [ ] **Step 5: Write CI workflow**

`.github/workflows/agent-widget.yml` triggers on push when `**` or the workflow file changes. Steps: `actions/checkout@v4`, `actions/setup-java@v4` with Temurin JDK 17, `android-actions/setup-android@v3`, install `platforms;android-37` and `build-tools;37.0.0`, run `./gradlew :app:assembleDebug :app:testDebugUnitTest` from the project root, upload `app/build/outputs/apk/debug/app-debug.apk` as artifact `agent-widget-debug.apk`.

- [ ] **Step 6: Verify CI build**

Run: push the branch and open the Actions run.
Expected: workflow succeeds, unit-test step passes with no tests yet, artifact `agent-widget-debug.apk` is downloadable.

- [ ] **Step 7: Commit**

`git add . && git commit -m "feat: scaffold agent widget with vendored WebView renderer"`

### Task 2: Config store and data merge

**Files:**
- Create: `app/src/main/kotlin/dev/miyonlama/agentwidget/WidgetConfig.kt`
- Create: `app/src/main/kotlin/dev/miyonlama/agentwidget/AgentData.kt`
- Create: `app/src/test/kotlin/dev/miyonlama/agentwidget/AgentDataTest.kt`

**Interfaces:**
- Consumes: nothing from Task 1 beyond Android/Kotlin stdlib and `org.json`.
- Produces: `object WidgetConfig` with `fun filesDir(context: Context): File`, `fun layoutDir(filesDir: File): File`, `fun readLayout(filesDir: File): String`, `fun readData(filesDir: File): String`, `fun writeData(context: Context, json: String)`, `fun lastPng(context: Context): File`, `fun lastError(context: Context): File`, `fun defaultHtml(): String`; context overloads `layoutDir(context)`, `readLayout(context)`, `readData(context)` delegate to the `File` versions with `filesDir(context)`. `object AgentData` with `fun merge(dataJson: String?, key: String, value: String): String` and `fun script(dataJson: String): String`.

- [ ] **Step 1: Write failing unit tests in `AgentDataTest.kt`**

Test names and assertions:
- `merge_emptyData_returnsSingleKey`: `AgentData.merge(null, "city", "Dhaka")` equals `{"city":"Dhaka"}`.
- `merge_existingKeys_arePreserved`: input `{"a":"1"}`, key `b`, value `2` → `{"a":"1","b":"2"}`.
- `merge_existingKey_isOverwritten`: input `{"a":"1"}`, key `a`, value `9` → `{"a":"9"}`.
- `merge_corruptJson_fallsBackToNewObject`: input `"{ not json"`, key `k`, value `v` → `{"k":"v"}`.
- `merge_escapesQuotesAndNewlines`: value `a"b
c` → parsed JSON value equals `a"b
c`.
- `script_wrapsDataForWebView`: `AgentData.script("{\"a\":1}")` starts with `window.agentData = ` and contains `{"a":1}`.
- `script_escapesClosingScriptTag`: value containing `</script>` is escaped in the emitted string.
- `readLayout_missingFile_returnsDefault`: `WidgetConfig.readLayout(emptyTempDir)` equals `WidgetConfig.defaultHtml()`.
- `readData_missingFile_returnsEmptyObject`: `WidgetConfig.readData(emptyTempDir)` equals `"{}"`.

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests '*AgentDataTest*'` from the project root.
Expected: FAIL — classes not found.

- [ ] **Step 3: Implement `AgentData`**

Use `org.json.JSONObject` for merge. On `JSONException`, start from an empty object. Use `JSONObject.quote` for string values in `script`, and escape `</` as `<\/` before emitting JS. `script` returns `window.agentData = <json>;`.

- [ ] **Step 4: Implement `WidgetConfig`**

`filesDir` = `context.getExternalFilesDir(null)!!`. `layoutDir(filesDir)` = `File(filesDir, "layout")`. `readLayout(filesDir)` returns `File(layoutDir(filesDir), "widget.html")` text or `defaultHtml()` when absent. `readData(filesDir)` returns `File(layoutDir(filesDir), "data.json")` text or `"{}"`. Context overloads pass `filesDir(context)`. `writeData` writes with UTF-8. `lastPng` and `lastError` return files under `filesDir`. `defaultHtml()` returns a minimal dark card that renders `window.agentData.city` or a placeholder.

- [ ] **Step 5: Run tests to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests '*AgentDataTest*'`.
Expected: PASS, all seven tests green.

- [ ] **Step 6: Commit**

`git add app/src && git commit -m "feat: add layout config store and ADB data merge"`

### Task 3: Renderer with JS injection

**Files:**
- Modify: `app/src/main/kotlin/dev/gonodono/webwidgets/shooter/WebShooter.kt`
- Create: `app/src/main/kotlin/dev/miyonlama/agentwidget/HtmlDataUrl.kt`
- Create: `app/src/main/kotlin/dev/miyonlama/agentwidget/WidgetRenderer.kt`
- Create: `app/src/test/kotlin/dev/miyonlama/agentwidget/HtmlDataUrlTest.kt`

**Interfaces:**
- Consumes: `createWebShooter(context)`, `WebShooter`, `WebShot`, `DelayStrategy` from Task 1; `AgentData.script` from Task 2.
- Produces: `object HtmlDataUrl { fun encode(html: String): String }`; `sealed class RenderOutcome { class Success(val bitmap: Bitmap): RenderOutcome(); class Failure(val message: String): RenderOutcome() }`; `class WidgetRenderer(private val context: Context) { suspend fun render(width: Int, height: Int, html: String, dataJson: String): RenderOutcome }`.

- [ ] **Step 1: Write failing unit test in `HtmlDataUrlTest.kt`**

- `encode_producesBase64DataUrl`: `HtmlDataUrl.encode("<h1>hi</h1>")` starts with `data:text/html;base64,` and base64-decodes to `<h1>hi</h1>` in UTF-8.
- `encode_unicodeSurvivesRoundTrip`: `Ljava` text round-trips exactly.

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests '*HtmlDataUrlTest*'`.
Expected: FAIL — class not found.

- [ ] **Step 3: Implement `HtmlDataUrl`**

Build `"data:text/html;base64," + Base64.encodeToString(html.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)`.

- [ ] **Step 4: Extend vendored `WebShooter` with JS injection**

Add `injectJs: String? = null` as the last parameter of `WebShooter.shoot` and `AbstractWebShooter.shootLocked`. After `awaitLoadUrl(url)`, if `injectJs` is non-null, await `webView.evaluateJavascript(injectJs, null)` through a suspend wrapper `suspend fun WebView.evaluate(js: String)` using `suspendCancellableCoroutine`. All existing call sites keep compiling via the default parameter.

- [ ] **Step 5: Implement `WidgetRenderer`**

`render` calls `createWebShooter(context)`, builds `url = HtmlDataUrl.encode(html)` and `js = AgentData.script(dataJson)`, calls `shoot(url, width, height, width, DelayStrategy.DrawIdling, js)` inside `use`, maps `WebShot.Complete` to `Success(bitmap)`, and `WebShot.Error` or thrown exceptions to `Failure(message)`. Never return `Success` with a null bitmap. Before returning `Success`, estimate the cap as `6L * bounds.width * bounds.height` using `WindowManager.currentWindowMetrics.bounds` on API 30+ (fallback `resources.displayMetrics`), and if the bitmap's byte size exceeds it, downsample the bitmap to fit. Keep one bitmap per widget.

- [ ] **Step 6: Run all unit tests**

Run: `./gradlew :app:testDebugUnitTest`.
Expected: PASS, including Task 2 tests.

- [ ] **Step 7: Commit**

`git add app/src && git commit -m "feat: render widget HTML with injected ADB data"`

### Task 4: AppWidgetProvider with REFRESH, SET, DUMP

**Files:**
- Create: `app/src/main/kotlin/dev/miyonlama/agentwidget/AgentActions.kt`
- Create: `app/src/main/kotlin/dev/miyonlama/agentwidget/AgentWidgetProvider.kt`
- Create: `app/src/main/res/layout/widget_image.xml`
- Create: `app/src/main/res/layout/widget_busy.xml`
- Create: `app/src/main/res/layout/widget_error.xml`
- Create: `app/src/main/res/xml/widget_info.xml`

**Interfaces:**
- Consumes: `WidgetConfig`, `AgentData` from Task 2; `WidgetRenderer`, `RenderOutcome` from Task 3.
- Produces: `object AgentActions` with `const val ACTION_REFRESH`, `ACTION_SET`, `ACTION_DUMP`, `EXTRA_KEY`, `EXTRA_VALUE`; `class AgentWidgetProvider : AppWidgetProvider` handling those actions.

- [ ] **Step 1: Define action constants in `AgentActions.kt`**

Values verbatim: `dev.miyonlama.agentwidget.REFRESH`, `dev.miyonlama.agentwidget.SET`, `dev.miyonlama.agentwidget.DUMP`, `key`, `value`.

- [ ] **Step 2: Write widget layouts**

`widget_image.xml` = single `ImageView` id `image` filling parent. `widget_busy.xml` and `widget_error.xml` = single `TextView` id `message` with dark background and light text. `widget_info.xml` declares `initialLayout="@layout/widget_busy"`, `updatePeriodMillis="0"`, and `widgetCategory="home_screen"`.

- [ ] **Step 3: Implement `AgentWidgetProvider`**

`onReceive` dispatches on `intent.action`: `SET` reads `key`/`value`, merges into `WidgetConfig.readData`, writes it, then calls `refresh`; `REFRESH` calls `refresh`; `DUMP` writes `last-error.txt` from a cached field; anything else delegates to `super.onReceive`. The receiver is exported for system `APPWIDGET_UPDATE`; validate that custom intents carry only the three known actions and string `key`/`value` extras, ignore all other extras, never forward nested intents, and create no `PendingIntent` in v1. Any local app can send these broadcasts; `adb shell` cannot satisfy a signature permission, so document this instead of adding one. `refresh` uses `goAsync()`, wraps work in `withTimeoutOrNull(9.seconds)`, reads layout/data, calls `WidgetRenderer.render`, updates every appWidgetId with a full `appWidgetManager.updateAppWidget` call carrying `RemoteViews` (`widget_image` + bitmap, or `widget_error` + message), and finishes the pending result in `finally`. On `Success`, compress the bitmap as PNG to `WidgetConfig.lastPng`. On `Failure`, write the message to `WidgetConfig.lastError` and do not touch `lastPng`.

- [ ] **Step 4: Verify REFRESH and SET on device**

Run: `adb -s <infinix-serial> install -r app-debug.apk`, add widget manually once, then:
`adb shell am broadcast -a dev.miyonlama.agentwidget.SET -p dev.miyonlama.agentwidget --es key city --es value Dhaka`
`adb shell am broadcast -a dev.miyonlama.agentwidget.DUMP -p dev.miyonlama.agentwidget`
`adb pull /sdcard/Android/data/dev.miyonlama.agentwidget/files/layout/data.json`
Expected: pulled JSON contains `"city":"Dhaka"`; `last-error.txt` is absent or empty.

- [ ] **Step 5: Verify broken-template behavior**

Run: push `<html><body><script>$` as `widget.html`, `REFRESH`, `DUMP`, pull `last-render.png` and `last-error.txt`; compare PNG hash with the good render.
Expected: PNG hash unchanged; `last-error.txt` non-empty.

- [ ] **Step 6: Verify widget sizes**

Run: place a 2x2 and a 4x4 widget, `REFRESH`, `DUMP`, `adb pull last-render.png`, inspect dimensions.
Expected: each PNG matches the size reported by `AppWidgetManager` options for that widget; neither exceeds RemoteViews bitmap limits.

- [ ] **Step 7: Run unit tests and commit**

Run: `./gradlew :app:testDebugUnitTest`. Expected: PASS.
`git add app/src && git commit -m "feat: add ADB-controlled app widget provider"`

### Task 5: Boot persistence, templates, and operator README

**Files:**
- Create: `app/src/main/kotlin/dev/miyonlama/agentwidget/BootReceiver.kt`
- Modify: `app/src/main/AndroidManifest.xml`
- Create: `templates/clock/widget.html`
- Create: `templates/prayer/widget.html`
- Create: `templates/calendar/widget.html`
- Create: `README.md`

**Interfaces:**
- Consumes: `AgentActions` and `AgentWidgetProvider` from Task 4; `WidgetConfig` layout dir from Task 2.
- Produces: three push-ready `widget.html` files and documented ADB workflow.

- [ ] **Step 1: Implement `BootReceiver`**

`class BootReceiver : BroadcastReceiver()` with `override fun onReceive(context: Context, intent: Intent)`; when action is `Intent.ACTION_BOOT_COMPLETED`, send `AgentActions.ACTION_REFRESH` targeting the package. Register in manifest with `android:exported="false"` and `BOOT_COMPLETED` intent filter.

- [ ] **Step 2: Write three templates**

Each is a self-contained dark card with inline CSS/JS, reading values from `window.agentData`: `clock` shows time and date; `prayer` shows five prayer labels and times; `calendar` shows a month grid and percentage. Each uses only static markup plus `window.agentData`, no network calls.

- [ ] **Step 3: Write `README.md`**

Document: install command, layout dir path, push command for each template, `REFRESH`, `SET`, `DUMP`, pull commands, `last-error.txt`, XOS battery-saver caveat, and the fact that launcher icons and wallpaper are out of scope.

- [ ] **Step 4: Verify templates on device**

For each template: `adb push <template> /sdcard/Android/data/dev.miyonlama.agentwidget/files/layout/widget.html`, `REFRESH`, `DUMP`, `adb pull last-render.png`.
Expected: three distinct PNGs, no `last-error.txt` after each successful render.

- [ ] **Step 5: Verify boot receiver registration**

Run: `adb shell dumpsys package dev.miyonlama.agentwidget | grep RECEIVE_BOOT_COMPLETED`.
Expected: permission and receiver listed.

- [ ] **Step 6: Commit**

`git add . && git commit -m "feat: add boot refresh, templates, and ADB operator guide"`