# Live Media Widget Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ship the approved live music widget with active-player metadata, large square artwork, and working HTML-positioned playback controls.

**Architecture:** Keep the existing HTML-to-bitmap renderer. A native media source supplies ephemeral flat string fields; the same capture measures allowlisted HTML action regions, which RemoteViews presents as transparent native targets. A shared per-instance render lane prevents stale publications, while media-only updates bypass editor file reloads.

**Tech Stack:** Existing Kotlin 2.4.0, AGP 9.2.1, JDK 17, Compose/Material 3, platform MediaSession/NotificationListenerService/RemoteViews, existing coroutines, JUnit 4.13.2, org.json, and Node built-in tests. Add no dependencies.

**Spec:** `docs/superpowers/specs/2026-12-01-live-media-widget-design.md` — approved December 1, 2026. Read it with this plan. The reference PNG in that spec is the visual authority.

## Global Constraints

- Keep Kotlin/Compose, the existing WebView shooter, RemoteViews, minSdk 26, and current dependencies. Keep compileSdk/targetSdk 37 unchanged.
- Keep layout in plain `widget.html`, authored values in flat string-map `data.json`, and local assets beside the template.
- Only the exact string `"true"` at `agent.media.enabled` opts in. Native `media.` values override only the effective render map and never overwrite saved fields.
- Follow active media across apps; do not add player pinning, seeking, periodic progress animation, volume, queue browsing, a formula language, a scene-graph editor, generic providers/flows, or arbitrary intent/shell actions.
- Artwork is 1:1 and approximately the left third at the reference size. Metadata and transport share the right column. The annotation boxes are proportions, not fixed dimensions.
- Use at least 48 dp native touch targets; accept at most eight visible, nonoverlapping, axis-aligned, fully visible action rectangles.
- No root, overlay permission, login, cloud account, or always-running foreground service. Notification access requires the user's actual system action; no ADB grants.
- Preserve HTTP(S), `file:`, and `content:` request blocking. Use session-supplied bitmap artwork only; do not download URI-only artwork.
- Keep existing `SET`, `REFRESH`, `RENDER_TEST`, and `DUMP` semantics and instance isolation. Diagnostic rendering stays 720×360 and never activates transport authority.
- Render/receiver work remains bounded by the existing nine-second render budget. Native transports must revalidate the current session; opening activities uses direct activity PendingIntents.
- First hardware target: Infinix X6728B/Nova, expected ADB serial `DEVICE_SERIAL`. Rediscover/verify it before use; never fall back to another connected phone.
- Back up current Nova/widget state before any device install or QA. Preserve Gothic widgets, labeled sample agenda, original Spotify workspace, and all existing launcher content. Use a new disposable test widget, not IDs 46–48.
- Do not push or merge. Plan execution begins in an isolated worktree using the worktree skill; preserve `.superpowers/` working files and any unrelated untracked work. The existing KWGT research note travels with the committed design references.

## Review Focus

- The selected player can change between drawing and tapping, including a new token in the same package: reject the stale tap instead of controlling another session. Test in Task 4.
- CSS pixels, bitmap downscaling, fit-center letterboxing, launcher resize, and native pixels can disagree: targets must follow the displayed image. Test in Task 3 and prove natively in Task 4.
- Media callbacks can race unfinished renders, editor drafts, permission revocation, and process restart: latest state wins without file reloads or resurrected authority. Test in Tasks 5–6.
- Metadata and artwork identifiers can be hostile, missing, enormous, or URI-only: display text safely, use bounded local artwork, and reject traversal/external resources. Test in Tasks 2 and 6.
- Legacy shared layouts, diagnostic renders, deletion, restore, and canceled configuration can cross instance boundaries: keep authored-file and command authority scopes distinct. Test in Tasks 4–7.

## File Structure and Ownership

All paths are repository-relative. Existing source stays in its current packages; do not reorganize unrelated files.

| Unit | Files and responsibility |
| --- | --- |
| Pure media rules | `app/src/main/kotlin/dev/miyonlama/agentwidget/MediaModels.kt`: types, selection, wire fields, opt-in rules |
| Native source | `app/src/main/kotlin/dev/miyonlama/agentwidget/MediaRuntime.kt` and `MediaListenerService.kt`: platform sessions, access, callbacks, private controllers |
| Managed artwork | `app/src/main/kotlin/dev/miyonlama/agentwidget/MediaArtworkStore.kt` and scoped changes to `WidgetAssetResolver.kt` |
| Capture/geometry | `app/src/main/assets/action-capture.js`, `ActionGeometry.kt`, and narrow changes to the existing shooter/renderer |
| Authority/publication | `MediaActionStore.kt`, `MediaActionReceiver.kt`, `WidgetActionViews.kt`, `WidgetPublisher.kt`, and two scoped layout resources |
| Event scheduling | `MediaRefreshScheduler.kt` plus provider/source lifecycle integration |
| Editor/preset | `MediaEditor.kt`, `TemplateNames.kt`, scoped existing editor changes, and mirrored `templates/media/` assets |
| Tests | JVM tests beside existing tests; Node capture fixtures under `app/src/test/resources/media/`; preset tests under `templates/media/`. No new test framework. |

