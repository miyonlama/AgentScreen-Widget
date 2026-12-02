# Agent authoring API verification — December 2, 2026

## Result and scope

The source-independent workflow passed on an Infinix X6728B running Android 15 with
Nova 8.8.8. The installed release is non-debuggable and retains R8 minification
and resource shrinking. A separate directory containing only the APK, public
companion/guide, and an original acceptance fixture/script performed the test.
The acceptance script imports no app source, project module, or build output.

The supported workflow is discovery, complete export, isolated preview,
revision-checked apply, and launcher-confirmed addition. Agents edit ordinary
HTML, a flat JSON string map, and local assets. No root, run-as, chmod, direct
private staging, cloud endpoint, new dependency, or permanent service was used.

## Build and automated checks

- JVM after review fixes: 130 tests, zero failures/errors, two skips for Windows symlink support.
- Companion after review fixes: 15 Python unittest cases passed.
- HTML/action/theme: 25 Node tests passed.
- Nova: one Python backup round-trip test passed.
- Debug and release APKs built successfully, including release vital lint.
- Native media regressions passed: full HTML/metadata safety, snapshot isolation,
  and live-to-static unsaved preview transition. These reflection-based tests ran
  against the debug build before installing the minified release.

The first transition invocation failed in instrumentation teardown because the
Android CLI interaction service held UiAutomation. The crash buffer identified
Cannot call disconnect() while connecting. After stopping only that QA helper,
the unchanged transition test passed. This initial failure remains in the logs.

The initial release build requested the unpublished optional
compose-group-mapping:2.2.10 artifact through AGP's built-in Kotlin. Disabling
includeComposeMappingFile resolved it. The ordinary R8 mapping remains available;
Compose group mapping is intentionally absent until toolchain versions align.

## APK-only acceptance

The initial and reviewed releases reported protocolVersion 1 and debuggable false. Android package
flags independently omitted DEBUGGABLE. The release artifact SHA-256 is:

~~~text
cfd0c0bb6101c9e99b33caa16231b077d554dc77055c96aaa90afec25cbd549a
~~~

Using only the copied public artifacts:

1. Discovered operations, templates, limits, installed IDs, frames, and revisions.
2. Pinned the novel fixture through Nova's visible confirmation. Only the
   completed pin status supplied the real new ID: 52 initially, 54 in the
   independent rerun using the reviewed APK and copied public artifacts.
3. Exported the disposable instance and previewed at 720×360 and 328×388 pixels.
   Every installed authored revision remained unchanged by preview.
4. Applied the original fixture and exported it again. HTML, JSON text, display
   name, PNG asset, and licence text were byte-identical.
5. Changed JSON data and the PNG together. Apply returned a new content revision
   and publicationState accepted_by_system.
6. Tried an old revision: conflict. Tried a uniform blank render: render_failed.
   A complete subsequent export exactly matched the last successful candidate.
7. Initialized MCP revisions 2025-11-25 and 2025-06-18, discovered seven tools,
   and called capabilities through each. Stdout contained JSON-RPC only.

Nova visibly displayed the updated title, detail, and changed asset. Android's
publication receipt alone was not used as proof of drawing. Resizing the release
widget from 328×388 to 328×598 pixels visibly recomposed the design and preserved
its authored revision. Force-stop followed by reopening also preserved content.
The normal configuration activity opened for ID 52 and was canceled without
saving. The earlier debug pin test created ID 51 and verified a complete public
export; cancellation created no false installed ID and remained pending.

## Security and preservation

A permissionless app attempted provider access and a legacy SET against the
disposable release instance. Provider access raised SecurityException, the probe
had no DUMP grant, and SET left the exported revision unchanged. The probe was
uninstalled. The provider additionally checks the actual Binder shell UID.

QA widgets 51–54 were removed through Nova. Deletion is asynchronous: the
first immediate list after removal still included 52, and a later read confirmed
removal. Final membership is exactly 46, 47, 48, and 49. No old ID was guessed or
overwritten during pinning. All four original public bundles are byte-identical
to their baselines, including the formerly owner-only ID 49. All 12 originally
readable authored-file SHA-256 values also match.

The launcher content rectangle (0,80)–(720,1568) is pixel-identical before and
after cleanup. This excludes changing status/navigation bars. Nova remains the
default home. The Gothic home, original Spotify workspace, both previous evidence
directories, worktree, and .superpowers directory were preserved. Nothing was
pushed, merged, or published.

## Evidence and reproduction

Local evidence directory:

~~~text
C:/Users/YOUR_USER/AppData/Local/Temp/opencode/agent-api-20261202-091401/
~~~

