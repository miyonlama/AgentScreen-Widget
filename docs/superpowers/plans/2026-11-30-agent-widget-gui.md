# Agent Widget GUI Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox syntax for tracking.

**Goal:** Give the agent-controlled widget app a Compose GUI for humans without changing the ADB API or adding a second source of truth.

**Architecture:** Replace the invisible host activity with one Compose activity showing Templates, Edit and Fields tabs around a shared live preview. All tabs read and write the same widget.html / data.json through WidgetConfig; a local broadcast from the provider refreshes an open editor when an agent writes over ADB.

**Tech Stack:** Kotlin, Jetpack Compose + Material 3, AGP 9.2.1 built-in Kotlin, JUnit4, existing WebView renderer.

**Spec:** docs/superpowers/specs/2026-11-30-agent-widget-gui-design.md

## Global Constraints

- AGP 9.2.1, Kotlin built in, compileSdk 37, minSdk 26, targetSdk 37, Java 17.
- Application ID dev.miyonlama.agentwidget.
- Agent API unchanged: SET, REFRESH, RENDER_TEST, DUMP.
- Layout dir /sdcard/Android/data/dev.miyonlama.agentwidget/files/layout/.
- Templates are plain HTML; no new layout format.
- Bundled templates: Clock, Prayer, Calendar from templates/{clock,prayer,calendar}/widget.html.
- No copy-on-first-run; tapping a template loads editor state only.
- Missing widget.html falls back to WidgetConfig.defaultHtml(); missing data.json falls back to "{}".
- Last write wins between human Apply and agent SET; writes stay atomic.
- Target device: Infinix X6728B, Android 15 / API 35.

## Review Focus

- Agent edits while editor is open — an agent SET or pushed HTML must reload the editor without backgrounding. Test: Task 2 local broadcast registration plus device step.
- Missing files on fresh install — editor must show default HTML and empty data, not crash. Test: Task 1 EditorStoreTest.load_missingFiles_returnsDefaults.
- Template tap destroying custom HTML — tapping must only load editor state; nothing written until Apply. Test: Task 1 EditorStoreTest.selectTemplate_doesNotWriteLiveFile.
- Broken HTML — preview shows error, live widget keeps last good render. Test: Task 3 device step with malformed HTML.
- Concurrent writes — no partial file. Test: existing WidgetConfigTest.writeData_atomic_replacesFileWithFullJson plus FieldOps tests.

---

### Task 1: Editor state, field operations and agent sync

**Files:**
- Create: app/src/main/kotlin/dev/miyonlama/agentwidget/FieldOps.kt
- Create: app/src/main/kotlin/dev/miyonlama/agentwidget/EditorStore.kt
- Create: app/src/main/kotlin/dev/miyonlama/agentwidget/AgentSync.kt
- Create: app/src/test/kotlin/dev/miyonlama/agentwidget/FieldOpsTest.kt
- Create: app/src/test/kotlin/dev/miyonlama/agentwidget/EditorStoreTest.kt
- Modify: app/src/main/kotlin/dev/miyonlama/agentwidget/AgentWidgetProvider.kt

**Interfaces:**
- Consumes: WidgetConfig.readLayout, readData, writeData, layoutDir, defaultHtml from the earlier plan.
- Produces: object FieldOps with fun set(json: String, key: String, value: String): String, fun remove(json: String, key: String): String, fun keys(json: String): List<String>; data class EditorState(val html: String, val dataJson: String, val isDefault: Boolean); class EditorStore(filesDir: File, assets: TemplateAssets) with fun load(): EditorState, fun saveHtml(html: String), fun saveData(json: String), fun templateNames(): List<String>, fun templateHtml(name: String): String; interface TemplateAssets with fun names(): List<String>, fun read(name: String): String; object AgentSync with const val ACTION_STATE_CHANGED: String and fun notify(context: Context).

- [ ] **Step 1: Write failing tests for field operations**

In FieldOpsTest.kt:
- set_newKey_isAdded: set("{}", "city", "Dhaka") returns an object with city Dhaka.
- set_existingKey_isOverwritten: set("{"city":"Old"}", "city", "Dhaka") gives city Dhaka.
- remove_key_isGone: remove("{"a":"1","b":"2"}", "a") leaves only b.
- keys_returnsSortedNames: keys("{"b":"2","a":"1"}") returns ["a","b"].

- [ ] **Step 2: Run tests to verify they fail**

Run: ./gradlew :app:testDebugUnitTest --tests '*FieldOpsTest*'
Expected: FAIL — unresolved FieldOps.

- [ ] **Step 3: Implement FieldOps with org.json.JSONObject**

Use JSONObject for mutation; sort the result of keys().

- [ ] **Step 4: Write failing tests for EditorStore**

In EditorStoreTest.kt, with a TemporaryFolder and a fake TemplateAssets returning names ["Clock"] and HTML "<h1>clock</h1>":
- load_missingFiles_returnsDefaults: load().html equals WidgetConfig.defaultHtml(), dataJson "{}", isDefault true.
- load_existingFiles_returnsFileContents: after saveHtml("<h1>x</h1>") and saveData("{"a":"1"}"), load() returns those values and isDefault false.
- selectTemplate_doesNotWriteLiveFile: templateHtml("Clock") returns the fake HTML and WidgetConfig.readLayout(root) still equals defaultHtml().
- saveHtml_writesAtomicFile: after saveHtml("<h1>z</h1>"), readLayout(root) returns the new HTML with no .tmp file left.

- [ ] **Step 5: Run tests to verify they fail**

