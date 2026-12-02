# Live media verification and recovery

Verified on December 1, 2026. This record covers the live-media implementation
from execution base `4054d3a` through permission-race fix `9c12825`, followed by
independent-review corrections in `7a36eb3`. Earlier
Gothic work was separately completed; this feature does not replace that home.

## Tested environment and local evidence

- Infinix X6728B, Android 15 / API 35, 720 × 1600, Nova 8.8.8 (88800).
- Explicit ADB serial: `DEVICE_SERIAL`. Other devices were connected;
  no command was allowed to fall back to a different device.
- Application: `dev.miyonlama.agentwidget`, debug build, minSdk 26 and
  compileSdk/targetSdk 37 unchanged. No dependencies were added.
- Gothic instances 46–48 were preserved. Live QA used disposable instances
  49 and 50. Static instance 46 participated in isolation checks.
- Real players: Morphe YouTube (`app.morphe.android.youtube`) and Files
  (`com.google.android.apps.nbu.files`) playing a local silent WAV.
  Stock YouTube and YouTube Music were disabled and were not enabled for QA.

Primary evidence directory on the test machine:

```text
C:/Users/YOUR_USER/AppData/Local/Temp/opencode/live-media-20261201-205137/
```

Earlier native sizing, transport, editor, and backup evidence:

```text
C:/Users/YOUR_USER/AppData/Local/Temp/opencode/live-media-20261201-184232/
```

The primary directory contains the actual APK, test logs, screenshots,
redacted interaction diagnostics, native probe source, and recovery results.
Generated artifacts and private transport/session authority are not committed.
The temporary instrumentation probe runs with the target application's access;
it is a QA tool, not a shipped component or an alternate permission grant.

| Artifact | SHA-256 |
| --- | --- |
| `tested-permission-fix.apk` | `FE1332F1F9C47023BA0280A47F20A011577818CC60F888D82D586390E871973A` |
| `tested-review-fixes.apk` (final installed build) | `B9689E93817D1B30D373E10704AE3137495EC3DD883D8F9124295D03890CE8B7` |
| `before.novabackup` (Task 7 UI export) | `886E1E588240986D26641FA51FAD60FFFDA4D33E4AA7CE00AEA7A8C69A1E9DAF` |
| `final.novabackup` (post-cleanup UI export) | `2F5F421370702ACEA4EBE2F6703AC0D1211A22DC4C00EB1E207AC7A6F589B182` |

Use the local final manifest and preservation report for subsequent review
fixes, the final APK, cleanup state, and the final Nova export. The hashes above
identify the integrated acceptance baseline and remain useful after later fixes.

## Automated verification

The permission-fix batch built the debug APK and reported 94 JVM tests passed,
one skipped, zero failures; 25 Node tests passed; and one Nova transformation
test passed. `git diff --check` found no whitespace errors. The full batch is:

```powershell
$env:JAVA_HOME='C:/Program Files/Eclipse Adoptium/jdk-17.0.21.10002-hotspot'
$env:ANDROID_HOME='C:/Users/YOUR_USER/AppData/Local/Android/Sdk'
./gradlew.bat :app:testDebugUnitTest :app:assembleDebug --no-daemon
node --test templates/media/widget.test.mjs templates/spotify/widget.test.mjs themes/gothic/theme.test.mjs app/src/test/resources/media/action-capture.test.mjs
$env:PYTHONDONTWRITEBYTECODE='1'
python -m unittest discover -s themes/gothic -p test_nova.py -v
git diff --check
```

Check each command's exit status before proceeding. The local evidence records
fresh final counts; a skipped JVM test is not represented as a passing test.
After the independent-review corrections, the same full batch reported
95 JVM tests passed, one skipped, 25 Node tests passed, and one Nova test passed.
The debug build and whitespace check also passed. The skipped case was
`WidgetAssetResolverTest.managedSymlinkCannotEscapeInstanceWhereLinksAreSupported`;
the Windows test environment did not supply its symlink capability.

## Native acceptance results

