# AgentScreen Everyday Library Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the raw editor screen with the approved Browse / My widgets / Settings app shell while preserving every existing renderer, storage, pin, media, and agent integration.

**Architecture:** `GuiActivity` stays the Android lifecycle and state owner. Stateless Compose screens live in `dev.miyonlama.agentwidget.ui` and receive state plus callbacks. Pure Kotlin helpers hold catalog metadata, draft rules, list discovery, and entry routing so they can be unit-tested on the JVM without Android. All writes still go through the existing `EditorStore`, `WidgetInstances`, `AgentBundle`, `AgentPins`, and `WidgetPublisher` paths.

**Tech Stack:** Kotlin 17, Jetpack Compose + Material 3 from the existing BOM, AppWidgetManager, RemoteViews, WebView renderer, JUnit 4 with `org.json`; no new dependencies.

**Spec:** `docs/superpowers/specs/2026-12-02-app-interface-design.md`. The approved Figma file is `HZw6m9TYZumI9M8NN9y2W5`.

## Global Constraints

- Keep `applicationId = "dev.miyonlama.agentwidget"`, authority `dev.miyonlama.agentwidget.agent`, provider and receiver component names, actions, extras, and protocol unchanged.
- Do not change widget HTML/assets, installed instance directories, Gothic home-screen content, backups, or the public agent API.
- Keep `minSdk = 26`, `targetSdk = 37`, `compileSdk = release(37)`, Kotlin/JVM 17.
- Use only existing dependencies: `androidx.core.ktx`, `core-remoteviews`, `androidx.window`, `coroutines-android`, Compose BOM, `activity-compose`, `compose.material3`, `compose.ui`, JUnit, `org.json`.
- Catalog order is exactly Clock, Calendar, Live media, Prayer, Spotify demo.
- Visible tags: `Manual values`, `Editable sample`, `Optional media access`, `Manual schedule`, `Static demo`.
- Light palette: primary `#32644C`, background `#F6F9F5`, surface `#FFFFFF`, surface2 `#E4EEE3`, ink `#20392C`, muted `#5C6D60`, outline `#C6D4C6`, nav `#EAF1E7`, selected `#D7E8D4`. Dark palette: `#101A14`, `#19261D`, `#22372A`, `#A5D5B3`, `#E3EFE3`, `#B4C7B8`, `#465B4B`, `#18281E`, `#2C513A`.
- 48dp minimum touch targets, 20dp content margins, 12dp gallery gaps, 16dp cards, 24dp action buttons; preview frame 720 × 360.
- Names stay at most 80 printable characters. Data stays a flat string map; unrecognized keys and custom HTML survive edits. Runtime `media.*` keys are read-only in the UI.
- Pin store limits stay 8 pending requests, 30-minute TTL, 64 folders.
- No accounts, analytics, network catalog, new live source, permanent service, or launcher change.

## Review Focus

- Two Clock instances with different values: never deduplicate by template or display name — pinned by `CatalogTest` and `WidgetListTest`.
- Agent-authored HTML whose display name matches a bundled template: recognize by authored HTML, not label — pinned by `CatalogTest`.
- Media access granted in Android settings then returning: state comes from `MediaRuntime.hasAccess`, not from a button press — pinned by `FlowDecisionsTest`.
- Dirty draft with unknown data keys plus settings rotation or settings round trip: unknown keys and HTML remain intact — pinned by `DraftPolicyTest`.
- Launcher configuration with a stale or invalid widget ID: keep `RESULT_CANCELED` and never commit another instance — pinned by `EntryRouterTest`.

## File Structure

- `app/src/main/kotlin/dev/miyonlama/agentwidget/ui/Theme.kt` — sage light/dark Material 3 theme and color tokens.
- `.../ui/AppShell.kt` — Scaffold, top bar, compact bottom navigation and expanded rail.
- `.../ui/CatalogScreen.kt` — Browse gallery, filter chips, template cards, thumbnail slots, retry.
- `.../ui/WidgetDetailScreen.kt` — preview, friendly fields, add/save, advanced entry.
- `.../ui/MyWidgetsScreen.kt`, `.../ui/SettingsScreen.kt`, `.../ui/HelpScreen.kt` — remaining destinations.
- `.../ui/AdvancedScreen.kt` — HTML, data fields, diagnostics.
- `.../ui/Overlays.kt` — launcher, media access, conflict, discard dialogs.
- `Catalog.kt`, `FriendlyFields.kt`, `DraftPolicy.kt`, `WidgetList.kt`, `FlowDecisions.kt`, `EntryRouter.kt`, `LruCache.kt` — pure Kotlin logic beside existing files.
- `GuiActivity.kt` — Android entry routing, lifecycle, receivers, one state owner, screen switching.
- Tests under `app/src/test/kotlin/dev/miyonlama/agentwidget/` mirror the pure helpers.

