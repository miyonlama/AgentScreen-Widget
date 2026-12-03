# Live media widget — design

Date: 2026-12-01
Status: approved by the user on December 1, 2026; builder check complete.
Baseline: `cbc71b9` on `transparent-canvas`. No implementation is included in this document.

## Intent

Give Agent Widget a complete, useful live music widget while preserving its agent-first HTML workflow. The first release closes the media-data, automatic-update, and touch-action gaps identified in the [KWGT comparison](../../research/2026-12-01-kwgt-feature-gap-notes.md). Other data providers and authoring tools remain separate follow-on designs.

The user explicitly selected a working music widget, flexible HTML controls, and following the active media app. They approved the revised preview after asking for square artwork, then larger artwork on the left with the metadata and playback controls grouped farther right. Their annotated boxes describe proportions, not fixed measurements.

## Goals, non-goals, and constraints

Goals:

- Show the active player's artwork, track title, artist, app label, and playback state.
- Make previous, play/pause, next, and artwork-to-player taps work when the player supports them.
- Update from Android media events without an attached agent after setup.
- Keep layout in plain `widget.html`, authored values in flat string-map `data.json`, and local assets beside the template.
- Use the same render and action-bound measurements for the editor preview and home-screen image.
- Preserve independent instances, existing ADB commands, static templates, and recoverable user content.

Non-goals for this release: seeking, continuous progress animation, volume, queue browsing, player pinning, a formula language, a visual layer editor, general-purpose flows, arbitrary intent/shell execution, remote artwork downloads, KWGT preset compatibility, live wallpaper, or a lock-screen product.

Keep Kotlin/Compose, the existing WebView shooter, RemoteViews, minSdk 26, and current dependencies. No root, overlay permission, login, cloud account, or always-running foreground service. The first physical verification target remains the Infinix X6728B with Nova. Existing Gothic widgets, sample agenda, launcher content, and backups are preserved; introducing this feature does not authorize replacing their layouts or enabling device permissions automatically.

## Approaches

1. **Flexible HTML controls with native media access — selected by the user.** HTML authors mark actionable elements. The renderer measures their actual rectangles, and the published widget supplies matching native actions. This preserves arbitrary agent-authored composition but requires explicit geometry, stale-action, and resize checks.
2. **A fixed native control strip.** A standard native button row would be simpler, but it constrains where agents can place controls. The user declined this approach.

Native media sessions are the data/control source. An enabled notification listener provides the access needed for sessions owned by other apps. Use platform APIs already available below the app's minimum API; do not introduce a Spotify-specific SDK or Media3 dependency for this release. [A1–A3]

## Approved visual direction

![Approved media-widget composition](assets/2026-12-01-live-media-approved.png)

This is a browser design reference with sample artwork and text, not evidence of a working Android integration. It captures local mockup `music-widget-states-v5.html` in the paused state.

- Preserve the warm capsule, existing local font, restrained border, and clear playback controls.
- Artwork remains **1:1**, occupies approximately the left third at the reference size, and uses centered cover cropping when source art is not square.
- Track metadata and transport controls share the remaining right column. The button row is centered within that column, not across the whole widget.
- Title wraps to at most two lines; artist truncates to one line. Source/state text stays secondary.
- Reference artwork was approximately 160 pixels square in the approved browser viewport. This is a proportion reference, not a production constant or an Android dp measurement.
- Maintain usable native touch targets of at least 48 dp. When a very small frame cannot fit them, the bundled template uses artwork plus an open-player action and a resize hint instead of shrinking or overlapping transport targets. This compact fallback is a builder call, not a separately approved visual mockup.

## Behavior and states

| State | Display | Available actions |
| --- | --- | --- |
| Playing | Current artwork, title, artist, app label, Playing | Pause, supported skips, and open-player when supplied by the session |
| Paused | Retain the selected session's artwork and metadata | Play, supported skips, and open-player |
| Access required | Connect your music and a short explanation | Set up media access |
| Access granted but listener disconnected | Reconnecting to media; no claim that playback stopped | Open Agent Widget to inspect setup/recovery |
| No eligible session | Nothing playing yet and a local placeholder | Transport disabled; no invented player target |
| Missing metadata or artwork | Unknown track/artist as needed and a local square placeholder | Commands still follow the actual session's capabilities |
| Render/action error | Existing render diagnostics or a concise recovery state | Never leave newly positioned buttons operating an old action map |

The browser's instant toggles were simulations. The Android widget changes its displayed play state only after reading the player's actual state. Unsupported transport buttons remain visible but disabled in the bundled template and have no native click handler.

