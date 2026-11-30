# Transparent Canvas Widget Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make the widget canvas transparent and responsive so the layout recomposes for each frame size instead of scaling one fixed bitmap.

**Architecture:** Render HTML at the launcher-reported frame size onto a transparent canvas. The three bundled templates draw their own background as a shape element and size text relative to the frame. The agent API and the plain-HTML storage format stay unchanged.

**Tech Stack:** Kotlin, AGP 9.2.1 built-in Kotlin, vendored WebView shooter, JUnit4, existing Compose GUI and ADB broadcasts.

**Spec:** docs/superpowers/specs/2026-11-30-transparent-canvas-design.md

## Global Constraints

- AGP 9.2.1, compileSdk 37, minSdk 26, targetSdk 37, Java 17.
- Application ID dev.miyonlama.agentwidget.
- Agent API unchanged: SET, REFRESH, RENDER_TEST, DUMP.
- Layout dir /sdcard/Android/data/dev.miyonlama.agentwidget/files/layout/.
- Layout stays plain widget.html; data stays a flat string map in data.json.
- RENDER_TEST renders at 720x360 and remains the ADB verification path.
- Target device: Infinix X6728B, Android 15 / API 35, density 320 (2x), Nova launcher.
- Capture is currently opaque white: probe with background:transparent returned corner alpha 255.
- No copy-on-first-run; template taps load editor state only.
- Last write wins between GUI Apply and agent SET; writes stay atomic.
- widget_image.xml keeps fitCenter for the first device pass; change only on visible defect.

## Review Focus

- Transparent canvas — a template with no background shape must produce corner alpha 0, not opaque white. Test: Task 2 device alpha probe.
- Reported frame height disagrees with visible frame (13dp vs 45dp) — sizing must follow reported values without a degenerate height. Test: Task 1 WidgetSizingTest.smallReportedFrame_followsSizeWithAspectFloor.
- Extremely small frame — 1x1dp options must not crash or produce a zero-size bitmap. Test: Task 1 WidgetSizingTest.tinyFrame_usesGuard.
- Rounded background shape at the frame edge — must keep alpha at the corners after capture and RemoteViews. Test: Task 3 device screenshot of the home widget.
- Agent template with opaque fixed-px HTML — renderer must not rewrite it; documented caveat only. Test: Task 3 device push of a custom opaque template.
- Agent SET while GUI open — home widget and open editor both update. Test: Task 3 device step.

---

### Task 1: Frame sizing follows the reported size

**Files:**
- Modify: app/src/main/kotlin/dev/miyonlama/agentwidget/WidgetSizing.kt
- Modify: app/src/test/kotlin/dev/miyonlama/agentwidget/WidgetSizingTest.kt

**Interfaces:**
- Consumes: existing `object WidgetSizing { fun size(widthDp: Int, heightDp: Int, density: Float): Pair<Int, Int> }`.
- Produces: same signature, new behavior: `width = max((widthDp * density).toInt(), 64)`; `height = max((heightDp * density).toInt(), width / 4, 64)`. Remove the 720x360 floor.

- [ ] **Step 1: Replace the tests with frame-following expectations**

In WidgetSizingTest.kt:
- `smallReportedFrame_followsSizeWithAspectFloor`: `size(164, 13, 2f)` returns `328 to 82`.
- `normalFrame_isRespected`: `size(500, 300, 2f)` returns `1000 to 600`.
- `tinyFrame_usesGuard`: `size(1, 1, 2f)` returns `64 to 64`.

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests '*WidgetSizingTest*'`
Expected: FAIL — old 720x360 expectations.

- [ ] **Step 3: Implement the new sizing rule**

In WidgetSizing.kt, replace MIN_WIDTH/MIN_HEIGHT with a 64px guard and a width/4 aspect floor, using the formula in Interfaces.

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests '*WidgetSizingTest*'`
Expected: PASS.

- [ ] **Step 5: Commit**

`git add app/src && git commit -m "refactor: size widget renders from reported frame"`

### Task 2: Transparent capture

**Files:**
- Modify: app/src/main/kotlin/dev/gonodono/webwidgets/shooter/WebShooter.kt
- Modify: app/src/main/kotlin/dev/gonodono/webwidgets/shooter/VirtualWebShooter.kt
- Create (only if the alpha probe still fails): app/src/main/kotlin/dev/miyonlama/agentwidget/AlphaKey.kt
- Test (only if AlphaKey is needed): app/src/test/kotlin/dev/miyonlama/agentwidget/AlphaKeyTest.kt