| Check | Observed result and evidence |
| --- | --- |
| Automatic live updates | Instances 49 and 50 followed real playing/paused state and metadata together without manual `REFRESH`. Static 46 did not refresh. `suite-results.json`. |
| Supported transports | Real Play, Pause, Next, Previous when advertised, and Open were exercised. Unsupported Previous was absent. Native edge taps worked at the two verified drawable sizes. Earlier Task 4 evidence. |
| Selection and retention | Files replaced paused Morphe while Files played. Returning from Files restored the eligible paused player. Paused metadata remained visible. |
| Missing artwork | A real Files session supplied no bitmap artwork. Both live instances rendered the local square placeholder. `artwork-result.json`, `missing-artwork-49.png`, `missing-artwork-50.png`. |
| Stale targets after refresh | An actual retained immutable PendingIntent was rejected after a new publication; its fresh replacement controlled the real player. `suite-results.json`. |
| Same-package replacement | Restarting Morphe produced a different session token. The old Play PendingIntent did not start the replacement session; fresh Play worked. `restart-result.json`. |
| Process and listener recovery | The application process was killed as its own UID. The system rebound the listener, both instances acquired a new epoch, and paused state recovered. `task7-process-recovery.json`. |
| Permission revocation | Actual user revocation automatically produced `PERMISSION_REQUIRED`, removed transports, and showed “Connect your music” in both instances. `permission-result.json`, `task7-permission-green.png`. |
| Permission regrant | The user regranted access in Android settings. Both widgets recovered transport without reopening the editor. `task7-permission-regrant.json`. |
| Instance and legacy isolation | Targeted `SET`/`REFRESH` affected the requested instance. ID-less `SET` remained legacy-only; exact original legacy bytes were restored. ID-less `REFRESH` updated both live instances. `suite-results.json`. |
| Invalid instance | Malformed geometry in 50 failed without replacing 49's authority or stopping 49's updates. Exact fixture HTML/data were restored. `suite-results.json`. |
| Diagnostic non-activation | Targeted 720 × 360 `RENDER_TEST` did not change either active home revision. Diagnostics cannot activate transport. `suite-results.json`. |
| Unsaved drafts | Real media changes retained dirty HTML and Fields. Resume retained drafts when saved files were unchanged. Apply persisted the intended draft; canceling a staged template preserved installed assets. Earlier Task 6 evidence. |
| Geometry and composition | Native 164 × 178 dp and 344 × 178 dp drawable frames were checked. Artwork stayed square; metadata and controls shared the narrower right column. Unused metadata-area taps left playback paused. |
| State/viewport matrix | Browser geometry checks covered 30 state/viewport combinations, long titles, compact fallback, and enabled targets of at least 48 CSS pixels. Browser checks supplement native checks. |

The permission regression initially failed with
`Timed out: revocation becomes permission_required`. On this device,
`listenerDisconnected` could precede the secure-setting update, leaving the
source at Connecting. A scoped `ContentObserver` now observes
`enabled_notification_listeners` while live widgets or a live preview exist.
The same user-mediated revoke test then passed without app resume.

Nova's reported live height exceeded the drawable frame by 16 dp on this
configuration. Interactive-only sizing subtracts platform vertical widget
padding for the Nova compatibility path. Static sizing remains unchanged.
Resizing invalidates old authority and native children before a replacement
capture, including when the replacement geometry fails validation.

## Authoring and recovery contract

Author layouts in `widget.html`, flat string fields in `data.json`, and local
assets beside the layout. Only `{"agent.media.enabled":"true"}` opts in;
JSON boolean `true`, different capitalization, and absent flags do not.
Native `media.*` fields overlay the effective render map without rewriting
saved files. The full field/action contract is in the README's Live media section.

Artwork uses session bitmap metadata in ART, ALBUM_ART, DISPLAY_ICON order.
URI-only artwork falls back to the local placeholder. Managed PNGs use the
synthetic local `/runtime/media/` route. This does not permit remote downloads,
`file:` or `content:` requests, traversal, or arbitrary private-file reads.

Allowlisted native actions are `media.previous`, `media.play`, `media.pause`,
`media.next`, `media.open`, and `media.setup`. Authored rectangles must be fully
visible, axis-aligned, nonoverlapping, at least 48 dp, and limited to eight.
Rounded visuals belong on pointer-inert decoration around rectangular targets.
The renderer fails unsupported geometry instead of publishing displaced targets.

Transport intents bind the widget, published revision, region, process epoch,
and selected session. Open uses the selected session's activity PendingIntent.
Public diagnostics contain bounds and revision, not tokens or executable intents.

For setup or recovery:

1. Open Agent Widget and select the intended instance or its Live media preset.
2. Open **Media access and recovery** and read the access explanation.
3. Open Android notification-access settings. The user must toggle Agent Widget
   there. Notification access is broad; this feature uses media sessions rather
   than notification text. No ADB grant was used in acceptance.
4. Start or resume a session-capable player. Enlarge a compact widget if its
   controls cannot meet the minimum target size.
5. For Reconnecting or Unavailable, verify access and reopen Agent Widget to
   resynchronize. After force-stop, launch the app before expecting callbacks
   or broadcasts. Use a targeted `REFRESH` for a new home publication.

Preserve backups before experimenting. Nova exports must come through its UI.
Some external instance directories are owner-only; leave them intact and use
normal configuration staging. Never change filesystem permissions to bypass
that restriction. QA used `cache/widget-config/49/layout/` and normal Save.

## Limits and remaining compatibility checks

- Verified Android/device/host combination is Android 15, Infinix X6728B,
  and Nova 8.8.8. Older Android versions, work profiles, and other launchers
  were not hardware-tested.
- The configured Nova home stayed portrait during a landscape request.
  Two native portrait drawable sizes and a landscape editor preview were
  checked; native landscape home hit-testing remains unverified.