---

### Task 1: Theme and app shell

**Files:** Create `app/src/main/kotlin/dev/miyonlama/agentwidget/ui/Theme.kt`, `.../ui/AppShell.kt`, `app/src/test/kotlin/dev/miyonlama/agentwidget/NavigationSpecTest.kt`.

**Interfaces:**
- Produces: `enum class AppDestination { Browse, MyWidgets, Settings }`, `fun destinationLabel(d: AppDestination): String`, `fun useRail(widthDp: Int): Boolean` (true at 600dp and above), `@Composable fun AppTheme(content: @Composable () -> Unit)`, `@Composable fun AppShell(destination: AppDestination, title: String, expanded: Boolean, onDestination: (AppDestination) -> Unit, content: @Composable () -> Unit)`.

- [ ] **Step 1: Write the failing test**

```kotlin
class NavigationSpecTest {
    @Test fun labelsMatchApprovedDestinations() {
        assertEquals("Browse", destinationLabel(AppDestination.Browse))
        assertEquals("My widgets", destinationLabel(AppDestination.MyWidgets))
        assertEquals("Settings", destinationLabel(AppDestination.Settings))
    }
    @Test fun railStartsAtExpandedWidth() {
        assertFalse(useRail(599)); assertTrue(useRail(600))
    }
}
```

- [ ] **Step 2: Run it to verify it fails**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests '*NavigationSpecTest'`
Expected: FAIL, unresolved references.

- [ ] **Step 3: Implement the pure helpers and composables**

Use `MaterialTheme` with `lightColorScheme`/`darkColorScheme` built from the pinned palette. `AppShell` uses `Scaffold`, `NavigationBar` below 600dp and `NavigationRail` at or above it, 48dp minimum item targets. Support RTL and font scaling; use no hardcoded text sizes. Do not add a dependency.

- [ ] **Step 4: Run the test and compile**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests '*NavigationSpecTest' :app:compileDebugKotlin`
Expected: PASS; Kotlin compile exit 0.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/kotlin/dev/miyonlama/agentwidget/ui app/src/test/kotlin/dev/miyonlama/agentwidget/NavigationSpecTest.kt
git commit -m "feat(ui): add sage theme and adaptive app shell"
```

### Task 2: Catalog metadata and friendly fields

**Files:** Create `Catalog.kt`, `FriendlyFields.kt`, `app/src/test/kotlin/dev/miyonlama/agentwidget/CatalogTest.kt`.

**Interfaces:**
- Produces: `enum class CatalogFilter { All, Everyday, Media }`; `data class FriendlyField(val key: String, val label: String, val explanation: String)`; `data class CatalogEntry(val directory: String, val label: String, val tag: String, val filters: Set<CatalogFilter>, val fields: List<FriendlyField>)`; `object Catalog { fun entries(): List<CatalogEntry>; fun filter(list: List<CatalogEntry>, filter: CatalogFilter): List<CatalogEntry>; fun identify(html: String, templateHtml: (String) -> String): String? }`; `object FriendlyFields { fun fields(directory: String): List<FriendlyField>; fun apply(dataJson: String, edits: Map<String, String>): String }`.

- [ ] **Step 1: Write the failing test**

```kotlin
@Test fun orderAndTagsMatchSpec() {
    val list = Catalog.entries()
    assertEquals(listOf("clock", "calendar", "media", "prayer", "spotify"), list.map { it.directory })
    assertEquals(listOf("Manual values", "Editable sample", "Optional media access", "Manual schedule", "Static demo"), list.map { it.tag })
    assertEquals(listOf("clock", "calendar", "prayer", "spotify"), Catalog.filter(list, CatalogFilter.Everyday).map { it.directory })
    assertEquals(listOf("media", "spotify"), Catalog.filter(list, CatalogFilter.Media).map { it.directory })
}
@Test fun friendlyEditsPreserveUnknownKeysAndReadOnlyMedia() {
    val start = """{"time":"09:41","city":"old","custom":"keep","media.title":"live"}"""
    val next = FriendlyFields.apply(start, mapOf("time" to "10:00", "city" to "new", "media.title" to "fake"))
    val json = JSONObject(next)
    assertEquals("10:00", json.getString("time"))
    assertEquals("new", json.getString("city"))
    assertEquals("keep", json.getString("custom"))
    assertEquals("live", json.getString("media.title"))
}
@Test fun identifiesBundledLayoutByHtmlNotDisplayName() {
    val clockHtml = "<html>clock</html>"
    val lookup: (String) -> String = { if (it == "clock") clockHtml else "<html>other</html>" }
    assertEquals("clock", Catalog.identify(clockHtml, lookup))
    assertEquals(null, Catalog.identify("<html>agent authored</html>", lookup))
}
```

- [ ] **Step 2: Run it to verify it fails**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests '*CatalogTest'`
Expected: FAIL, unresolved references.