**Interfaces:**
- Consumes: `createWebShooter(context)`, `shooter.shoot(url, width, maxHeight, layoutWidth, delayStrategy, injectJs)`, `WebShot.Complete(bitmap)`.
- Produces: a bitmap whose pixels keep alpha from the HTML canvas; same render API.
- Optional fallback: `object AlphaKey { fun key(pixel: Int): Int }`, pure, maps exact magenta 0xFFFF00FF to 0x00000000 and leaves other pixels unchanged.

- [ ] **Step 1: Record the failing alpha probe**

Push a transparent probe page with a red box at 120,60 size 300x140 to layout/widget.html, run RENDER_TEST, pull last-render.png, read pixel (5,5).
Run: device ADB commands on 192.168.101.8:5555.
Expected: RED — corner pixel is 255,255,255,255 (alpha 255).

- [ ] **Step 2: Make the shooter canvas transparent**

In WebShooter.kt, set `WebShooterWebView` background to `Color.TRANSPARENT` in init and create the capture bitmap with `Bitmap.Config.ARGB_8888`. In VirtualWebShooter.kt, set the Presentation window background to a transparent ColorDrawable before show().

- [ ] **Step 3: Verify alpha on device**

Build and install, launch GuiActivity once, repeat Step 1.
Expected: GREEN — corner alpha 0, box centre alpha 255 with red color.

- [ ] **Step 4: Fallback only if Step 3 is still opaque**

If corner alpha is still 255, write AlphaKeyTest first (`key(0xFFFF00FF)` returns 0, `key(0xFF112233)` is unchanged), watch it fail, implement AlphaKey.key, then apply the mapping to captured pixels in WidgetRenderer using a magenta sentinel in bundled templates. Document the reserved color in README.

- [ ] **Step 5: Run full suite and commit**

Run: `./gradlew :app:assembleDebug :app:testDebugUnitTest`
Expected: BUILD SUCCESSFUL.
`git add app/src && git commit -m "feat: capture widget HTML with transparency"`

### Task 3: Responsive transparent templates and documentation

**Files:**
- Modify: templates/clock/widget.html, templates/prayer/widget.html, templates/calendar/widget.html
- Modify: app/src/main/assets/templates/clock/widget.html, app/src/main/assets/templates/prayer/widget.html, app/src/main/assets/templates/calendar/widget.html
- Modify: README.md

**Interfaces:**
- Consumes: transparent capture from Task 2 and frame sizing from Task 1.
- Produces: three bundled templates that fill any frame with a transparent root and a `.bg` shape; no new file format or API.

- [ ] **Step 1: Rewrite the clock template**

Use `html,body{margin:0;height:100%;background:transparent}`, include a viewport meta tag, and draw `.bg{position:absolute;inset:0;background:#0b0b0d;border-radius:18px}`. Keep date, time and city IDs. Replace fixed 96px/22px sizes with `clamp()` values based on `vw`/`vh`.

- [ ] **Step 2: Rewrite prayer and calendar the same way**

Keep their existing data IDs. Replace fixed 160px body height with 100% and the same `.bg` shape. Copy all three files verbatim into app/src/main/assets/templates/.

- [ ] **Step 3: Verify RENDER_TEST output**

Run RENDER_TEST and pull last-render.png.
Expected: 720x360 PNG, corner alpha 0, dark rounded background fills the image, text visible.

- [ ] **Step 4: Verify on the home screen**

Install, launch GuiActivity once, send REFRESH, press HOME, capture the screen.
Expected: the Nova widget shows the full clock with transparent surroundings and no opaque letterbox.

- [ ] **Step 5: Verify agent and GUI still share state**

With the GUI open, send SET for city and RENDER_TEST.
Expected: the editor and home widget both show the new value; no crash or blank render.

- [ ] **Step 6: Update README**

Document the transparent canvas model, that custom templates need a transparent root and relative sizing, and the magenta caveat only if the fallback shipped. Keep the ADB command list unchanged.

- [ ] **Step 7: Run full suite and commit**

Run: `./gradlew :app:assembleDebug :app:testDebugUnitTest`
Expected: BUILD SUCCESSFUL.
`git add templates app/src/main/assets README.md && git commit -m "feat: responsive transparent widget templates"`