For abbreviated filenames in this table, the full paths are pinned in their owning tasks below.

## Local Commands

Run PowerShell from the execution worktree. Verified tool locations for this machine:

```powershell
$env:JAVA_HOME='C:/Program Files/Eclipse Adoptium/jdk-17.0.21.10002-hotspot'
$env:ANDROID_HOME='C:/Users/YOUR_USER/AppData/Local/Android/Sdk'
$adb='C:/Users/YOUR_USER/AppData/Local/Android/Sdk/platform-tools/adb.exe'
$serial='DEVICE_SERIAL'
./gradlew.bat :app:testDebugUnitTest :app:assembleDebug --no-daemon
```

JUnit filter examples below use the default local Gradle test task. Filesystem test snippets declare `@get:Rule val temp = TemporaryFolder()` in their owning test class. Other assertion snippets are inside normal JUnit tests; the queue example is inside `runBlocking`. A red test must fail on the intended missing behavior, not on an unavailable JDK, SDK, device, or dependency.

---

### Task 1: Define media snapshots, opt-in fields, and session selection

**Files:** Create `app/src/main/kotlin/dev/miyonlama/agentwidget/MediaModels.kt` and `app/src/test/kotlin/dev/miyonlama/agentwidget/MediaModelsTest.kt`.

**Interfaces — consumes:** authored JSON strings and native session candidates. **Produces:** pure Kotlin types/functions used by every later task:

- `MediaAction` enum: `PREVIOUS/PLAY/PAUSE/NEXT/OPEN/SETUP`, with `wire: String` exactly `media.previous/media.play/media.pause/media.next/media.open/media.setup`; `fromWire(value: String): MediaAction?`.
- `MediaStatus` enum: `PLAYING("playing"), PAUSED("paused"), CONNECTING("connecting"), PERMISSION_REQUIRED("permission_required"), EMPTY("empty"), UNAVAILABLE("unavailable")`, exposing `wire: String`. `SessionKind` includes `PLAYING, PAUSED, BUFFERING, CONNECTING, STOPPED, OTHER`.
- `SessionCandidate(id: String, kind: SessionKind)`; `MediaSelection.choose(candidates: List<SessionCandidate>, previousId: String?): String?`.
- `MediaSnapshot(epoch: String, sessionId: String?, status: MediaStatus, title: String = "", artist: String = "", app: String = "", packageName: String = "", artworkKey: String? = null, actions: Set<MediaAction> = emptySet(), canOpen: Boolean = false)`.
- `EncodedArtwork(key: String, png: ByteArray)`; `MediaFrame(snapshot: MediaSnapshot, artwork: EncodedArtwork? = null)`. No Android objects or executable intents in these types.
- `MediaFields.enabled(authoredJson: String): Boolean`; `MediaFields.effective(authoredJson: String, snapshot: MediaSnapshot, artworkUrl: String): String`. Runtime booleans are strings; include all runtime keys from the spec and no token/authority fields.

- [ ] **Step 1: Write failing rule tests.** Include these assertions, plus playing-before-buffering, priority order, retaining a previous paused session, stopped-session removal, every wire key, and unchanged saved file bytes:

```kotlin
assertTrue(MediaFields.enabled("""{"agent.media.enabled":"true"}"""))
assertFalse(MediaFields.enabled("""{"agent.media.enabled":true}"""))
assertFalse(MediaFields.enabled("""{"agent.media.enabled":"TRUE"}"""))
assertFalse(MediaFields.enabled("not json"))
assertNull(MediaAction.fromWire("shell.exec"))
assertNull(MediaSelection.choose(listOf(SessionCandidate("s", SessionKind.STOPPED)), "s"))
```

- [ ] **Step 2: Run red.** `./gradlew.bat :app:testDebugUnitTest --tests '*MediaModelsTest'`. Expect unresolved new types or the named behavioral assertion to fail.
- [ ] **Step 3: Implement the pinned interfaces.** For opted-in maps, overlay only the known runtime keys in memory. For non-opted-in input, return the authored JSON unchanged. Choose first playing, then first buffering/connecting, then previous eligible paused, then first paused. An absent title does not affect selection.
- [ ] **Step 4: Run green.** `./gradlew.bat :app:testDebugUnitTest --tests '*MediaModelsTest' --tests '*AgentDataTest' --tests '*WidgetInstancesTest'`. Expect zero failures.
- [ ] **Step 5: Commit only this task's files.** `git commit -m "feat(media): define runtime fields and session selection"`.

### Task 2: Read native sessions and resolve bounded local artwork

**Files:** Create `app/src/main/kotlin/dev/miyonlama/agentwidget/MediaRuntime.kt`, `MediaListenerService.kt`, `MediaArtworkStore.kt` in that same directory; create tests `app/src/test/kotlin/dev/miyonlama/agentwidget/MediaArtworkStoreTest.kt`. Modify `app/src/main/AndroidManifest.xml`, `app/src/main/kotlin/dev/miyonlama/agentwidget/WidgetAssetResolver.kt`, and its existing `WidgetAssetResolverTest.kt`.

