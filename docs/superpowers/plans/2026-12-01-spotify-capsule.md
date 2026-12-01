# Spotify Capsule Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the large demo player with the compact warm-toned now-playing capsule approved in `docs/superpowers/specs/2026-12-01-spotify-capsule-design.md`.

**Architecture:** Keep the fixture standalone: HTML/CSS and small inline data-binding script, flat JSON string values, local artwork/font, and existing Node tests. Then use the existing device QA script to render and restore the connected widget.

**Tech Stack:** HTML, CSS, inline JavaScript, JSON, Node.js `node:test`, Android ADB. No new dependencies.

**Spec:** `docs/superpowers/specs/2026-12-01-spotify-capsule-design.md`

## Global Constraints

- No sign-in, API, playback, active controls, or remote requests.
- No Spotify branding, official cover art, or real-person metadata. Use fictional copy and original local artwork.
- Keep one standalone HTML/CSS file and a flat string-map data file.
- Preserve device backup and restoration requirements for QA.

## Review Focus

- Hostile title, artist, or badge strings must render as text, never HTML; test with markup-like input.
- Missing data must show safe defaults; test empty object.
- Malformed, negative, and over-100 progress must stay within 0–100; test all three.
- Long title and artist must not clip or overlap in the short home frame; inspect the actual 598×149 home capture.
- Local cover and font must resolve without network access; test every referenced resource and inspect device rendering.

---

### Task 1: Rebuild the static capsule fixture

**Files:**
- Modify: `templates/spotify/widget.html`
- Modify: `templates/spotify/data.json`
- Modify: `templates/spotify/widget.test.mjs`
- Modify: `README.md` Spotify fixture section
- Replace: `templates/spotify/assets/qa-spotify-cover.png`
- Keep: `templates/spotify/assets/qa-spotify-font.ttf` and `OFL.txt`

**Interfaces:**
- Consumes: flat `window.agentData` map.
- Produces: text nodes for `title`, `artist`, `badge`, `elapsed`, and `remaining`; sets `progress-fill` width from string `progress`.
- Data keys: `title`, `artist`, `badge`, `elapsed`, `remaining`, `progress`. All values are strings.

- [x] **Step 1: Update fixture tests first**
  - Expect exactly the six approved keys and string values.
  - Render five text fields plus `progress-fill`; assert hostile title/artist/badge values stay in `textContent`.
  - Assert empty data uses safe defaults and malformed, negative, and over-100 progress maps to `0%`, `0%`, and `100%`.
  - Assert capsule markup includes badge, exactly five static dots, progress labels, no buttons, and only packaged local resources.

- [x] **Step 2: Run tests to verify they fail**
  - Run: `node --test templates/spotify/widget.test.mjs`
  - Expected: FAIL because current fixture still exposes album/duration fields and full-player markup.

- [x] **Step 3: Implement the approved capsule**
  - Replace full-player layout with a rounded dark capsule, small 3:4 original red-brown book-cover art, compact title/artist, top-right badge, elapsed/progress/remaining row, and five centered dots.
  - Add warm blurred amber/red background light; remove large cover layout and transport controls.
  - Keep body background transparent, static content, local resources, text-only data insertion, and 0–100 progress clamping.
  - Use sample fictional values `The Lantern Archive`, `Mira Vale`, `8d`, `44p`, `−281p`, and `30`.
  - Update README wording and data-key list.

- [x] **Step 4: Run fixture tests**
  - Run: `node --test templates/spotify/widget.test.mjs`
  - Expected: all tests pass; every local asset resolves.

### Task 2: Verify device rendering and restoration

**Files:**
- Modify: `.superpowers/sdd/2026-12-01-spotify-widget-qa/qa-device.ps1`
- Modify: `.superpowers/sdd/2026-12-01-spotify-widget-qa/check_capture.py`
- Captures: `C:/Users/lamam/AppData/Local/Temp/opencode/spotify-widget-qa/run-mx3mite5/captures/`
- Device: `192.168.101.8:5555`

**Interfaces:**
- Consumes: passing fixture and existing QA backups.
- Produces: 720×360 render, empty-data render, 598×149 home-frame render when available, and byte-verified restored device files.

- [x] **Step 1: Run unit tests and build debug APK**
  - Set JAVA_HOME to the installed JDK 17 and ANDROID_HOME/ANDROID_SDK_ROOT to the installed SDK. Run: ./gradlew.bat :app:testDebugUnitTest :app:assembleDebug --no-daemon "-Dorg.gradle.jvmargs=-Xmx1024m -Dfile.encoding=UTF-8" "-Dorg.gradle.workers.max=1"
  - Expected: unit tests pass and app/build/outputs/apk/debug/app-debug.apk exists.
- [x] **Step 2: Verify backup state before device changes**
  - Confirm backup hashes for `layout/widget.html`, `layout/data.json`, and `last-render.png`; confirm `last-error.txt` and `layout/assets` were absent.
  - Refuse to continue if the device no longer matches recorded pre-QA state.

- [x] **Step 3: Run device QA and inspect captures**
  - Run: `powershell.exe -NoProfile -ExecutionPolicy Bypass -File .superpowers/sdd/2026-12-01-spotify-widget-qa/qa-device.ps1`
  - Expected: script renders fixture and empty-data states, captures the installed frame when present, then restores device files and removes QA assets in `finally`.
  - Inspect `spotify-720x360.png`, `spotify-defaults.png`, and `spotify-home-frame.png` when present for matching capsule proportions, readable long labels, loaded cover/font, and transparent corners.

- [x] **Step 4: Verify device restoration**
  - Compare device hashes to backups; verify QA assets are absent and the prior `layout/assets` absence is preserved.
  - Expected: `QA_PASS` and byte-identical restored files.
