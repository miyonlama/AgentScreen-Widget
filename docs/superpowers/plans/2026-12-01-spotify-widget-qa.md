# Spotify-style QA fixture Implementation Plan

> Superseded visual direction: use `docs/superpowers/specs/2026-12-01-spotify-capsule-design.md` and `docs/superpowers/plans/2026-12-01-spotify-capsule.md` for the current compact fixture and final device QA.

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a reusable Spotify-inspired static music-player fixture and verify local assets and Android rendering.

**Architecture:** Keep the widget as plain HTML/CSS and flat string JSON under `templates/spotify/`. Use the existing local-asset renderer, then install the fixture temporarily while backing up and restoring device layout and render files.

**Tech Stack:** HTML, CSS, JSON, Node.js `node:test`, Android Gradle, ADB.

**Spec:** `docs/superpowers/specs/2026-11-30-spotify-widget-qa-design.md`

## Global Constraints

- No Spotify login, API, audio playback, or working buttons. Renderer produces a static bitmap, so playback controls are illustrative only.
- Do not use Spotify's logo, official cover art, or misleading artist identity.
- Keep the template as plain HTML/CSS and data as a flat string map.
- Device: `192.168.101.8:5555`. Validate `RENDER_TEST` at 720×360 and the existing home widget when available. Restore device state after capture.
- Preserve all unrelated user files, assets, widget data, and renders on the device.

## Review Focus

- Empty or missing metadata must use readable defaults; render `{}` and confirm a nonblank PNG without an error.
- Long title and artist text must wrap or truncate without overlapping controls; inspect the seeded long-title capture.
- Cover image and font must resolve locally; verify asset files, then inspect rendered art and type. Existing resolver tests cover missing and unsupported assets.
- Fixture must contain no remote resources; assert that in `widget.test.mjs`.
- Home-widget aspect ratio and transparent outer corners must remain clean; inspect 720×360 and actual-frame captures when a widget exists.

---

### Task 1: Add the reusable music-player fixture

**Files:**
- Create: `templates/spotify/widget.html`
- Create: `templates/spotify/data.json`
- Create: `templates/spotify/assets/qa-spotify-cover.png`
- Create: `templates/spotify/assets/qa-spotify-font.ttf` (Space Grotesk variable font)
- Create: `templates/spotify/assets/OFL.txt`
- Create: `templates/spotify/widget.test.mjs`
- Modify: `README.md`

**Interfaces:**
- Consumes: `window.agentData` injected by the existing renderer.
- Produces: string keys `title`, `artist`, `album`, `elapsed`, `duration`, and `progress`. Missing text defaults to `Untitled track`, `Unknown artist`, `Demo session`, `0:00`, and `0:00`; invalid progress defaults to `0` and valid progress clamps to 0–100.
- Local URLs: `assets/qa-spotify-cover.png` and `assets/qa-spotify-font.ttf`.

- [x] **Step 1: Write behavioral fixture tests**

In `templates/spotify/widget.test.mjs`, use Node's test runner to execute the template's actual inline script in a minimal DOM shim. Assert supplied metadata renders as text, missing fields use exact defaults, markup-like input never enters `innerHTML`, and negative, invalid, and over-100 progress values resolve to safe widths. Assert data remains a flat string map, local image/font/license files exist, and resource URLs remain local.

- [x] **Step 2: Run the verification script and confirm it fails**

Run: `node --test templates/spotify/widget.test.mjs`
Expected: failure because fixture files do not exist yet.

- [x] **Step 3: Create fixture assets and template**

Create original square PNG cover art locally with Pillow: abstract rainy-night drive, reflective emerald and amber light, editorial album-cover style, no text, logos, or people. Save as `assets/qa-spotify-cover.png`. Download `SpaceGrotesk[wght].ttf` and its SIL Open Font License 1.1 from the official `google/fonts/ofl/spacegrotesk/` directory into the fixture's font and license files.

Create transparent-root responsive widget. Place square art left and metadata, progress, elapsed/duration, and decorative previous/play/next controls right. Use a near-black gradient surface, green progress accent, local `@font-face`, subtle shadow, outlined accent text, and safe truncation. Seed fictional data: title `The City Starts to Glow at 2AM`, artist `Glass Harbor`, album `Late Nights / Demo Session`, elapsed `1:42`, duration `4:08`, progress `41`. Insert data only through `textContent`.

- [x] **Step 4: Document the fixture**

Add a short README section with the fixture path, supported sample data keys, and a note that controls are static QA decoration.

- [x] **Step 5: Run the fixture verification script**

Run: `node --test templates/spotify/widget.test.mjs`
Expected: metadata, defaults, unsafe-text, progress-boundary, flat-data, and local-asset tests pass.

### Task 2: Verify rendering and restore device state

**Files:**
- No source changes; temporary QA captures go under `C:/Users/lamam/AppData/Local/Temp/opencode/spotify-widget-qa/`.

**Interfaces:**
- Consumes: Task 1 fixture and existing ADB broadcast actions.
- Produces: verified 720×360 PNG, optional real-frame PNG, and restored device files.

- [x] **Step 1: Run unit tests and build the debug APK**

Set `JAVA_HOME` to `C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot`; set `ANDROID_HOME` and `ANDROID_SDK_ROOT` to `C:\Users\lamam\AppData\Local\Android\Sdk`. Run: `./gradlew.bat :app:testDebugUnitTest :app:assembleDebug --no-daemon "-Dorg.gradle.jvmargs=-Xmx1024m -Dfile.encoding=UTF-8" "-Dorg.gradle.workers.max=1"`
Expected: all unit tests pass and `app/build/outputs/apk/debug/app-debug.apk` exists.

- [x] **Step 2: Back up exact device files before installation**

Use `adb -s 192.168.101.8:5555`. Record whether each of `layout/widget.html`, `layout/data.json`, `last-render.png`, and `last-error.txt` exists under `/sdcard/Android/data/dev.miyonlama.agentwidget/files/`; pull each existing file into the temporary QA folder. Confirm unique QA asset filenames do not already exist before pushing.

- [ ] **Step 3: Install and render the populated fixture**

Install with `adb -s 192.168.101.8:5555 install -r app/build/outputs/apk/debug/app-debug.apk`. Push fixture HTML, JSON, cover, and font to the app's `layout/` paths, using remote filenames `qa-spotify-cover.png` and `qa-spotify-font.ttf`. Send `adb -s 192.168.101.8:5555 shell am broadcast -a dev.miyonlama.agentwidget.REFRESH -p dev.miyonlama.agentwidget`, then the same command with `RENDER_TEST`. Pull `last-render.png` as `spotify-720x360.png`. Confirm `last-error.txt` is absent or empty. Inspect cover art, type, long text, controls, gradients, shadows, outline, and transparent corners.

- [ ] **Step 4: Verify missing-data defaults and the home frame**

Temporarily write `{}` to device `layout/data.json`, send `RENDER_TEST`, and inspect a nonblank fallback capture with no render error. Restore fixture JSON and send `REFRESH`. When an installed widget instance exists, pull the updated `last-render.png` as `spotify-home-frame.png` and inspect it for clipping.

- [ ] **Step 5: Restore original device state and verify restoration**

Use a PowerShell `try/finally` sequence. Restore each backed-up file and refresh the widget. Delete a file only when it was absent before QA; remove only unique QA asset files. Restore original render and error files after refresh. Pull restored files for byte comparison; confirm they match and no unique QA assets remain.