- [ ] **Step 3: Implement catalog and field mapping**

Use existing `TemplateNames` labels and `FieldOps.set`. `identify` compares authored HTML exactly with template HTML; a matching display name alone never identifies a bundled template. Clock fields are `time`, `date`, `city`; Calendar `month`, `progress`, `dots`; Prayer `fajr`, `dhuhr`; Spotify `title`, `artist`, `progress`. Live media has no writable value key. Skip any key starting with `media.`.

- [ ] **Step 4: Run the test**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests '*CatalogTest'`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/kotlin/dev/miyonlama/agentwidget/Catalog.kt app/src/main/kotlin/dev/miyonlama/agentwidget/FriendlyFields.kt app/src/test/kotlin/dev/miyonlama/agentwidget/CatalogTest.kt
git commit -m "feat(catalog): add template metadata and friendly field mapping"
```

### Task 3: Browse gallery

**Files:** Create `LruCache.kt`, `.../ui/CatalogScreen.kt`, `app/src/test/kotlin/dev/miyonlama/agentwidget/LruCacheTest.kt`.

**Interfaces:**
- Consumes: `CatalogEntry`, `CatalogFilter`, `Catalog` from Task 2.
- Produces: `class LruCache<T>(private val maxEntries: Int)` with `fun get(key: String): T?`, `fun put(key: String, value: T)`, `fun remove(key: String)`, `val size: Int`; `@Composable fun CatalogScreen(entries: List<CatalogEntry>, filter: CatalogFilter, onFilter: (CatalogFilter) -> Unit, onOpen: (CatalogEntry) -> Unit, thumbnail: (String) -> ImageBitmap?, failed: Set<String>, onRetry: (String) -> Unit, expanded: Boolean)`.

- [ ] **Step 1: Write the failing test**

```kotlin
@Test fun evictsLeastRecentlyUsedAndKeepsBound() {
    val cache = LruCache<String>(2)
    cache.put("a", "A"); cache.put("b", "B")
    assertEquals("A", cache.get("a"))
    cache.put("c", "C")
    assertEquals(null, cache.get("b")); assertEquals("A", cache.get("a"))
    assertEquals(2, cache.size)
}
```