**Interfaces — consumes:** Task 1 types. **Produces:** `MediaRuntime.current(context: Context): MediaFrame`, `frames(context: Context): StateFlow<MediaFrame>`, `resync(context: Context): Unit`, `suspend perform(context: Context, expectedEpoch: String, expectedSessionId: String, action: MediaAction): Boolean`, and `openPlayer(context: Context, sessionId: String): PendingIntent?`. Service connection/disconnection methods may stay internal.

Artwork API: `MediaArtworkStore.encode(bitmap: Bitmap): EncodedArtwork`; `acquire(directory: File, artwork: EncodedArtwork): ArtworkLease`; `markPublished(directory: File, key: String?): Unit`; `clear(directory: File): Unit`. `ArtworkLease : AutoCloseable` exposes `key: String` and `url: String`. Add optional `managedMediaDir: File? = null` to `WidgetAssetResolver` without breaking existing callers.

- [ ] **Step 1: Write failing cache/resolver tests.** Pin managed URLs to `https://agentwidget.local/runtime/media/<64-lowercase-hex>.png`. Test atomic replacement, active/in-flight retention, cleanup of only managed files, another instance's path, encoded traversal, symlink escape where supported, non-PNG suffixes, remote URLs, and authored assets remaining unchanged. Representative assertions:

```kotlin
val authoredAssets = File(temp.root, "layout/assets").apply { mkdirs() }
val instanceMediaDir = File(temp.root, "runtime/media").apply { mkdirs() }
val otherAssets = File(temp.root, "other/assets").apply { mkdirs() }
val filename = "a".repeat(64) + ".png"
File(instanceMediaDir, filename).writeBytes(byteArrayOf(1)) // Resolver fixture, not a decoded image.
val managedUrl = "https://agentwidget.local/runtime/media/" + filename
val resolver = WidgetAssetResolver(authoredAssets, managedMediaDir = instanceMediaDir)
assertNull(resolver.resolve("https://agentwidget.local/runtime/media/../secret.png"))
assertTrue(resolver.isBlocked("content://media/artwork"))
assertTrue(resolver.isBlocked("https://example.com/cover.png"))
assertNull(WidgetAssetResolver(otherAssets).resolve(managedUrl))
```

- [ ] **Step 2: Run red.** `./gradlew.bat :app:testDebugUnitTest --tests '*MediaArtworkStoreTest' --tests '*WidgetAssetResolverTest'`; expect the managed route/lease assertions to fail.
- [ ] **Step 3: Implement native source and cache.** Use platform APIs only. Declare the listener with `android.permission.BIND_NOTIFICATION_LISTENER_SERVICE` and its platform service action; register after connection, clean up on disconnect. Generate one process epoch and opaque token-based session IDs; keep controllers and player PendingIntents private. Catch access loss and emit honest setup/connecting/unavailable states. Buffering/connecting sessions use CONNECTING with their package retained; a disconnected listener uses CONNECTING without a selected session or enabled transport. Callback workers discard superseded metadata/artwork results.
- [ ] **Step 4: Implement the pinned bounded artwork policy.** Use bitmap fields in order `METADATA_KEY_ART`, `METADATA_KEY_ALBUM_ART`, `METADATA_KEY_DISPLAY_ICON`. Downsample to at most 512×512, preserve original aspect, encode PNG off the main thread, and name bytes by SHA-256. Use title then display-title; artist then album-artist then display-subtitle. Missing values remain empty for template fallbacks. Ignore URI-only artwork. Keep current/in-flight cache leases until publication/capture completes. Grant no new filesystem/network privileges.
- [ ] **Step 5: Verify green and compile native adapters.** Run `./gradlew.bat :app:testDebugUnitTest --tests '*MediaArtworkStoreTest' --tests '*WidgetAssetResolverTest' --tests '*MediaModelsTest' :app:assembleDebug`; expect zero test failures and BUILD SUCCESSFUL. Also verify `perform` refreshes session selection and supported actions immediately before dispatch, then refuses a mismatched epoch/token. Do not enable device access or install yet.
- [ ] **Step 6: Commit only the listed source/test/manifest changes.** `git commit -m "feat(media): add native session source and local artwork"`.

### Task 3: Capture HTML actions and map them through the real image transform

**Files:** Create `app/src/main/kotlin/dev/miyonlama/agentwidget/ActionGeometry.kt`, `app/src/main/assets/action-capture.js`, `app/src/test/kotlin/dev/miyonlama/agentwidget/ActionGeometryTest.kt`, `app/src/test/resources/media/action-capture.test.mjs`, and `app/src/test/resources/media/action-hitboxes.html`. Modify `app/src/main/kotlin/dev/gonodono/webwidgets/shooter/WebShooter.kt`, `WebShot.kt` in the same package, and `WidgetRenderer.kt`, `AgentWidgetProvider.kt`, and `GuiActivity.kt` under `app/src/main/kotlin/dev/miyonlama/agentwidget/` for capture-result and lease ownership.

