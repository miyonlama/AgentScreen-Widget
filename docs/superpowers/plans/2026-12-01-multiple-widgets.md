# Independent Widgets Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Display independently editable Clock, Calendar, and Spotify demo widgets together.

**Architecture:** Keep one AppWidgetProvider and select a workspace for each Android widget ID. Reuse EditorStore and WidgetRenderer with explicit workspace roots. Preserve the legacy workspace for existing widgets and commands without IDs.

**Tech Stack:** Kotlin, Android AppWidget, Jetpack Compose Material 3, local WebView rendering, JUnit 4. No new dependencies.

**Spec:** `docs/superpowers/specs/2026-12-01-multiple-widgets-design.md`

## Global Constraints

- Keep `widget.html` plain HTML and `data.json` a flat string map.
- Use `files/widgets/<appWidgetId>/layout/` for independent instances; preserve `files/layout/`.
- Preserve local asset isolation and existing blocked request schemes.
- Keep `RENDER_TEST` at 720 by 360 pixels.
- Spotify remains a static demo. Do not add scheduling, playback, login, or live calendar integration.
- Preserve existing launcher content and back up device widget files before testing.

## Review Focus

- Canceling configuration must leave existing files unchanged (Task 3 device check).
- Stale, malformed, or foreign IDs must not fall through to legacy writes (Tasks 1 and 2).
- Reconfiguring or migrating a widget must retain local assets and not overwrite a prepared instance (Task 1).
- One failed render must not erase the other instances (Task 2 and Task 4 device check).
- Changing selection during preview must never show the prior instance or save into it (Task 3).

---

### Task 1: Workspaces and template packages

**Files:** Create `WidgetInstances.kt` and `WidgetInstancesTest.kt` in the existing main/test package directories. Modify `EditorStore.kt`, `AndroidTemplateAssets.kt`, and `EditorStoreTest.kt`. Bundle `templates/spotify/` HTML, data, assets, and license under `app/src/main/assets/templates/spotify/`.

**Interfaces:**
- `WidgetInstances.directory(base: File, id: Int): File` returns the instance root after requiring a positive ID.
- `WidgetInstances.readRoot(base: File, id: Int?): File` reads an initialized instance or the legacy root.
- `WidgetInstances.ensure(base: File, id: Int): File` copies legacy layout/data/assets once, without changing legacy files or an initialized instance.
- `WidgetInstances.targets(requested: Int?, installed: IntArray): IntArray` validates targets; no ID selects all, invalid explicit IDs throw.
- `WidgetInstances.restore(base: File, oldId: Int, newId: Int)` preserves existing destination workspaces.
- Extend `TemplateAssets` with default data and asset-copy methods; use `EditorStore.saveTemplate(name: String, html: String)` to install data and assets on explicit save.

- [x] Add failing tests: instances 41 and 42 can store different HTML/data; `ensure` copies binary assets; repeated `ensure` does not overwrite; invalid IDs throw; restoration preserves files; template selection does not write until save.
- [x] Run `:app:testDebugUnitTest` and confirm failures reference the missing instance/template interfaces.
- [x] Implement the interfaces above with file-based metadata and reuse existing WidgetConfig file operations.
- [x] Run unit tests; require all to pass.

### Task 2: Independent provider updates and diagnostics

**Files:** Modify `AgentWidgetProvider.kt`, `AgentActions.kt`, and `WidgetRenderer.kt`.

**Interfaces:**
- `WidgetRenderer(context: Context, workspace: File = WidgetConfig.filesDir(context))` resolves assets from that workspace.
- Use `AppWidgetManager.EXTRA_APPWIDGET_ID` (`appWidgetId`) for targeted commands.
- `onUpdate` and `onAppWidgetOptionsChanged` refresh only supplied IDs; `onRestored` remaps instance files.

- [x] Test explicit targeting, no-ID target selection, and invalid ID rejection through Task 1 unit tests.
- [x] Resolve each workspace before reading HTML/data. Migrate only explicit writes/configuration, retain legacy read fallback.
- [x] Render and publish each result independently, using per-widget error files and image files. Run renders concurrently under the existing broadcast timeout budget; serialize overlapping refresh batches to prevent stale updates.
- [x] Preserve no-ID command semantics. Legacy SET refreshes only legacy-backed widgets. No-ID REFRESH updates all workspaces. Targeted render tests do not alter launcher views.
- [x] Run Android unit tests and assemble the debug APK.

### Task 3: Launcher configuration and instance editor

**Files:** Modify `GuiActivity.kt`, `AndroidManifest.xml`, and `res/xml/widget_info.xml`. Reuse existing Material 3 controls.

**Interfaces:**
- Handle `ACTION_APPWIDGET_CONFIGURE` in GuiActivity with default `RESULT_CANCELED`; return `RESULT_OK` plus widget ID only after successful save.
- Regular app launch selects an installed instance or the legacy workspace; persist selected ID using activity state/preferences.
- Each instance uses its own EditorStore and preview asset root. Cancel outdated previews when selection changes.

- [x] Add configuration metadata and configure/reconfigure support without changing the existing provider component.
- [x] Show an instance selector, selected widget label/ID, existing editor tabs, and a template choice during configuration.
- [x] Stage template HTML/data until confirmation; preview packaged assets without writing live files. Confirm saves only this instance, updates its label, refreshes it, and finishes configuration.
- [x] Scope Save/Apply to the selected ID. Preserve staged form values with Compose saveable state and catch storage errors visibly.
- [x] Build debug APK. On device, cancel addition and verify the prior widget remains intact. Add two different templates, reopen the editor, and verify selection and preview isolation.

### Task 4: Documentation, regression checks, and Infinix validation

**Files:** Modify `README.md`; update this plan checkboxes and the approved spec with final validation notes.

- [x] Document repeated launcher additions, template selection, migration, per-ID paths, ID discovery, and targeted ADB commands.
- [x] Run `node --test templates/spotify/widget.test.mjs`, `:app:testDebugUnitTest`, `:app:assembleDebug`, and `git diff --check`. Verify packaged Spotify files match source files.
- [x] Back up Infinix app files and current home screen, install APK, and keep existing widgets intact. Add Clock and Calendar alongside existing Spotify demo.
- [x] Verify different HTML/data/assets per ID, targeted SET and REFRESH, selected-instance preview, one render failure leaving others intact, and independent resize. Restore temporary failure/data changes.
- [x] Capture all three widgets and record IDs and backup location. Leave requested widgets installed.
- [ ] Request a fresh branch review, fix findings, and rerun checks affected by fixes.

## Verification environment

PowerShell: set `JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot` and `ANDROID_HOME=C:\Users\lamam\AppData\Local\Android\Sdk`.

Run `./gradlew.bat :app:testDebugUnitTest :app:assembleDebug --no-daemon "-Dorg.gradle.jvmargs=-Xmx1024m -Dfile.encoding=UTF-8" "-Dorg.gradle.workers.max=1"`. Target Infinix at `192.168.101.8:5555` only.