- [ ] **Step 2: Run it to verify it fails**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests '*LruCacheTest'`
Expected: FAIL, unresolved reference.

- [ ] **Step 3: Implement cache and screen**

Bound thumbnails to 10 entries; render with the existing `WidgetRenderer` at 720 × 360 in the Activity, never in a tile composable. Tiles use 12dp gaps and 16dp cards; failed keys show a retry control. Filter chips and cards are 48dp targets with labels from Task 2.

- [ ] **Step 4: Run the test and compile**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests '*LruCacheTest' :app:compileDebugKotlin`
Expected: PASS; compile exit 0.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/kotlin/dev/miyonlama/agentwidget/LruCache.kt app/src/main/kotlin/dev/miyonlama/agentwidget/ui/CatalogScreen.kt app/src/test/kotlin/dev/miyonlama/agentwidget/LruCacheTest.kt
git commit -m "feat(ui): add bounded browse gallery with retry"
```

### Task 4: Draft rules and detail screen

**Files:** Create `DraftPolicy.kt`, `.../ui/WidgetDetailScreen.kt`, `app/src/test/kotlin/dev/miyonlama/agentwidget/DraftPolicyTest.kt`.

**Interfaces:**
- Produces: `data class Draft(val root: File, val html: String, val dataJson: String, val name: String, val templateDirectory: String?, val isNew: Boolean, val dirty: Boolean)`; `object DraftPolicy { fun isDirty(base: Draft, edits: Map<String, String>): Boolean; fun editedData(base: Draft, edits: Map<String, String>): String; fun mayLoadTemplate(current: Draft, incomingDirectory: String): Boolean }`.
- `@Composable fun WidgetDetailScreen(draft: Draft, preview: ImageBitmap?, previewError: String?, onEdit: (String, String) -> Unit, onName: (String) -> Unit, onAdd: () -> Unit, onSave: () -> Unit, onAdvanced: () -> Unit, onBack: () -> Unit, busy: Boolean = false)`.

- [ ] **Step 1: Write the failing test**

```kotlin
@Test fun dirtyDraftKeepsUnknownKeysAndRejectsSilentTemplateReplacement() {
    val base = Draft(temp.root, "<html/>", """{"city":"old","custom":"keep"}""", "Clock", "clock", true, false)
    assertFalse(DraftPolicy.isDirty(base, emptyMap()))
    assertTrue(DraftPolicy.isDirty(base, mapOf("city" to "new")))
    val json = JSONObject(DraftPolicy.editedData(base, mapOf("city" to "new")))
    assertEquals("new", json.getString("city")); assertEquals("keep", json.getString("custom"))
    assertFalse(DraftPolicy.mayLoadTemplate(base.copy(dirty = true), "calendar"))
    assertTrue(DraftPolicy.mayLoadTemplate(base, "calendar"))
}
```

- [ ] **Step 2: Run it to verify it fails**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests '*DraftPolicyTest'`
Expected: FAIL, unresolved references.

- [ ] **Step 3: Implement rules and composable**

Use `FriendlyFields.apply`; never mutate the stored draft. Friendly controls target only keys from Task 2. Show the template explanation text from the spec for each template. Action is `Add to home screen` for a new draft and `Save changes` otherwise.

- [ ] **Step 4: Run the test and compile**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests '*DraftPolicyTest' :app:compileDebugKotlin`
Expected: PASS; compile exit 0.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/kotlin/dev/miyonlama/agentwidget/DraftPolicy.kt app/src/main/kotlin/dev/miyonlama/agentwidget/ui/WidgetDetailScreen.kt app/src/test/kotlin/dev/miyonlama/agentwidget/DraftPolicyTest.kt
git commit -m "feat(ui): add widget detail and draft rules"
```

### Task 5: My widgets, Settings, and Help

**Files:** Create `WidgetList.kt`, `.../ui/MyWidgetsScreen.kt`, `.../ui/SettingsScreen.kt`, `.../ui/HelpScreen.kt`, `app/src/test/kotlin/dev/miyonlama/agentwidget/WidgetListTest.kt`.

**Interfaces:**
- Produces: `data class WidgetItem(val id: Int, val label: String, val directory: String?, val broken: Boolean)`; `object WidgetList { fun items(installed: IntArray, base: File): List<WidgetItem> }`; composables `MyWidgetsScreen(items, onOpen, onBrowse, expanded, thumbnail = { null }, failed = emptySet())`, `SettingsScreen(onHelp, onMedia, onAgent, onAbout)`, `HelpScreen(onBrowse, onDismiss)`.

- [ ] **Step 1: Write the failing test**

```kotlin
@Test fun duplicateNamesStayDistinctAndBrokenInstanceRemainsVisible() {
    val a = WidgetInstances.ensure(temp.root, 41)
    val b = WidgetInstances.ensure(temp.root, 42)
    File(a, "name.txt").writeText("Clock"); File(b, "name.txt").writeText("Clock")
    WidgetConfig.lastError(b).writeText("render failed")
    val items = WidgetList.items(intArrayOf(41, 42), temp.root)
    assertEquals(listOf(41, 42), items.map { it.id })
    assertEquals(listOf("Clock", "Clock"), items.map { it.label })
    assertTrue(items[1].broken)
}
```