**Interfaces — consumes:** source frames/leases from Tasks 1–2. **Produces:** `Box(left: Double, top: Double, right: Double, bottom: Double)`; `TapRegion(id: Int, action: MediaAction, label: String, box: Box)`; `ActionManifest(viewportWidth: Double, viewportHeight: Double, regions: List<TapRegion>)`; `ActionLayout(frameWidthPx: Int, frameHeightPx: Int, contentBounds: Box, regions: List<TapRegion>)`. Manifest boxes are CSS pixels; layout boxes are native frame pixels.

Provide `ActionGeometry.parse(json: String): ActionManifest` and `map(manifest: ActionManifest, frameWidthPx: Int, frameHeightPx: Int, bitmapWidthPx: Int, bitmapHeightPx: Int, density: Float): ActionLayout`. Invalid geometry throws `IllegalArgumentException` with a concrete reason.

Append optional `captureJs: String? = null` to `WebShooter.shoot` and `captureJson: String? = null` to `WebShot.Complete`. Extend `WidgetRenderer` with optional `managedMediaDir: File? = null`; extend `render` with `mediaFrame: MediaFrame? = null`. Add `interaction: RenderedInteraction? = null` and `artworkLease: ArtworkLease? = null` to `RenderOutcome.Success`. `RenderedInteraction(layout: ActionLayout, epoch: String, sessionId: String?)` associates native source identity outside page data.

- [ ] **Step 1: Write failing geometry/collector tests.** Use one 400×200 CSS manifest with `Box(10.0, 10.0, 60.0, 60.0)`. Pin these expected transforms:

```kotlin
val manifest = ActionManifest(400.0, 200.0, listOf(
    TapRegion(0, MediaAction.PAUSE, "Pause", Box(10.0, 10.0, 60.0, 60.0))))
val full = ActionGeometry.map(manifest, 800, 400, 800, 400, 2f)
val capped = ActionGeometry.map(manifest, 800, 400, 400, 200, 2f)
assertEquals(Box(20.0, 20.0, 120.0, 120.0), full.regions.single().box)
assertEquals(full.regions, capped.regions)
assertEquals(Box(20.0, 220.0, 120.0, 320.0),
    ActionGeometry.map(manifest, 800, 800, 400, 200, 2f).regions.single().box)
```

Also test nine regions, unknown commands, nonfinite/zero/clipped bounds, overlapping targets after rounding, empty labels, below-48-dp final targets, and disabled/hidden targets. The Node fixture supplies geometry/style stubs to run the app-owned collector; assert rotated/skewed/clipped ancestors fail and ordinary translation/positive axis scaling are measured correctly.
- [ ] **Step 2: Run red.** `./gradlew.bat :app:testDebugUnitTest --tests '*ActionGeometryTest'` and `node --test app/src/test/resources/media/action-capture.test.mjs`. Expect missing collector/parser/transform failures.
- [ ] **Step 3: Implement the manifest and same-view capture.** The collector returns a plain object with JSON fields `viewportWidth, viewportHeight, regions`; each region has `id, action, label, left, top, right, bottom`. On rejection it returns `{error: "concrete reason"}`. Add `internal suspend fun WebView.evaluateResult(js: String): String?` in the shooter package to retain the callback JSON; reject null/error results in the parser. Collect visible enabled `[data-agent-action]` elements in document order, using `aria-label` then nonempty text. Reject labels over 160 characters and capture JSON over 64 KiB. Never accept page-supplied session/authority data. Check fonts/readiness within the existing timeout; compare manifests immediately before and after native draw and reject changed geometry.
- [ ] **Step 4: Wire effective data and resource ownership.** Only opted-in renders obtain `mediaFrame ?: MediaRuntime.current(context)`, acquire managed artwork, and overlay runtime fields. The default editor cache is private/temporary; installed publication supplies a per-widget private directory explicitly. Preserve existing asset/CSP rules and static defaults. Update every existing Success consumer now: preview, diagnostic, and provider success/error/cancellation paths must close leases in finally, including invalidated-preview early returns. Later publication retains the published artwork before closing. Propagate cancellation instead of publishing it as a fresh error. The mapper applies the actual fit-center transform, rounds outward to native pixels, then rechecks overlap/bounds/48-dp size; no browser coordinates are reused.
- [ ] **Step 5: Verify green.** Run `./gradlew.bat :app:testDebugUnitTest --tests '*ActionGeometryTest' --tests '*WidgetAssetResolverTest' --tests '*WidgetSizingTest' :app:assembleDebug` and `node --test app/src/test/resources/media/action-capture.test.mjs`; expect zero failures. The test HTML has four separated, clearly labeled targets and binds action/disabled state from real runtime fields; it is a QA fixture, not the final capsule.
- [ ] **Step 6: Commit the capture/geometry changes and fixtures.** `git commit -m "feat(widget): capture and validate native action geometry"`.

### Task 4: Publish matched native targets and reject stale command authority

**Files:** Create `app/src/main/kotlin/dev/miyonlama/agentwidget/MediaActionStore.kt`, `MediaActionReceiver.kt`, `WidgetActionViews.kt`, and `WidgetPublisher.kt` in that directory; create `app/src/test/kotlin/dev/miyonlama/agentwidget/MediaActionStoreTest.kt` and `app/src/main/res/layout/widget_touch_region.xml`. Modify `app/src/main/AndroidManifest.xml`, `app/src/main/res/layout/widget_image.xml`, and `app/src/main/kotlin/dev/miyonlama/agentwidget/AgentWidgetProvider.kt`.

