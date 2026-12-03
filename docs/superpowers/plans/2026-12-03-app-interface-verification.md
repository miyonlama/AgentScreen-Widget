# Everyday library native verification — 2026-12-03

## Status

The repaired debug build is installed on the confirmed Infinix X6728B, hardware serial `147394057V003638`. This report records observed results and remaining limits; it is not a claim that every design scenario or a production release has been verified.

The first installed implementation failed all four original UI checks. Repairs connected real rendering, installed-instance discovery, detail navigation, Settings actions, transactional saving, and foreground launcher pin requests. Literal Kotlin interpolation and unapplied theme colors were corrected. Authored drafts now live in isolated private session directories; saved state contains only their references.

## Automated host results

| Check | Result |
| --- | --- |
| JVM suite after final source fixes | 155 tests: 153 passed, 2 skipped, 0 failures/errors |
| Companion and UI-harness Python suite | 17 passed: 15 companion tests and 2 accessibility timeout tests |
| Gothic/Nova Python suite | 1 passed |
| Spotify, media, Gothic and action-capture Node suites | 25 passed |
| Debug build | `assembleDebug` completed; updated APK installed successfully |
| Release build before final review fixes | Passed |
| Release build after final review fixes | Not verified: two attempts crashed because the Windows host could not allocate native memory; the second used a 1 GiB heap, one Gradle worker, Serial GC and two active processors |
| Whitespace check | `git diff --check` passed |

The two Windows skips are `AgentBundleTest.refusesSymlinkExportWhereSupported` and `WidgetAssetResolverTest.managedSymlinkCannotEscapeInstanceWhereLinksAreSupported`.

Host commands used the configured JDK 17 and SDK. No package identity, authority, Android component, protocol, SDK level, dependency, template HTML/assets, or Gothic theme source changed.

## Device results

The original four checks passed together after the first repair: installed previews and numeric IDs, installed-card details, real Clock gallery/detail rendering, and Settings help. The reviewed build also passed each of the two added replacement checks: canceling the replacement confirmation and keeping a confirmed replacement staged until explicit Save.

All six individual checks have passed against the reviewed debug build. There is **no clean combined six-check result**: different combined runs were interrupted by Android CLI accessibility timeouts or ADB server/device-discovery errors. `device-reviewed.log` records the four original checks passing together, while `device-clean-run.log` records both replacement checks passing together. The final combined run, `device-verified.log`, ended with four passes and two transport/tool failures. These failures are not omitted or counted as passes.

The verifier retries an accessibility subprocess timeout once, reports the retry, and exposes a repeated timeout. A regression test failed before that recovery existed; both recovery and persistent-failure tests now pass. Application assertions and nonzero tool exits are never retried or suppressed. A temporary native UI Automator backend also failed to obtain accessibility dumps and supplied no passing evidence. The Android CLI instrumentation helper was restarted once; neither the target app's data nor its installed widgets were reset.

Read-only public companion `capabilities` and `list` operations succeeded against the installed build through the confirmed TCP transport. They reported protocol version 1 and installed IDs 46/47/48. The installed APK's SHA-256 matches the final built debug APK: `42828fe8d03decdc7156c3e374583abeecd6298b43ba8a526ca58553588e68f0`.

Additional assertions exercised filters, Advanced HTML/data/diagnostics/refresh, dirty-navigation Keep editing, a draft name surviving rotation, and an Android notification-settings round trip. Rotation settings were restored. The earlier helper's final text-button Back lookup failed after scrolling; the preceding assertions completed, and final verification uses system Back.

Dark status-bar icons were unreadable before the fix. The screenshot assertion found zero bright icon pixels before `enableEdgeToEdge`, and 1,510 afterward. Native screenshots confirm visible system-bar icons and real rendered previews.

## Preservation baseline

The original external archive contains 32 files. An explicit-path archive immediately before installation matched all 32 SHA-256 values. Recursive shell tar stopped at an unreadable historical backup folder and initially produced a misleading partial archive; no restore or permission change was performed.

Both the original and resumed AppWidgetManager dumps contain installed AgentScreen IDs **46, 47 and 48**. ID 49 was already absent; verification does not claim to have preserved or recreated an installed ID 49.

Final post-verification comparison passed: all 20 baseline authored HTML/data/asset files and both retained private pin-state files match their SHA-256 baseline values. Installed IDs remain exactly 46/47/48. The 32 external baseline paths and six internal baseline paths were all readable in the explicit-path post-verification archives. Only generated interaction metadata for widgets 46–48, profile-install metadata, WebView preferences and GUI preferences changed. Last-render images retained their original hashes.

No test clicks Save, requests or confirms a pin, removes a widget, clears application data, changes the default launcher, or grants notification access. Replacement tests change only a private draft and discard it. Rotation settings ended at their original values: accelerometer rotation 1 and user rotation 0. Night mode stayed automatic and font scale stayed 1.0.