- [ ] **Step 2: Run it to verify it fails**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests '*WidgetListTest'`
Expected: FAIL, unresolved references.

- [ ] **Step 3: Implement discovery and screens**

Read IDs only through `AppWidgetManager` in the Activity; `WidgetList` takes that array and parses files only. Use `WidgetInstances.label`; mark `broken` when `WidgetConfig.lastError` is a file. Empty collection offers Browse. Settings rows are the four approved entries. Contextual help has three steps and a Browse action.

- [ ] **Step 4: Run the test and compile**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests '*WidgetListTest' :app:compileDebugKotlin`
Expected: PASS; compile exit 0.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/kotlin/dev/miyonlama/agentwidget/WidgetList.kt app/src/main/kotlin/dev/miyonlama/agentwidget/ui/MyWidgetsScreen.kt app/src/main/kotlin/dev/miyonlama/agentwidget/ui/SettingsScreen.kt app/src/main/kotlin/dev/miyonlama/agentwidget/ui/HelpScreen.kt app/src/test/kotlin/dev/miyonlama/agentwidget/WidgetListTest.kt
git commit -m "feat(ui): add my widgets, settings and help"
```

### Task 6: Flow decisions and overlays

**Files:** Create `FlowDecisions.kt`, `.../ui/Overlays.kt`, `app/src/test/kotlin/dev/miyonlama/agentwidget/FlowDecisionsTest.kt`.

**Interfaces:**
- Produces: `enum class EntryMode { Normal, LauncherConfig, MediaSetup, AgentPin }`; `enum class FlowOverlay { None, Launcher, MediaLauncher, MediaAccess, Conflict, Discard }`; `object FlowDecisions { fun overlayFor(entry: EntryMode): FlowOverlay; fun resultLabel(mediaAccess: Boolean): String; fun statusText(mediaAccess: Boolean): String }`.
- `@Composable fun OverlayHost(overlay: FlowOverlay, mediaAccess: Boolean, onAdd: () -> Unit, onCancel: () -> Unit, onOpenSettings: () -> Unit, onKeepEditing: () -> Unit, onReviewSaved: () -> Unit, onDiscard: () -> Unit, onDismiss: () -> Unit)`.

- [ ] **Step 1: Write the failing test**

```kotlin
@Test fun accessStateDrivesConnectedAndRequiredCopy() {
    assertEquals("Playing · Tap to adjust", FlowDecisions.statusText(true))
    assertEquals("Permission required · Tap to set up", FlowDecisions.statusText(false))
    assertTrue(FlowDecisions.resultLabel(true).contains("connected"))
    assertFalse(FlowDecisions.resultLabel(false).contains("connected"))
    assertEquals(FlowOverlay.None, FlowDecisions.overlayFor(EntryMode.LauncherConfig))
    assertEquals(FlowOverlay.None, FlowDecisions.overlayFor(EntryMode.AgentPin))
}
```

- [ ] **Step 2: Run it to verify it fails**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests '*FlowDecisionsTest'`
Expected: FAIL, unresolved references.

- [ ] **Step 3: Implement decisions and dialogs**

Launcher and Android permission explanations are visual only; the real check is `MediaRuntime.hasAccess(context)` in the Activity. Declining media access still allows add. Conflict keeps the draft and requires reload before save.

- [ ] **Step 4: Run the test and compile**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests '*FlowDecisionsTest' :app:compileDebugKotlin`
Expected: PASS; compile exit 0.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/kotlin/dev/miyonlama/agentwidget/FlowDecisions.kt app/src/main/kotlin/dev/miyonlama/agentwidget/ui/Overlays.kt app/src/test/kotlin/dev/miyonlama/agentwidget/FlowDecisionsTest.kt
git commit -m "feat(ui): add launcher, media and conflict overlays"
```

### Task 7: Advanced tools screen

**Files:** Create `.../ui/AdvancedScreen.kt`; modify nothing else.

**Interfaces:**
- Consumes: `FieldOps`, `ActionOverlay`, `MediaSourcePanel` from existing code.
- Produces: `@Composable fun AdvancedScreen(html: String, dataJson: String, showRegions: Boolean, mediaFrame: MediaFrame?, onHtml: (String) -> Unit, onData: (String) -> Unit, onToggleRegions: (Boolean) -> Unit, onRefresh: () -> Unit, onBack: () -> Unit, regions: ActionLayout? = null, onMediaSetup: () -> Unit = {})`.