**Interfaces — consumes:** Task 3 `RenderOutcome.Success`/`RenderedInteraction`. **Produces:** `ActionRequest(widgetId: Int, revision: String, regionId: Int)` with `uri(): String` and companion `parse(uri: String): ActionRequest?`; `ActionAuthority(widgetId: Int, revision: String, epoch: String, sessionId: String?, regions: Map<Int, MediaAction>)`; `MediaActionStore(privateRoot: File)` with `stage(record: ActionAuthority): Unit, activate(widgetId: Int, revision: String): Unit, current(widgetId: Int): ActionAuthority?, invalidate(widgetId: Int): Unit`.

Define pure `MediaActionPolicy.authorize(request: ActionRequest, record: ActionAuthority?, installedIds: Set<Int>, sourceEnabled: Boolean, current: MediaSnapshot): MediaAction?` for transport only. Native `WidgetPublisher.update(context: Context, widgetId: Int, mediaFrame: MediaFrame? = null, notifyFileObservers: Boolean = true, isCurrent: () -> Boolean = { true }): Unit` is suspending, bounded, and the sole installed publication path. It reads existing authored roots without forcing legacy migration. Produce `WidgetActionViews.build(context: Context, widgetId: Int, revision: String, success: RenderOutcome.Success): RemoteViews` and `setupIntent(context: Context, widgetId: Int): Intent`.

- [ ] **Step 1: Write failing authority tests.** Use TemporaryFolder and pure models. Stage must not activate; failed updates leave the previous active record. Cover wrong widget/region/revision, source off, revoked access, process epoch change, same-package replacement token, unsupported action, and OPEN/SETUP replayed through the transport receiver. Representative assertions:

```kotlin
val id = 101
val revision = "00000000-0000-0000-0000-000000000001"
val authority = ActionAuthority(id, revision, "epoch-a", "session-a", mapOf(0 to MediaAction.PAUSE))
val request = ActionRequest(id, revision, 0)
val snapshot = MediaSnapshot("epoch-a", "session-a", MediaStatus.PLAYING, actions = setOf(MediaAction.PAUSE))
val store = MediaActionStore(temp.root)
store.stage(authority)
assertNull(store.current(authority.widgetId))
store.activate(authority.widgetId, authority.revision)
assertNull(MediaActionPolicy.authorize(request, store.current(id), setOf(id), false, snapshot))
assertNull(MediaActionPolicy.authorize(request, authority, setOf(id), true,
    snapshot.copy(sessionId = "replacement-token")))
assertNotEquals(request.uri(), request.copy(widgetId = id + 1).uri())
assertNotEquals(request.uri(), request.copy(regionId = request.regionId + 1).uri())
```

- [ ] **Step 2: Run red.** `./gradlew.bat :app:testDebugUnitTest --tests '*MediaActionStoreTest'`; expect missing store/policy or stale-authority assertions to fail.
- [ ] **Step 3: Implement publication and private transport.** Use `context.filesDir/media-actions/<id>/` for staged records plus atomic `active.json` revision pointer; retain at most the active and newest staged record. Canonical UUID revisions and `agentwidget://media/<id>/<revision>/<region>` distinguish immutable explicit transport PendingIntents; extras alone never identify a command. Declare the receiver `exported=false`. Revalidate with the policy and `MediaRuntime.perform`; rejected taps request a current render and never retry a transport automatically. Keep receiver work short and finish async results in `finally`.
- [ ] **Step 4: Implement the compatible native overlay.** Root FrameLayout holds the existing fit-center ImageView plus per-region non-clickable padded FrameLayouts containing transparent clickable FrameLayouts. Apply each child RemoteViews' own padding/label/PendingIntent; use API-16 integer padding on minSdk 26, not unguarded API-31 layout setters. Use direct session-supplied activity PendingIntents for OPEN; use a direct explicit GuiActivity intent for SETUP with action `dev.miyonlama.agentwidget.MEDIA_SETUP` and extra `mediaSetupWidgetId`. Do not use `AppWidgetManager.EXTRA_APPWIDGET_ID` for setup, because the existing activity treats it as configuration.
- [ ] **Step 5: Integrate artifact and legacy behavior.** `WidgetPublisher.update` uses the existing nine-second helper, writes diagnostics, stages authority, publishes image/regions together, activates only on success, marks artwork published, then releases capture leases. Guard every host write with `isCurrent()`. On failure publish no new action/image mismatch; keep last successful diagnostic artifacts. Use `context.filesDir/media-runtime/<id>/artwork/` even for a legacy shared authored layout. Diagnostic renders instead use private cache directories, write redacted `last-interactions.json` beside existing PNG/error outputs, close leases, and never call stage/activate/markPublished. Keep DUMP and fixed 720×360 diagnostics unchanged.
- [ ] **Step 6: Verify green and native feasibility before later UI work.** Run `./gradlew.bat :app:testDebugUnitTest --tests '*MediaActionStoreTest' --tests '*ActionGeometryTest' :app:assembleDebug` and the Task 3 Node command; expect zero failures. Follow the backup gate below, then run the commands below after adding a disposable widget on a separate Nova page and setting `$widgetId` to its newly discovered ID. Explain access and let the user grant it in Android settings. Confirm each supported target changes the intended player's actual state; manually REFRESH between taps until Task 5 adds automatic updates. Compare visible edges and actual tap results at two sizes. Compare `run-as dev.miyonlama.agentwidget sha256sum files/media-actions/$widgetId/active.json` before/after targeted RENDER_TEST; the hash must remain unchanged. If arbitrary native target placement fails, stop here with evidence rather than switching to a fixed strip or shipping cosmetic buttons.