The pre-existing `widgets/44-before-gothic` folder is not readable through the shell archive route. This pass does not claim a byte-level comparison of that folder. No operation targets it.

## Final review and fixes

One fresh-context read-only reviewer examined base `50b2a6b` through HEAD plus the working-tree repairs and untracked files. Five Important findings were addressed in one fix pass:

1. Calendar and Prayer controls now write the actual template keys: `pct`, `days`, `Fajr`, `Dhuhr`.
2. Late pin completion preserves changed, unrelated and launcher-scoped drafts. Submitted session/revision metadata persists with the request.
3. Media/frame conflicts allow retry when the saved authored revision is unchanged. An authored conflict still requires reload.
4. Existing instances expose a confirmed Change layout flow. Replacement staging retains the exact target and loaded revision, replaces isolated draft assets, and remains dirty until Save.
5. System Back stays intercepted during busy editor operations.

Regression evidence includes failing old field mappings, missing decision/replacement APIs, a missing native Change layout control, and the failing dark-icon screenshot assertion. The final JVM suite is green with the two named skips. No second reviewer was dispatched.

## Decisions and costs

- Keep authored bytes in private session files and only UUIDs in saved state. A missing or pruned reference fails visibly and requires reopening; oversized Android state Bundles are avoided.
- Use the confirmed TCP/TLS transports only while hardware identity matches. Verification aborts rather than operating on a different device.
- Review source while device evidence is collected. Every subsequent source fix must be rebuilt, installed and checked again.
- Follow the bundled templates' actual keys rather than incorrect plan examples. Exact-key tests guard the existing rendering contract.
- Follow a completed pin automatically only for the unchanged submitted draft on its pending screen. Other editors stay open; viewing the added instance may require a manual My widgets visit.
- Preserve the current launcher composition and leave notification grants to the user. This pass does not create a disposable physical widget or exercise a new live grant.
- Keep unmeasured performance and speculative failures out of completion claims. Existing artwork cleanup, revision checks and cross-ID guards remain; an unmeasured edge case may need a later targeted regression.

## Deferred minors

- With more than ten installed widgets, an evicted thumbnail can remain loading until navigation or an external refresh. The cache remains bounded.
- The media-access dialog can say connected/playing from the permission bit alone. Actual playback state is shown by the media source panel.

## Remaining verification limits

No fresh physical launcher confirmation, late-callback race, media-changing-during-save race, actual notification grant, first-run empty installation, screen-reader traversal, or light/expanded-window/font-scale appearance was verified in this repair pass. Unit coverage is not presented as a substitute for those native checks. Current release-variant verification remains blocked by host native-memory exhaustion. Task 9 therefore remains partially verified; the old progress-ledger completion line is superseded by its recovery notes.

At the end of the repair verification, the source changes and evidence report remained uncommitted on `app-interface`, with the worktree preserved for review. No production publication, push or merge had occurred. Integration was not offered as complete because release verification and a clean combined native run remained unresolved.

## Integration authorization

After those limits were disclosed, the user explicitly requested merging into `master` and pushing on 2026-12-03. The integration keeps the documented verification limits and deferred findings; authorization to merge does not convert the blocked checks into passing results.

Local `master` retains the pre-publication history. The published source commit `114e1f9` has exactly the same tree as the original publication source `4267e00`, which descends from local `master`. The interface branch descends from the published lineage. Joining the histories therefore retains the tested interface tree and the original commit history. At the time of the request, the remote had only `main`; the requested push creates `master` without changing the remote default branch.

## Evidence location

Private device archives, SHA-256 maps, logs, helper scripts and screenshots are in:

`C:/Users/lamam/AppData/Local/Temp/opencode/ui-repair-20261203/`

Key files include `device-red.log`, `resume-build.log`, `review-red.log`, `review-contract-red.log`, `review-green-build.log`, `change-layout-red.log`, `layout-timeout-red.log`, `companion-harness-final.log`, `device-final.log`, `device-reviewed.log`, `device-six-final.log`, `device-native-backend.log`, `device-clean-run.log`, `device-verified.log`, `release-low-memory.log`, `native-capabilities.json`, `native-list.json`, `installed-build-manifest.json`, `installed-apk-verified.txt`, `status-bar-contrast.txt`, `preservation-report.json`, `external-before.tar`, `internal-before.tar`, `external-preinstall-complete.tar`, `external-after.tar`, `internal-after.tar`, and their SHA-256 maps.

Early dark screenshots precede the status-bar fix. `picker-inspect.png` and `my-widgets-final-dark.png` show the final installed implementation, rendered previews, numeric widget IDs and corrected system icons.