- Morphe and Files supplied real session evidence. Other players, URI-only
  artwork from a real player, and every player's action quirks need separate
  device checks. URI-only policy is covered by implementation/unit checks.
- XOS can delay background process/listener delivery. The observed process
  recovery does not guarantee uninterrupted delivery, reboot recovery, or
  recovery after every OEM battery restriction. No permanent foreground
  service was added.
- Same-size saved-file writes with deliberately restored modification times
  can evade the editor's lightweight resume-change detection.
- The Nova sizing adjustment depends on this host's padding behavior and the
  default HOME identity. Different active hosts or future Nova behavior may
  require revisiting that narrow compatibility path.
- No pinning, seeking, animated progress, volume, queues, providers, formulas,
  visual editor, root, overlay, launcher replacement, or account flow was added.

The original Spotify demo remains static, the agenda remains explicitly a
sample, and widgets 46–48 and the existing launcher content remain the
preservation baseline. Independent review, final export hashes, and exact QA
cleanup outcomes are retained with the local handoff evidence.

## Cleanup and preservation

Disposable widget 50 was removed through Nova's UI, and the system's installed
widget list was then verified as 46, 47, 48, and 49. The temporary package
`dev.miyonlama.agentwidget.qa` was uninstalled; package enumeration confirmed
its absence. Existing live QA instance 49 was retained as instructed.
Notification access remains user-granted and enabled; rotation is restored to
`free`. No launcher replacement, push, merge, or worktree deletion occurred.

Sixteen readable authored files across the original and Gothic workspaces
matched the preinstall hashes, including all eight authored Gothic files.
The owner-only `44-before-gothic` workspace was preserved in place. The native
acceptance suite independently asserted exact restoration of legacy data bytes.

Nova's final export was saved through its backup UI as
`2026-12-01_22-23.novabackup` and copied locally as `final.novabackup` after
the write completed. ZIP integrity was verified. Comparing all 33 baseline
launcher records found unchanged content, geometry, icons, and widget IDs.
Only the volatile `modified` timestamp on QA instance 49's row changed.
See `launcher-preservation.json`, `authored-preservation.json`,
`final-device-state.json`, and `final-home-preserved.png` in the evidence directory.

## Independent review and regression corrections

A fresh independent reviewer examined `4054d3a..9383dfc`, all five plan review
focus areas, and the execution rulings. Two findings were graded Important;
one preview finding was initially Minor. The executor graded the preview bug
Important because it breaks normal unsaved template staging. All three were
reproduced before correction and fixed in the single review pass:

1. `MediaRuntime.current` no longer reconciles publication consumers or queues
   home renders. A diagnostic snapshot read therefore cannot enroll installed
   widgets as a side effect. Explicit refresh, listener, lifecycle, and preview
   subscriptions retain source reconciliation. A cold diagnostic can show the
   current Connecting snapshot until an actual source consumer synchronizes.
2. `AgentData.script` escapes every `<` in serialized JSON as `\u003c` before
   embedding it in HTML. Metadata such as `<!--<script>` remains literal text
   and cannot consume the containing widget markup at the HTML tokenizer boundary.
3. Live-frame collector teardown cancels only the preview Job that collector
   created. Loading Clock from Live media now renders the staged static preview
   without Save and without modifying installed HTML or data.

The native regression source and standalone runner are committed under
`app/src/test/resources/media/`. They require no added test-library dependency.
The HTML test parses the actual bundled template and the renderer's injected
document in Android WebView, then checks literal metadata and a working control.
The transition test drives the real configuration UI. The snapshot test uses
retained live instance 49 with an intentionally fresh publication registry;
it does not claim a new two-instance cold-process acceptance run. Earlier
two-instance integration evidence remains distinct.

Each native mode failed on the original installed build and passed after the
fixes: `snapshot`, `html`, and `transition`. The inline-data JVM regression also
failed before the fix and passed afterward. Evidence logs are preserved as
`execution-record/review-*-red.log` and `execution-record/review-*-green.log`.
The regression probe was uninstalled again after the passing runs.

Example device regression command, from the repository root:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File app/src/test/resources/media/run-render-regressions.ps1 -Sdk 'C:/Users/YOUR_USER/AppData/Local/Android/Sdk' -Jdk 'C:/Program Files/Eclipse Adoptium/jdk-17.0.21.10002-hotspot' -Serial DEVICE_SERIAL -Output 'C:/Users/YOUR_USER/AppData/Local/Temp/opencode/media-render-regression' -Mode html
```

Use `snapshot` or `transition` for the other modes. The transition mode expects
a disposable live instance (`-WidgetId 49` by default) and cancels configuration
after its assertions. The snapshot mode expects installed live widgets. Stop
any existing Android CLI UI-inspection session before the transition mode so
only one UiAutomation client connects. Uninstall `dev.miyonlama.agentwidget.qa`
after testing. Do not run this configuration regression against a widget with
an unrelated unsaved editor draft.