```powershell
& $adb -s $serial install -r app/build/outputs/apk/debug/app-debug.apk
# Add/configure the disposable widget, then discover its ID; never reuse a Gothic ID.
& $adb -s $serial push app/src/test/resources/media/action-hitboxes.html "/sdcard/Android/data/dev.miyonlama.agentwidget/files/widgets/$widgetId/layout/widget.html"
& $adb -s $serial shell am broadcast -a dev.miyonlama.agentwidget.SET -p dev.miyonlama.agentwidget --ei appWidgetId $widgetId --es key agent.media.enabled --es value true
```

- [ ] **Step 7: Commit only Task 4 changes after this gate.** `git commit -m "feat(widget): publish native media controls with scoped authority"`. Record unavailable legacy-API hardware coverage honestly; keep API-26-compatible code and unit transforms.

### Task 5: Coalesce live updates and close the instance lifecycle paths

**Files:** Create `app/src/main/kotlin/dev/miyonlama/agentwidget/MediaRefreshScheduler.kt` and `app/src/test/kotlin/dev/miyonlama/agentwidget/MediaRefreshSchedulerTest.kt`. Modify `MediaRuntime.kt`, `WidgetPublisher.kt`, `AgentWidgetProvider.kt`, and `BootReceiver.kt` under `app/src/main/kotlin/dev/miyonlama/agentwidget/`; extend existing `WidgetInstancesTest.kt` only for changed lifecycle behavior.

**Interfaces — consumes:** source frames and publisher from Tasks 2/4. **Produces:** `MediaRefreshScheduler(scope: CoroutineScope, coalesceMillis: Long = 150, render: suspend (Int, MediaFrame, Boolean, () -> Boolean) -> Unit)` with `request(widgetId: Int, frame: MediaFrame, filesChanged: Boolean = false): Unit`, `remove(widgetId: Int): Unit`, and `close(): Unit`. The callback receives ID, frame, whether file observers must be notified, and a generation-validity check.

- [ ] **Step 1: Write failing queue tests using existing coroutine primitives.** Use `runBlocking`, `CompletableDeferred`, a small injected coalescing interval, and bounded `withTimeout`; add no coroutines-test dependency. Pin `latestPendingReplacesIntermediateFrames` with the assertions below, then add `identicalMetadataDoesNotRerender`, `manualRefreshForcesRender`, `mediaOnlyUpdateDoesNotNotifyFileObservers`, `mixedPendingRequestKeepsFilesChangedFlag`, `removeInvalidatesInflightGeneration`, and `slowWidgetDoesNotBlockAnotherId`. Assert at most one active and one latest pending render per ID and no stale callback commits.

```kotlin
// Inside runBlocking, with the normal coroutine/channel imports.
val started = CompletableDeferred<Unit>()
val release = CompletableDeferred<Unit>()
val published = Channel<String>(Channel.UNLIMITED)
val scope = CoroutineScope(coroutineContext + SupervisorJob())
fun frame(title: String) = MediaFrame(MediaSnapshot("epoch", "session", MediaStatus.PLAYING, title = title))
val queue = MediaRefreshScheduler(scope, coalesceMillis = 1) { _, value, _, isCurrent ->
    if (value.snapshot.title == "A") { started.complete(Unit); release.await() }
    if (isCurrent()) published.send(value.snapshot.title)
}
queue.request(101, frame("A"))
withTimeout(1_000) { started.await() }
queue.request(101, frame("B"))
queue.request(101, frame("C"))
release.complete(Unit)
assertEquals("C", withTimeout(1_000) { published.receive() })
assertTrue(published.tryReceive().isFailure)
queue.close()
scope.cancel()
```

