# Agent customization toolkit Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add safe local image/font assets and practical CSS examples, while matching editor preview to the installed widget frame.

**Architecture:** Keep `widget.html` and flat `data.json` as the widget contract. Resolve only relative assets inside `layout/assets/` through a restricted WebView request hook; use CSS for visual effects. Read preview dimensions from the first installed widget, with 720x360 fallback.

**Tech Stack:** Kotlin, Android WebView, Jetpack Compose, CSS, JUnit.

**Spec:** `docs/superpowers/specs/2026-11-30-agent-customization-toolkit-design.md`

## Global Constraints

- Keep plain `widget.html` and flat string map `data.json` as the complete widget contract.
- Store assets under `layout/assets/`; reject traversal and remote requests.
- Keep gradients, shadows, borders, and text effects in normal CSS.
- Preview first installed widget's reported frame; use 720x360 when no valid frame exists.
- Do not add a visual editor, new layout schema, formula language, tap regions, animation, or remote asset support.
- Preserve current uncommitted preview-sizing edits; do not overwrite them.

## Review Focus

- Missing or invalid widget dimensions must use stable preview fallback; test `previewSize_withoutWidget_usesStableCanvas` and add invalid-dimension coverage.
- Encoded traversal must not escape asset root; test `resolve_encodedTraversal_returnsNull`.
- Missing and unsupported assets must be rejected without crashing render; test `resolve_missingOrUnsupportedAsset_returnsNull` and verify a missing-asset render on-device.
- External HTTP(S), file, and content requests must be blocked; test `isBlocked_remoteRequest_returnsTrue` and verify blocked response on-device.
- Spaces and percent-encoded filenames must resolve safely; test `resolve_encodedFilename_returnsAsset`.

---

## File Map

- Modify `app/src/main/kotlin/dev/miyonlama/agentwidget/WidgetSizing.kt` and its unit test for frame conversion and fallback.
- Modify `app/src/main/kotlin/dev/miyonlama/agentwidget/GuiActivity.kt` for AppWidgetManager lookup and preview aspect ratio.
- Modify `app/src/main/kotlin/dev/miyonlama/agentwidget/AgentWidgetProvider.kt` to re-render after launcher-reported resize.
- Add `WidgetAssetResolver.kt` and `WidgetAssetResolverTest.kt` for scoped asset lookup and MIME types.
- Modify `WidgetConfig.kt`, `WidgetRenderer.kt`, and the WebShooter files under `app/src/main/kotlin/dev/gonodono/webwidgets/shooter/` to serve local assets and block network requests.
- Modify source and bundled clock templates, which must remain byte-for-byte equivalent.
- Modify `README.md` with supported asset paths, ADB commands, and CSS recipes.

### Task 1: Match editor preview to widget frame

**Files:**
- Modify: `app/src/main/kotlin/dev/miyonlama/agentwidget/WidgetSizing.kt`
- Modify: `app/src/test/kotlin/dev/miyonlama/agentwidget/WidgetSizingTest.kt`
- Modify: `app/src/main/kotlin/dev/miyonlama/agentwidget/GuiActivity.kt`
- Modify: `app/src/main/kotlin/dev/miyonlama/agentwidget/AgentWidgetProvider.kt`

**Interfaces:**
- Produces: `WidgetSizing.previewSize(widthDp: Int?, heightDp: Int?, density: Float): Pair<Int, Int>`; invalid or absent dimensions return `720 to 360`, otherwise reuse `WidgetSizing.size`.
- Produces: `AgentWidgetProvider.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)` refreshes the changed widget through the existing refresh path.

- [x] **Step 1: Run existing sizing tests and confirm current-frame test fails**

Run: `./gradlew.bat :app:testDebugUnitTest --tests '*WidgetSizingTest*' --no-daemon "-Dorg.gradle.jvmargs=-Xmx1024m -Dfile.encoding=UTF-8" "-Dorg.gradle.workers.max=1"`
Expected: `previewSize_usesCurrentWidgetFrame` fails because current helper returns fixed 720x360.

- [x] **Step 2: Add fallback test for invalid dimensions**

Add `previewSize_invalidDimensions_usesStableCanvas` and assert `WidgetSizing.previewSize(0, 0, 2f) == 720 to 360`.

- [x] **Step 3: Implement preview sizing and frame-aware rendering**

Read first widget ID from `AppWidgetManager` in `GuiActivity`, read `OPTION_APPWIDGET_MIN_WIDTH` and `OPTION_APPWIDGET_MIN_HEIGHT`, pass dimensions through `previewSize`, and constrain preview image with its width/height aspect ratio and 180dp maximum height. Refresh the affected widget from `onAppWidgetOptionsChanged`.

- [x] **Step 4: Run sizing tests**

Run the focused command from Step 1.
Expected: all `WidgetSizingTest` tests pass.

### Task 2: Serve scoped local assets