### Following the active player

Builder call: choose the first playing session in Android's priority-ordered list; otherwise the first buffering/connecting session; otherwise the previously selected paused session while it remains eligible; otherwise the first paused session in Android's order. An eligible session has a token and a meaningful playing, paused, buffering, or connecting state. Do not show a stopped session indefinitely or treat an unrelated notification as a media session. Selection is global for this first release because all live widgets follow the active app. [A1]

Session identity uses the media-session token, not just the package name. A new session in the same app is a new command target. Missing metadata does not disqualify an otherwise usable session. The exact fallback order among metadata title/artist fields is left to the builder, with tests.

## Authored files and runtime data

Opt in per widget using an ordinary string field:

```json
{"agent.media.enabled":"true"}
```

Only the exact string `"true"` enables the source. Existing templates without this flag remain static. A new **Live media** template opts in; **Spotify demo** remains a separate static example.

Keep persisted authored values unchanged. At render time, supply a new flat effective string map through the existing `window.agentData`:

| Runtime key | Contract |
| --- | --- |
| `media.status` | `playing`, `paused`, `connecting`, `permission_required`, `empty`, or `unavailable` |
| `media.title`, `media.artist` | Display strings, with template-owned fallbacks |
| `media.app`, `media.package` | Player label and package identifier |
| `media.artwork` | A renderer-local managed artwork URL, or empty |
| `media.canPlay`, `media.canPause` | `"true"`/`"false"` from current state/capabilities |
| `media.canPrevious`, `media.canNext` | `"true"`/`"false"` |
| `media.canOpen` | `"true"` only when the session supplies an app-opening PendingIntent |

For an opted-in widget, native runtime keys take precedence over stored keys in the `media.` namespace during rendering only. They are never written back into `data.json` or displayed as editable saved fields. Non-opted-in templates retain the current arbitrary-key behavior.

Templates continue using ordinary JavaScript and CSS; there is no new expression language or general binding compiler. Display media strings with `textContent`. Do not interpret player metadata as HTML. Native session tokens and command-authority data are never injected into the page.

### Local artwork

Read bitmap artwork supplied by the session; choose a documented metadata bitmap fallback order in implementation. Downsample before caching. If only a remote or content URI is supplied, use the placeholder in this release rather than widening template access or adding a downloader.

Store generated artwork under an app-managed per-instance runtime directory, separate from authored `layout/assets/`. Extend the existing local resolver with one narrow managed-artwork route under the same synthetic local origin. Canonicalize paths, allow only the instance's expected image files, and preserve all existing HTTP(S), `file:`, and `content:` blocking. The synthetic HTTPS origin remains an in-process file resolver, not a network request.

Artwork filenames identify immutable content. Retain images needed by in-flight or currently published renders; remove superseded managed files after they are no longer referenced. No listening history is added.

## Native media source and lifecycle

Add one media-source module around `MediaSessionManager`, `MediaController`, and a system-bound `NotificationListenerService`. The listener service declares the platform binding permission and service action. Register session-list changes and controller callbacks after connection; clean them up on disconnection or destruction. Do not poll notification text or dismiss notifications. [A1–A3]

Platform availability is still conditional: Android does not bind notification listeners on low-RAM devices running Android 10 or earlier, and listeners in a work profile are ignored. Keep minSdk 26, but treat unavailable media access honestly rather than promising the feature on every older device/profile. The initial Infinix verification target is unaffected by this older-API caveat. [A2]

The system access screen grants broader notification access than this feature needs. Explain this in the app before opening Android settings: Agent Widget uses the grant for current media sessions and does not collect other notification contents. The user can decline and keep using static widgets. No ADB command silently grants access.

Maintain a process-local current snapshot and notify only opted-in installed widgets and an active live preview. Deduplicate identical display state, coalesce bursts briefly, and keep at most one render plus one latest pending snapshot per instance. Ignore progress-only changes because this release has no continuously advancing timeline. Receiver work stays bounded; no foreground service or permanent wake lock is introduced.

On app resume, listener reconnection, boot/widget refresh, and widget restoration, resynchronize rather than trusting stale cached controller objects. If the process restarts, old transport authority is invalid until a fresh source snapshot and widget publication exist. XOS restrictions and force-stop can still delay updates; do not promise uninterrupted callbacks under those conditions.

A media event must refresh the preview from its current editor draft without reloading saved HTML/data or discarding unsaved edits. Keep this notification path separate from the existing file-change `STATE_CHANGED` reload path. Existing agent-write behavior is unchanged.