- [ ] **Step 2: Run red.** `./gradlew.bat :app:testDebugUnitTest --tests '*MediaRefreshSchedulerTest'`; expect the missing scheduler or named scheduling behavior to fail.
- [ ] **Step 3: Implement shared per-instance lanes.** Connect the render callback to `WidgetPublisher.update(context, id, frame, filesChanged, isCurrent)`. Route installed manual/source updates through the same lane. Deduplicate source snapshots, not authored-file refreshes; merge the pending file-notification flag with OR. Source-only updates never emit the existing STATE_CHANGED file-reload broadcast. Keep ordinary agent commands' notification behavior.
- [ ] **Step 4: Wire source and widget lifecycle.** Native events request only installed opted-in IDs; an active preview uses the source flow separately. Reconcile subscriptions on source enable/disable, resume, boot, reconnect, add/delete, and restore. Stop artwork encoding/render work with no consumer. Invalidate old/new ID authority and managed caches on restore, regenerate for the new ID, and cancel removed consumers. Never move private command authority with user layout files or force `WidgetInstances.ensure` merely to store runtime artwork for a legacy shared layout.
- [ ] **Step 5: Verify green.** Run `./gradlew.bat :app:testDebugUnitTest --tests '*MediaRefreshSchedulerTest' --tests '*WidgetRefreshTest' --tests '*WidgetInstancesTest' --tests '*MediaActionStoreTest'`; expect zero failures. On the disposable widget, confirm automatic track/play-state changes, app switching, no redraw for progress-only changes, and an unrelated static widget's HTML/data/assets remaining unchanged.
- [ ] **Step 6: Commit the scheduler/lifecycle changes.** `git commit -m "feat(media): refresh opted-in widgets without editor reloads"`.

### Task 6: Ship the capsule preset and draft-safe editor controls

**Files:** Create `templates/media/widget.html`, `templates/media/data.json`, `templates/media/assets/display.ttf`, `templates/media/assets/OFL.txt`, and `templates/media/widget.test.mjs`; mirror the shipped files under `app/src/main/assets/templates/media/`. Create `app/src/main/kotlin/dev/miyonlama/agentwidget/MediaEditor.kt`, `TemplateNames.kt`, and `app/src/test/kotlin/dev/miyonlama/agentwidget/TemplateNamesTest.kt`. Modify `GuiActivity.kt` and `AndroidTemplateAssets.kt` in the main package.

**Interfaces — consumes:** source flow/current frame, renderer interaction layout, and `WidgetActionViews.setupIntent`. **Produces:** `TemplateNames.label(directory: String): String` and `directory(label: String): String`; `@Composable MediaSourcePanel(frame: MediaFrame, onSetup: () -> Unit)` and `@Composable ActionOverlay(layout: ActionLayout, modifier: Modifier = Modifier)`. Preserve existing template labels and directory mappings, especially Spotify demo.

- [ ] **Step 1: Write failing preset and name tests.** Follow the Spotify Node VM pattern: throw on metadata `innerHTML` insertion; assert hostile/missing text is safe, all six statuses render the prescribed copy, unsupported buttons are disabled, the main action is explicit play or pause, and artwork accepts only the managed route or local placeholder. Assert all persisted data values are strings, opt-in is exactly `"true"`, and bundled/source files match byte-for-byte. Pin name mappings:

```kotlin
assertEquals("Live media", TemplateNames.label("media"))
assertEquals("media", TemplateNames.directory("Live media"))
assertEquals("Spotify demo", TemplateNames.label("spotify"))
assertEquals("spotify", TemplateNames.directory("Spotify demo"))
```

- [ ] **Step 2: Run red.** Run `node --test templates/media/widget.test.mjs` and `./gradlew.bat :app:testDebugUnitTest --tests '*TemplateNamesTest'`. Expect missing preset/name behavior to fail. On the disposable widget/editor, record the still-missing live-preview/source-panel behavior as the native red check.
- [ ] **Step 3: Implement the real preset.** Adapt only the approved v5 widget composition, not its surrounding browser demo UI or simulated onclick handlers. Keep the large square cover and right column; use the existing demo font/license, a real runtime artwork URL or inline local placeholder, two-line title, one-line artist, and real allowlisted attributes. Use a compact artwork/open-player/resize-hint mode below 320×176 CSS viewport units; full-mode buttons remain at least 48 dp after mapping. Include permission, reconnecting, empty, and missing-art states. Do not alter the old Spotify demo's 3:4 book fixture or the Gothic theme.
- [ ] **Step 4: Add the editor controls without rebuilding the editor.** Show source status/app and the setup/recovery action only for opted-in drafts. Explain broader notification access before the explicit Android settings button; decline keeps static editing usable. Handle the setup action/extra separately from AppWidget configuration and validate the ID. Observe live frames only while the relevant editor is active. Use current-draft references (`rememberUpdatedState` or equivalent), hoist pending Fields values so they are not recreated by source events, and render the latest draft without calling `reload()`. Show tap outlines from `ActionLayout` using the preview image's own fit transform.
- [ ] **Step 5: Verify green and the actual draft race.** Run `./gradlew.bat :app:testDebugUnitTest --tests '*TemplateNamesTest' :app:assembleDebug` and `node --test templates/media/widget.test.mjs templates/spotify/widget.test.mjs themes/gothic/theme.test.mjs`; expect zero failures. In both HTML and Fields tabs, leave edits unsaved, change media, and verify the preview updates while the edits remain. Verify applying then switching widgets, canceling configuration, rotating/resizing, revoking/restoring access, and toggling tap outlines. The status and native setup screen must not accidentally enter Add widget mode. No new UI-test dependency is required; retain screenshots and authored-file hashes for these device checks.
- [ ] **Step 6: Commit only Task 6 files.** `git commit -m "feat(media): add live capsule preset and editor status"`.