**Files:**
- Create: `app/src/main/kotlin/dev/miyonlama/agentwidget/WidgetAssetResolver.kt`
- Create: `app/src/test/kotlin/dev/miyonlama/agentwidget/WidgetAssetResolverTest.kt`
- Modify: `app/src/main/kotlin/dev/miyonlama/agentwidget/WidgetConfig.kt`
- Modify: `app/src/main/kotlin/dev/miyonlama/agentwidget/WidgetRenderer.kt`
- Modify: `app/src/main/kotlin/dev/gonodono/webwidgets/shooter/WebShooter.kt`, `VirtualWebShooter.kt`, and `OverlayWebShooter.kt`

**Interfaces:**
- Produces: `WidgetConfig.assetsDir(filesDir: File): File` returns `layout/assets`.
- Produces: `data class WidgetAsset(val file: File, val mimeType: String)` and `WidgetAssetResolver(assetsDir: File).resolve(url: String): WidgetAsset?`; accept only `https://agentwidget.local/assets/<relative-path>` and return canonical in-root file plus MIME type. Also `isBlocked(url: String): Boolean` returns true for disallowed file, content, and HTTP(S) URLs.
- Produces: `suspend fun createWebShooter(context: Context, virtual: Boolean = true, requestHandler: ((WebResourceRequest) -> WebResourceResponse?)? = null): WebShooter`. Preserve existing default behavior when no handler is supplied.

- [ ] **Step 1: Add resolver tests**

Test valid PNG and WOFF2 assets, encoded filenames, encoded traversal, missing files, unsupported extensions, external hosts, and blocked-request classification with `TemporaryFolder`.

- [ ] **Step 2: Run resolver tests and confirm they fail**

Run: `./gradlew.bat :app:testDebugUnitTest --tests '*WidgetAssetResolverTest*' --no-daemon "-Dorg.gradle.jvmargs=-Xmx1024m -Dfile.encoding=UTF-8" "-Dorg.gradle.workers.max=1"`
Expected: compilation fails because resolver types do not exist.

- [ ] **Step 3: Implement canonical scoped asset resolution**

Add `WidgetAsset` with file and MIME type; allow PNG, JPEG, WebP, TTF, OTF, WOFF, and WOFF2. Decode URL paths, canonicalize paths, reject root escapes, missing files, and unsupported extensions.

- [ ] **Step 4: Add scoped request interception**

Inject `<base href="https://agentwidget.local/">` into rendered HTML. Pass a request handler through the WebShooter factory; serve allowed assets from `layout/assets`, return blocked responses for other HTTP(S), file, and content URLs, and preserve existing handling for data/blob URLs. Forward the handler through the temporary page-load client.

- [ ] **Step 5: Run resolver tests**

Run the focused command from Step 2.
Expected: all resolver tests pass.

### Task 3: Add visible styling recipes and agent documentation

**Files:**
- Modify: `templates/clock/widget.html`
- Modify: `app/src/main/assets/templates/clock/widget.html`
- Modify: `README.md`

**Interfaces:**
- Consumes: relative local asset URLs from Task 2 and frame-sized renders from Task 1.
- Produces: clock example showing gradient fill, outlined/shadowed display text, and compact short-frame CSS; README explains image/font paths and upload workflow.

- [ ] **Step 1: Update clock template CSS examples**

Add a subtle CSS gradient, text stroke and shadow, and a short-frame rule that keeps date, time, and city visible. Keep the transparent root and existing data bindings unchanged.

- [ ] **Step 2: Copy source template to bundled Android template**

Make `app/src/main/assets/templates/clock/widget.html` byte-for-byte equal to `templates/clock/widget.html`.

- [ ] **Step 3: Document asset and CSS workflow**

Document supported asset types, the relative `assets/photo.jpg` and `assets/Display.woff2` references, an `@font-face` example, CSS gradient/shadow/text-stroke recipes, and `adb shell mkdir -p <device-layout>/assets` followed by recursive `adb push assets/ <device-layout>/assets/`. State that remote assets and animation remain unsupported.

- [ ] **Step 4: Verify source and bundled template match**

Run a byte comparison between both clock template paths.
Expected: identical contents.

### Task 4: Run integrated checks and device verification

**Files:**
- No new files; verify Tasks 1-3.

- [ ] **Step 1: Run complete unit tests and debug build**

Run: `./gradlew.bat :app:testDebugUnitTest :app:assembleDebug --no-daemon "-Dorg.gradle.jvmargs=-Xmx1024m -Dfile.encoding=UTF-8" "-Dorg.gradle.workers.max=1"`
Expected: build succeeds and all unit tests pass.

- [ ] **Step 2: Install and verify on the attached device**

Install the debug APK on `192.168.101.8:5555`. Create remote `layout/assets/`, then push a temporary photo and font with recursive `adb push assets/ /sdcard/Android/data/dev.miyonlama.agentwidget/files/layout/assets/`. Render at the installed and resized widget frames, then run `RENDER_TEST` at 720x360.

- [ ] **Step 3: Inspect renders and request behavior**

Confirm preview matches original and resized home frames, all clock fields remain visible in the short frame, CSS effects render, local image/font requests load, a missing asset does not fail rendering, transparent pixels remain transparent, and an external URL is blocked.

Expected: both sizes render without error; `DUMP` reports no render error.