Run: ./gradlew :app:testDebugUnitTest --tests '*EditorStoreTest*'
Expected: FAIL — unresolved EditorStore.

- [ ] **Step 6: Implement EditorStore, TemplateAssets and AgentSync**

EditorStore.load uses WidgetConfig.readLayout/readData and treats WidgetConfig.defaultHtml() as isDefault true. saveHtml writes atomically to layout/widget.html via a temp file plus rename. AgentSync.ACTION_STATE_CHANGED = "dev.miyonlama.agentwidget.STATE_CHANGED"; notify sends an explicit package broadcast. In AgentWidgetProvider, call AgentSync.notify(context) after successful SET, RENDER_TEST and REFRESH writes and after failure writes. Do not change any existing action name or extra.

- [ ] **Step 7: Run full suite**

Run: ./gradlew :app:testDebugUnitTest
Expected: PASS, including existing 13 tests.

- [ ] **Step 8: Commit**

git add app/src; git commit -m "feat: add editor state and agent sync"

### Task 2: Compose GUI and live preview

**Files:**
- Modify: app/build.gradle.kts
- Modify: gradle/libs.versions.toml
- Create: app/src/main/assets/templates/clock/widget.html
- Create: app/src/main/assets/templates/prayer/widget.html
- Create: app/src/main/assets/templates/calendar/widget.html
- Create: app/src/main/kotlin/dev/miyonlama/agentwidget/AndroidTemplateAssets.kt
- Create: app/src/main/kotlin/dev/miyonlama/agentwidget/GuiActivity.kt
- Modify: app/src/main/AndroidManifest.xml

**Interfaces:**
- Consumes: EditorStore, EditorState, FieldOps, AgentSync from Task 1; WidgetRenderer.render from the earlier plan.
- Produces: GuiActivity, the running three-tab editor.

- [ ] **Step 1: Add Compose dependencies**

In gradle/libs.versions.toml add versions composeBom = "2026.06.00" and activityCompose = "1.13.0" and libraries for androidx.activity:activity-compose, androidx.compose:compose-bom, androidx.material3:material3, androidx.compose.ui:ui. In app/build.gradle.kts enable buildFeatures.compose = true, add those dependencies, and replace AgentHostActivity with GuiActivity in the manifest with the same MAIN/LAUNCHER filter. Keep AGP, Kotlin and SDK versions unchanged.

- [ ] **Step 2: Copy bundled templates into assets**

Copy the three existing templates/<name>/widget.html files into app/src/main/assets/templates/<name>/widget.html verbatim. AndroidTemplateAssets implements TemplateAssets by listing those asset folders and reading each file through context.assets.open(...). Labels are the folder names.

- [ ] **Step 3: Implement GuiActivity**

A ComponentActivity hosting Compose with a TabRow of Templates, Edit and Fields and a shared preview card. State holder loads EditorStore.load() in LaunchedEffect(Unit); preview calls WidgetRenderer.render(720, 360, html, dataJson) in a background coroutine and shows the bitmap in an Image, or the failure message as text. Register a not-exported receiver for AgentSync.ACTION_STATE_CHANGED in onResume, unregister in onPause, and reload state when it arrives. Provide an on-screen Refresh button that reloads state manually.

- [ ] **Step 4: Implement the three tabs**

Templates: list names from templateNames(); tapping loads templateHtml(name) into the Edit tab state and preview only, with a confirm dialog before replacing unsaved HTML. Edit: TextField bound to HTML text, Save button calls saveHtml then preview. Fields: rows derived from FieldOps.keys(dataJson), editable value fields, Add key/value inputs, Remove button, Apply button writes saveData then sends a REFRESH broadcast.

- [ ] **Step 5: Build and run unit suite**

Run: ./gradlew :app:assembleDebug :app:testDebugUnitTest
Expected: BUILD SUCCESSFUL, all tests pass.

- [ ] **Step 6: Commit**

git add app/src gradle; git commit -m "feat: add Compose editor with live preview"

### Task 3: Device verification and documentation

**Files:**
- Modify: README.md
- Test: device steps below

**Interfaces:**
- Consumes: GuiActivity from Task 2 and the existing ADB API.
- Produces: verified human and agent flows.

- [ ] **Step 1: Install and open the GUI**

Run: adb -s 192.168.101.8:5555 install -r app/build/outputs/apk/debug/app-debug.apk then adb -s 192.168.101.8:5555 shell am start -n dev.miyonlama.agentwidget/.GuiActivity.
Expected: install succeeds and the editor opens with three tabs and a preview.

- [ ] **Step 2: Verify human edit**

In the GUI, select Clock, change the city field to Dhaka, Apply, then pull /sdcard/Android/data/dev.miyonlama.agentwidget/files/last-render.png.
Expected: pulled PNG shows Dhaka; last-error.txt absent.

- [ ] **Step 3: Verify agent edit reaches open GUI**

With the GUI still open, run adb shell am broadcast -a dev.miyonlama.agentwidget.SET -p dev.miyonlama.agentwidget --es key city --es value Cairo and RENDER_TEST.
Expected: editor fields update without leaving the app and preview shows Cairo.

- [ ] **Step 4: Verify broken HTML leaves widget intact**

Push malformed HTML over ADB, run RENDER_TEST, then restore the Clock template via the GUI.
Expected: preview shows error text; last-error.txt contains it; last good PNG unchanged until restore succeeds.

- [ ] **Step 5: Update README**

Document launching the app, the three tabs, how GUI edits map to the ADB API, and that template taps do not overwrite live HTML until Save/Apply.

- [ ] **Step 6: Commit**

git add README.md; git commit -m "docs: describe human and agent editing flows"