### Task 7: Verify the integrated feature and preserve recovery evidence

**Files:** Update `README.md`, `PRODUCT.md`, and create `docs/research/2026-12-01-live-media-verification.md` with actual results/limits. Store device backups, screenshots, package/build information, and redacted diagnostics under a fresh `C:/Users/YOUR_USER/AppData/Local/Temp/opencode/live-media-<timestamp>/` folder. No generated private authority/session data enters git.

**Interfaces — consumes:** the installed feature and redacted `last-interactions.json`. **Produces:** verified operational/recovery instructions and evidence tied to actual device/widget IDs and the tested commit.

- [ ] **Step 1: Run the full automated check batch.** Use the local environment above, then:

```powershell
./gradlew.bat :app:testDebugUnitTest :app:assembleDebug --no-daemon
node --test templates/media/widget.test.mjs templates/spotify/widget.test.mjs themes/gothic/theme.test.mjs app/src/test/resources/media/action-capture.test.mjs
$env:PYTHONDONTWRITEBYTECODE='1'
python -m unittest discover -s themes/gothic -p test_nova.py -v
git diff --check
```

Expect all suites/builds to pass with zero failures; report actual counts, not historical counts. Fix failures before hardware completion or integration options.
- [ ] **Step 2: Recheck backups/identity before hardware work.** Run `adb devices -l` and identify the intended Infinix; use its explicit serial everywhere. Before the first Task 4 install, and again if state changed before this task, export current Nova through its UI and pull readable widget/layout files. Capture the home screen using on-device screencap followed by adb pull, avoiding binary PowerShell redirection. Hash authored widget files and the Nova export. Preserve unreadable owner-only workspaces in place; do not chmod or replace them.
- [ ] **Step 3: Exercise real player and permission states.** Check title/artwork/state, each supported control, app switching, a same-package session restart, paused-session retention, missing artwork, permission denial/revocation/regrant, app-process recovery, and listener reconnection. Use already installed session-capable players; explicitly list unavailable compatibility checks. Do not simulate native success with the browser mockup.
- [ ] **Step 4: Prove isolation and geometry.** At regular/resized widget frames and two orientation/size configurations available on the target, compare native tap outcomes to redacted measured bounds. Check 48-dp targets, square artwork, right-column controls, long titles, compact fallback, disabled skips, unused-area touches, and stale PendingIntents. Test two live instances plus one static widget; a slow/bad instance cannot replace another. Confirm targeted and ID-less command semantics and diagnostic non-activation.
- [ ] **Step 5: Preserve and document recovery.** Save final render/action diagnostics, actual IDs, source permission state, APK hash, authored-file hashes, screenshots, test logs, and final Nova export. Verify preexisting Gothic/Spotify authored content and launcher records remain intact. Document the local artwork route, exact opt-in/runtime keys, allowed actions, access/recovery steps, user-granted permission limits, XOS delays, and tested versus untested Android/player configurations. Keep the default existing home setup unless the user separately asks to replace it.
- [ ] **Step 6: Commit documentation/results and hand off.** `git commit -m "docs(media): record verified controls and recovery workflow"`, staging only intended project docs. Finish with the selected execution skill's whole-branch review and local integration handoff. Do not push, merge, or delete the worktree without authorization.

## Self-Review Record

Completed December 1, 2026 against the approved spec, current callers, and existing test/dependency patterns; this was an in-thread review, not a delegated review.

| Spec requirement | Owning tasks and checks |
| --- | --- |
| Opt-in, flat runtime fields, selection, native source/access | Tasks 1–2: rule tests, scoped resolver/cache tests, compiled adapters; Task 7 permission/player QA |
| Same-capture geometry and supported native rectangles | Task 3 transform/collector tests; Task 4 early on-device hit-region gate |
| Immutable identity, private authority, stale-session rejection | Task 4 store/policy/URI tests and diagnostic hash check; Task 7 app/session recovery |
| Latest-only updates and lifecycle/legacy isolation | Task 5 queue/lifecycle tests, Task 4 legacy root separation, Task 7 multi-instance checks |
| Approved capsule, all states, draft-safe setup/editor | Task 6 preset/name tests and native unsaved-draft checks |
| Compatibility, source restrictions, backups, recovery, scope | Global constraints plus Task 7 complete regression/evidence and documentation |

Type/default names and cross-task consumers were checked. The self-review added concrete fixtures, capture JSON/error behavior, lease cleanup at every existing caller, shared lane/file-notification rules, separate legacy runtime roots, explicit verification commands, and the non-configuration setup extra. All five Review Focus entries have named tests/checks in their owning task. No spec gaps remain in the plan; native feasibility is deliberately a gate rather than an unverified claim. No application code, dependency, device state, or implementation test was changed/run to author this plan.

## Execution Handoff

The full design is approved. The plan still needs the user's review and execution-method choice. **Recommend Native execution:** these seven tasks share media identity, render geometry, and publication interfaces; retaining one implementation context avoids repeated handoff cost, while focused tests, the early native feasibility gate, and a final independent branch review remain mandatory. Subagent-driven execution is also supported if the user prefers per-task independent review.