## HTML action contract

Mark a native action with standard HTML attributes, for example:

```html
<button data-agent-action="media.pause" aria-label="Pause">...</button>
```

Allow only these identifiers initially:

- `media.previous`, `media.play`, `media.pause`, `media.next`
- `media.open` for the selected session's app-opening PendingIntent
- `media.setup` for Agent Widget's own setup screen

The template sets Play versus Pause from runtime state and uses the ordinary `disabled` attribute for unavailable controls. Keep `aria-label` for the native control's accessible name. Arbitrary JavaScript click handlers, raw intents, package launches, URLs, and shell commands are not native actions.

### Capture and coordinate invariant

Extend the existing shooter/result path, rather than creating a second renderer. At the final measured, visually ready layout, capture the bitmap and a bounded action manifest from the same WebView before closing it. The manifest contains the CSS viewport dimensions, each actionable element's rectangle and accessible name, and action ID. Associate the native snapshot/session identity outside page-controlled data.

Builder calls for this release: at most eight visible actionable rectangles; finite positive bounds; no overlapping regions; and axis-aligned, fully visible rectangular hit targets. Ignore disabled/hidden targets. Reject unsupported, clipped, rotated, or ambiguous geometry with an actionable preview/render error instead of silently making a wrong region clickable. These are limits on the native action bridge, not bans on styling non-actionable HTML.

Transform CSS rectangles to the native widget frame using the captured viewport and bitmap dimensions. Preserve that relationship through bitmap memory downscaling and any ImageView scaling or letterboxing. Do not assume one CSS pixel equals one device pixel or simply reuse browser-preview coordinates. Preview tap outlines use the same validated manifest. Resize/orientation callbacks regenerate both image and manifest.

### RemoteViews publication

Publish one RemoteViews update containing the bitmap and its matching transparent native control regions. Keep a non-clickable parent so unused areas do not intercept touches. A supported FrameLayout composition with per-region padded wrappers is a candidate compatible with the existing minimum API; do not depend on API-31-only margin APIs without an older-API path. Exact layout resource organization is left to the builder. Supported layouts, padding, child RemoteViews, and click PendingIntents are documented platform primitives. [A4, A5]

Transport actions use explicit immutable PendingIntents to an app-private, non-exported receiver. Intent identity includes widget ID, render revision, and region ID; extras alone must not distinguish actions. Persist the generated command-authority record in app-private storage, not in agent-editable diagnostic files.

Before transport, validate installed widget ID, enabled source, known published revision, region/action ID, current access, current selected session identity, and supported command. A stale or mismatched tap does nothing and requests a current render; it must not operate another player. Recheck at dispatch, not only when drawing. Process restart invalidates old transport authority until republished.

For `media.open`, use the session-supplied app-opening PendingIntent directly when available. If absent, disable the artwork action; do not add broad package visibility or arbitrary launch fallbacks. `media.setup` uses a direct activity PendingIntent for Agent Widget. Avoid routing activity launches through the transport broadcast receiver. [A3, A5]

Bitmap, revision, and action manifest are one publication generation. Store the generation record before asking the host to display it; activate the published revision only on a successful update call. A brief stale-revision rejection during host handoff is acceptable; mismatched geometry is not. On render failure, retain previous successful diagnostic artifacts, publish no new mismatched actions, and keep error diagnostics available. Existing noninteractive render behavior remains compatible.

## App and agent workflow

- Add **Live media** to the existing template picker, using the current staging/Save/Add widget model.
- For a live widget, show source status, selected app, and a setup/recovery action alongside the preview. Read live values without treating them as saved editable fields.
- Provide a preview-only **Show tap regions** toggle backed by the real measured manifest.
- Continue `SET`, `REFRESH`, `RENDER_TEST`, and `DUMP` semantics and ID isolation. `SET` can enable the source or change authored values; native media events do not rewrite them.
- Preserve fixed 720×360 diagnostic rendering. Expose a separate redacted geometry diagnostic beside the existing render output for agent inspection; it contains action names, bounds, dimensions, and revision, never a session token or executable intent.
- Removing a widget unregisters its consumer and removes its own managed cache/authority records. Restoring IDs regenerates runtime data and PendingIntents rather than copying authority tied to the old ID. Canceling configuration preserves installed instances.

## Relationship to the other KWGT gaps