- release-only/: independently runnable distribution artifacts.
- release-acceptance/trace.json and result.json: complete black-box calls/results.
- release-artifacts-sha256.json: artifact provenance.
- release-pin-request.json and release-pin-status.json: pending and installed states.
- release-home-before-cleanup.png and release-resized.png: actual launcher drawing.
- release-security.json, release-restart.json, release-resize-result.json.
- preservation-after.json, api-list-after.json, public-after-46 through public-after-49.
- home-after-cleanup.png and home-comparison.json: home preservation.
- native-transition-crash-buffer.txt: original instrumentation failure.
- reviewed-release-acceptance/: complete repeat using the reviewed APK/public tools.
- reviewed-release-security.json: repeated ordinary-app rejection and installed-pin retry.
- reviewed-preservation.json, reviewed-list-after.json, reviewed-public-after-46 through reviewed-public-after-49.
- reviewed-home-after-cleanup.png and reviewed-home-comparison.json: final pixel-identical home.
- review-recovery-native-red.json, review-cached-native-red.json, review-recovery-native-green.json: native recovery regression.
- agent-widget-authoring.zip and release-bundle-sha256.txt: verified nine-file public distribution.

The initial pre-review APK was
5d2f7afe484cf7d71723446eb9297005931f4fd91ba71702662fee48cd8efa89.
Its release-only artifacts and initial acceptance remain intact. The reviewed
distribution is in release-reviewed/ with separate reviewed-artifacts-sha256.json
provenance; initial evidence was not overwritten.

Build/test logs and the task ledger remain under
.superpowers/sdd/2026-12-02-agent-authoring-api/. Reproduction instructions are in
the public authoring guide; tools/acceptance/verify.py uses only the public CLI.

## Independent review and fixes

The independent whole-feature review covered base 0d9f743 through 7099e28.
It found five Important issues, no Critical or Minor issues, and declined no
behavior. All five entered one fix pass:

| Finding | Correction and regression |
| --- | --- |
| Interrupted rollback lost publication intent after restoring a backup | Sync the recovery marker before rollback directory changes; test repeats recovery after the backup has already been renamed. |
| Recovery could publish a stale preflight | Capture and recheck content revision, frame, media snapshot, and scheduler generation; tests cover all four changes and lane removal/replacement. |
| Failed recovery blocked discovery, cached receipts, and repair export | Serve cached receipts before request preparation. Retry publication only for the selected instance export. Return repairable content with structured recovery metadata if rendering still fails. A successful repaired apply clears the marker. |
| Lost foreground-launch response discarded the pending pin ID | Return the pending receipt with launchError and launchRequested false. pin-launch retries the same request without staging another design. |
| Process death before transaction journaling leaked persistent stages | Track active stages under the workspace lock. Reclaim abandoned unjournaled stages during managed recovery/staging/deletion while retaining active and journaled work. |

Every fix has a regression observed RED then GREEN. The complete host suite and
both builds passed after the fix pass. No second review was commissioned.

An additional native fault fixture marked disposable widget 53 as needing
publication with blank authored HTML. On the old release, both capabilities and
a previously cached receipt failed with Blank render through the transport.
After updating to the fixed build, discovery succeeded, the cached old response
was returned unchanged, and the broken bundle exported with recoveryError.
Applying repaired public fixture files succeeded and cleared recoveryRequired.
The three native media regressions then passed again on the fixed debug build.
This uses a synthetic recovery marker, not instruction-level process termination.

The reviewed non-debuggable APK then repeated the complete APK-only acceptance
with new disposable ID 54. All checks passed, including both MCP revisions.
Ordinary-app provider access and legacy SET were denied again. pin-launch on an
already installed request returned its existing ID without staging a duplicate.
After removing both review QA instances, the four original bundles, 12 raw file
hashes, and launcher pixels matched the initial baselines again. No original
instance has pending publication recovery.

## Limits

- Native compatibility was tested on this Android/launcher combination only.
- Windows symlink tests skipped; containment logic still has ordinary path tests.
- Process-death file transactions and lost-result behavior have JVM coverage;
  no arbitrary instruction-level crash injection was performed on the phone.
- Media regressions were run on debug; release checks covered API, pinning,
  publication, resize, configuration entry, restart, and ordinary-app rejection.
- Notification access still requires the user's actual Android settings action.
- Launcher cancellation has no Android rejection callback; pending requests
  expire opportunistically after 30 minutes.
- Release currently uses the existing debug signing key. This verifies release
  behavior, not production signing readiness or store distribution.
- Live media's previously documented platform limits still apply.