- [ ] **Step 1: Run the existing regression guard**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests '*FieldOpsTest'`
Expected: PASS — this task adds no new pure logic; the existing test is the regression guard.

- [ ] **Step 2: Implement the screen**

Three tabs: HTML, Data fields, Diagnostics. Keep `media.*` keys read-only, preserve unknown keys via `FieldOps`, reuse `ActionOverlay` for measured tap regions, and never submit playback actions from a preview. Back returns to simple edits with the same draft.

- [ ] **Step 3: Run the suite and compile**

Run: `.\gradlew.bat :app:testDebugUnitTest :app:compileDebugKotlin`
Expected: PASS; compile exit 0.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/kotlin/dev/miyonlama/agentwidget/ui/AdvancedScreen.kt
git commit -m "feat(ui): add advanced HTML, data and diagnostics screen"
```

### Task 8: Activity integration and entry routing

**Files:** Create `EntryRouter.kt`, `app/src/test/kotlin/dev/miyonlama/agentwidget/EntryRouterTest.kt`; modify `GuiActivity.kt`.

**Interfaces:**
- Consumes: every helper and composable from Tasks 1–7.
- Produces: `object EntryRouter { fun destination(entry: EntryMode, installed: IntArray, rememberedId: Int?): AppDestination; fun validSetupId(requested: Int, installed: IntArray): Int? }`.

- [ ] **Step 1: Write the failing test**

```kotlin
@Test fun firstRunBrowsesAndPopulatedRunOpensCollection() {
    assertEquals(AppDestination.Browse, EntryRouter.destination(EntryMode.Normal, intArrayOf(), null))
    assertEquals(AppDestination.MyWidgets, EntryRouter.destination(EntryMode.Normal, intArrayOf(41), null))
    assertEquals(AppDestination.Browse, EntryRouter.destination(EntryMode.LauncherConfig, intArrayOf(41), null))
    assertEquals(null, EntryRouter.validSetupId(99, intArrayOf(41)))
    assertEquals(41, EntryRouter.validSetupId(41, intArrayOf(41)))
}
```

- [ ] **Step 2: Run it to verify it fails**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests '*EntryRouterTest'`
Expected: FAIL, unresolved references.

- [ ] **Step 3: Rewrite GuiActivity as state owner**

Keep existing intent handling, receivers, preview tokens, media collection, staging, commit, and result codes. Replace only the monolithic `EditorScreen` with one `rememberSaveable` state holder holding destination, selected ID, draft edits, filter, overlay, and pending pin ID; never put large HTML/assets in saved state. Wire Browse → detail → add/save, My widgets → exact installed ID, Settings → help/media/agent/about, and advanced → simple edits. Use `AgentPins.stage` and foreground `AgentPins.request` with the existing receiver; keep `RESULT_CANCELED` until confirmation succeeds. Apply Material 3 motion for navigation and preview continuity from gallery to detail, honoring system animation scale and reduced motion.

- [ ] **Step 4: Run the full JVM suite and build**

Run: `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease`
Expected: PASS; all builds exit 0. Report any Windows skips by name.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/kotlin/dev/miyonlama/agentwidget/EntryRouter.kt app/src/test/kotlin/dev/miyonlama/agentwidget/EntryRouterTest.kt app/src/main/kotlin/dev/miyonlama/agentwidget/GuiActivity.kt
git commit -m "feat(ui): integrate everyday library shell into GuiActivity"
```

### Task 9: Verification and preservation

**Files:** Modify `docs/superpowers/specs/2026-12-02-app-interface-design.md`, add `docs/superpowers/plans/2026-12-03-app-interface-verification.md` evidence index.

**Interfaces:** Consumes all tasks; produces no code.

- [ ] **Step 1: Run the complete local suite**

Run: `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease`, then the existing companion Python, Nova Python, and Node suites from their documented commands.
Expected: PASS; record counts including the two Windows skips.

- [ ] **Step 2: Device QA with disposable instances**

Use transport `147394057V003638` only after explicit transport confirmation. Export the existing baseline first. Check first-run Browse, filters, both media branches, duplicate instances, dirty navigation, launcher configuration, agent pin entry, rotation, large font, dark appearance, and expanded window. Do not clear primary app data or uninstall.

- [ ] **Step 3: Update the design status and evidence index**

Mark native implementation verified, list screenshot paths and suite results, and confirm installer widgets, Gothic theme, authored files, backups, and local history are unchanged.

- [ ] **Step 4: Commit**

```bash
git add docs/superpowers/specs/2026-12-02-app-interface-design.md docs/superpowers/plans/2026-12-03-app-interface-verification.md
git commit -m "docs(ui): record native implementation verification"
```