| Gap family | This release | Later design, not a present commitment |
| --- | --- | --- |
| Live data and updates | Native media source and event-driven refresh | Clock/battery/calendar/weather providers with their own permission and update policies |
| Touch actions | HTML-marked, measured, allowlisted media actions | App/link actions and durable switches if requested |
| Formulas and helpers | Existing JavaScript plus documented media fields/examples | Discoverable binding/helper catalog and saved examples; no assumed Kode clone |
| Globals and reusable settings | Existing saved strings remain the source of truth | Typed field controls and reusable presets without replacing HTML |
| Visual editing and reuse | Source status and accurate tap-region preview | Asset pickers, packaging, and reusable HTML components; no visual scene-graph editor is implied |
| Flows | Media callbacks are the only new automation | User-defined trigger/action flows require a separate bounded design |

Do not build a generic provider registry or workflow engine for hypothetical later sources. Keep the first source and action model small; extract shared machinery when another approved source needs it.

## Verification and acceptance

Before implementation is called complete:

1. Unit checks cover session selection/ties/removal, missing metadata/artwork, supported-action flags, runtime merging without saved-file writes, and permission/disconnection transitions.
2. Geometry checks cover CSS/device scale differences, memory-capped bitmaps, letterboxing, frame changes, hidden/disabled/overlapping targets, the region limit, and independent instances.
3. Action checks reject unknown commands, wrong widget IDs, stale generations, lost access, replaced tokens in the same app, and old authority after process restart/restore. Verify identity for all PendingIntents and private receiver exposure.
4. Editor checks prove media updates preserve dirty drafts, staged cancellation preserves installed files, and existing static templates/ADB commands retain their behavior.
5. Build and run the applicable existing Android/template tests. Add only focused tests for the new behavior.
6. On the Infinix, verify real metadata/artwork and supported commands with available session-capable apps, including an app switch. Report any unavailable second-player check instead of installing unrelated apps silently.
7. Inspect actual home-screen taps against visible buttons at regular and resized frames. Verify the large square artwork and right-hand content column, missing artwork, long text, disabled controls, setup denial, grant/revocation, process recovery, and instance isolation. Browser mockups do not satisfy these device checks.
8. Back up current launcher/widget state before device QA and preserve final recovery evidence afterward. Permission grants require the user's actual system action. Do not replace the approved Gothic home or push/merge without separate authorization.

The critical feasibility check is accurate flexible native hit regions over the rendered image on the supported Android/launcher path. If that cannot be demonstrated, report the blocker before weakening the selected approach or shipping visual-only controls.

## Builder calls and remaining implementation choices

Calls proposed by this document: the opt-in/runtime key names; session-selection tie order; bounded rectangular action contract; separate runtime artwork route; no periodic progress redraw; supported-action gating; compact resize fallback; privacy explanation and user-granted access; and strict stale-session validation. These were not separate user selections and remain reviewable with the written design.

Left to the builder: class/file decomposition, exact bounded debounce interval, metadata fallback precedence, local image encoding/cache size limits, layout resource details, and test fixtures. These choices must satisfy the contracts above. No additional feature scope is delegated implicitly.

## Evidence and references

Approved visual artifact: the image above, captured from the local v5 browser mockup on December 1, 2026. Its artwork/font came from the existing `templates/spotify/assets/` demo. Preview states and tap-region simulation were checked at the current browser width and 390/360-pixel narrow layouts; they do not establish native Android correctness.

Current implementation anchors: `GuiActivity.kt`, `AgentWidgetProvider.kt`, `WidgetRenderer.kt`, `WidgetAssetResolver.kt`, `WidgetInstances.kt`, `WidgetSizing.kt`, the vendored `WebShooter.kt`, and `res/layout/widget_image.xml`. The current published view is a fit-center ImageView; matching that transform is explicit work for the new interaction path.

Official Android references checked December 1, 2026:

- [A1] MediaSessionManager — `https://developer.android.com/reference/android/media/session/MediaSessionManager`
- [A2] NotificationListenerService — `https://developer.android.com/reference/android/service/notification/NotificationListenerService`
- [A3] MediaController and PlaybackState — `https://developer.android.com/reference/android/media/session/MediaController` ; `https://developer.android.com/reference/android/media/session/PlaybackState`
- [A4] RemoteViews — `https://developer.android.com/reference/android/widget/RemoteViews`
- [A5] Enhance your widget — `https://developer.android.com/develop/ui/views/appwidgets/enhance`

## Builder check

A fresh, read-only Android builder check completed on December 1, 2026 and returned: “nothing important left.” No consequential planning questions were raised. The explicit platform-availability caveat above was recorded from the official reference during final source checking.

The user approved the full written design on December 1, 2026. Android implementation and device changes have not started; the next deliverable is the implementation plan.
