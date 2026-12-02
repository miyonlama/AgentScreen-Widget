## Human + Agent GUI for Agent Widget — design

Date: 2026-11-30
Status: approved

## Intent

The shipped app is an ADB-controlled widget renderer. Humans have no screen: the host activity closes immediately, and all control is through broadcasts and pushed files. The user wants one app usable both by people on the phone and by agents over ADB, and explicitly prefers preserving agent control over human customization depth.

## Goals

- One Compose activity where a human can pick a template, edit raw HTML, edit data values, see a live preview, and apply changes to the widget.
- Agent API stays unchanged: SET, REFRESH, RENDER_TEST, DUMP.
- Human edits and agent edits write the same files: widget.html and data.json under the app external files dir.
- Preview uses the existing WebView renderer, not a second rendering path.

## Non-goals

- KWGT-style visual layer editor, drag/drop, property panels.
- A new layout format or compiler.
- Launcher replacement, icon packs, wallpaper changes.
- Tappable widget zones.
- Cloud sync or accounts.

## Anti-goals

- Breaking the existing broadcast API or the three verified templates.
- Adding a second source of truth for widget state.
- Requiring root, overlay permission, or a foreground service.

## Constraints

- Existing app: Kotlin, AGP 9.2.1, compileSdk 37, minSdk 26, targetSdk 37.
- Existing renderer: offscreen WebView on VirtualDisplay, JS enabled, data injected into HTML head before load.
- Existing layouts are plain HTML files in /sdcard/Android/data/dev.miyonlama.agentwidget/files/layout/.
- data.json is a flat map of string keys written atomically.
- Widget update work must stay under 9 seconds.
- Target device: Infinix X6728B, Android 15 / API 35.
- No GitHub remote; builds run locally with JDK 17 and SDK 37.0.

## Approaches

1. Template + fields + HTML editor with live preview — Compose activity, three tabs, state written to the same files the agent writes. Small, no new format, preserves agent control. Chosen.
2. KWGT-style visual layer editor — JSON layout model, drag/drop, properties panel, compiler to HTML. Much larger and introduces a format agents cannot safely author; works against the stated priority.
3. Widget setup screen only — appears when adding the widget; no standalone app UI. Smaller but does not feel like an app.

## Decisions made (builder calls)

- Framework: Jetpack Compose + Material 3, one activity, no navigation library. Three tabs: Templates, Edit, Fields.
- Preview: WidgetRenderer.render(720, 360, html, dataJson) on a background coroutine, shown as an Image bitmap; render failures shown as text.
- Templates screen: bundled presets copied from assets/templates/ into the layout dir on tap; existing user file is replaced only after confirmation.
- Edit screen: plain TextField of widget.html; Save writes atomically and re-renders. No syntax highlighting.
- Fields screen: derive rows from data.json keys, edit values, add key/name pairs, Apply writes atomically and triggers REFRESH.
- AgentHostActivity becomes the Compose host and no longer finishes; the launcher icon now opens the editor.
- The agent API is untouched. A broadcast still works while the Compose activity is open; the UI reloads file state on RESUME.
- GUI edits use the same WidgetConfig store; no in-memory shadow state.

## Implementation sketch (left to the builder)

1. Add Compose and Material 3 dependencies using versions already available in the toolchain; keep AGP/Kotlin/SDK values fixed.
2. Replace AgentHostActivity with a ComponentActivity hosting Compose.
3. Add a small state holder that loads widget.html and data.json off the main thread and exposes save/apply operations.
4. Build the three tabs and the shared preview card.
5. Copy bundled templates from assets on first run; list them on Templates.
6. Verify on the Infinix: edit field, Apply, pull PNG; push HTML over ADB, broadcast REFRESH, confirm the UI shows the change after returning to the app.

## Risks

- Large HTML text in a Compose TextField can be slow on low-end devices.
- Bundled template copy could overwrite a user edited template; confirmation required.
- Live preview runs a WebView per render; budget 150ms settle time and cancel stale renders when switching tabs.

## Builder-check resolutions (builder calls)

1. Bundled templates are the three existing files under templates/clock, templates/prayer and templates/calendar, copied into app assets with labels Clock, Prayer, Calendar. No thumbnails; the live preview is the visual.
2. No copy-on-first-run. Tapping a template loads its HTML into the editor state only. Nothing is written to the live layout dir until the human presses Apply. Agent-authored files are never overwritten by app startup.
3. On load, missing widget.html uses WidgetConfig.defaultHtml() and missing data.json uses "{}"; a label shows Default template. The preview renders immediately in a LaunchedEffect.
4. The app sends a local STATE_CHANGED broadcast after every successful SET, REFRESH or RENDER_TEST write. The Compose activity registers a not-exported receiver on RESUME and reloads file state when it arrives. Agent changes are visible in the open editor without backgrounding.
5. Fields show key and value only. There is no separate display label; the key is the label. No second file is introduced.
6. Concurrent human Apply and agent SET are last-write-wins. Both paths use atomic file writes, so no partial state. No lock is added because the ADB API cannot honor one.
