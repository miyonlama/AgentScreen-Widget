# AgentScreen Widget: authoring without app source

Agent Widget renders agent-authored HTML, flat JSON string maps, and local assets
into independent Android widgets. Creating or changing a design needs no app
source, Kotlin, or APK rebuild. The editor and companion share authored content.

## Requirements and connection

- An installed APK advertising agent protocol version 1.
- Standalone widgetctl.py and Python 3.10 or newer. No packages or checkout needed.
- Android platform-tools adb and an authorized USB or wireless connection.
- An Android widget launcher; new-instance requests also require pinning support.

Launch Agent Widget once after installation. Run adb devices -l and select the
device with --serial DEVICE. Multiple online transports require explicit
selection; ANDROID_SERIAL is also supported. Supply --adb PATH before the
command when adb is not on PATH.

ADB authorizes the computer broadly; this interface does not narrow ADB itself
to widgets. The provider requires platform DUMP permission and the actual shell
UID. Ordinary local apps cannot use it. No root, run-as, chmod, storage bypass,
account, network server, or permanent foreground service is required.

## Discover, export, edit, and publish

Replace DEVICE, WIDGET_ID, and CONTENT_REVISION with actual returned values:

~~~sh
python widgetctl.py --serial DEVICE capabilities
python widgetctl.py --serial DEVICE list
python widgetctl.py --serial DEVICE export --widget WIDGET_ID --out ./my-widget
python widgetctl.py --serial DEVICE preview ./my-widget --width 720 --height 360 --out ./preview.png
python widgetctl.py --serial DEVICE apply ./my-widget --widget WIDGET_ID --if-revision CONTENT_REVISION
~~~

Edit the exported files before preview/apply. Keep the content revision from
export. Use the selected instance's pixel dimensions from list for a matching
preview. Export requires a new/empty directory; preview refuses an existing
output file. Both preserve exact authored UTF-8 text and binary asset bytes.

Apply validates the complete candidate, checks the revision twice, preflights at
the current frame, then replaces only that instance. Validation, stale revision,
and preflight failures preserve installed authored files. A recoverable directory
swap retains the previous version until native publication succeeds.

A receipt returns revision, publicationRevision, frame width/height, and
publicationState: accepted_by_system. Android accepted the RemoteViews update;
the launcher drawing it requires separate visual verification. Content revisions
exclude generated artwork, playback events, and diagnostics. Export can preserve
bounded existing data text for repair; fix malformed JSON before preview/apply.

## Create an original design

Make an ordinary local directory with these files:

~~~text
my-widget/
  widget.html
  data.json
  name.txt       optional display name, at most 80 printable characters; no newline
  assets/        optional images, fonts, and licence text
~~~

Or export a starting point using a template name returned by capabilities:

~~~sh
python widgetctl.py --serial DEVICE export --template Clock --out ./new-design
python widgetctl.py --serial DEVICE pin ./my-widget
python widgetctl.py --serial DEVICE pin-status REQUEST_ID
~~~

Pin stages and renders the design, brings the app foreground, and opens launcher
confirmation. It initially returns pending with no widget ID. After confirmation,
the app installs the design into a newly assigned ID and records an installed
receipt. Its private completion callback does not depend on the launcher opening
the normal configuration screen. Manual addition/configuration still works.

If foreground launch loses its ADB response, the pending receipt is still
returned with launchRequested false and a pin_launch_failed launchError. Keep
its requestId, check pin-status, and retry delivery without staging another design:

~~~sh
python widgetctl.py --serial DEVICE pin-launch REQUEST_ID
~~~

This reuses the pending request. If Android already received its launcher request,
the app does not issue it twice; confirm the existing dialog or check status.

States are pending, installed, failed, unsupported, and expired. Android provides
no rejection callback: canceling the launcher dialog leaves pending until its
30-minute expiry, without inventing an ID. At most eight pending designs are
retained. Completed records keep only bounded receipts. An installed receipt
records creation; use list to check membership after a user removes a widget.

## Authoring rules

Use a viewport meta tag, transparent html/body, a responsive background shape,
and ordinary CSS. Runtime fields are window.agentData. Use textContent for
untrusted metadata. data.json must be one JSON object with only string values:

~~~json
{"title":"Hello","count":"12"}
~~~

The renderer captures a static bitmap. JavaScript runs during capture, not as a
continuous home-screen web app. Animations, network calls, file/content reads,
and arbitrary JavaScript native click handlers are unsupported. New appearances
need authored files; new Android integrations require shipped app capabilities.

Local images/fonts support PNG, JPEG, WebP, TTF, OTF, WOFF, and WOFF2. TXT and
Markdown licence files travel with bundles but remain blocked by the renderer.
Symlinks, traversal, and unsupported files are rejected. Windows case collisions
and reserved filenames fail explicitly rather than being renamed.

The media source requires the exact string "agent.media.enabled":"true".
Runtime media fields do not rewrite stored data. Supported native actions are
media.previous, media.play, media.pause, media.next, media.open, and media.setup.
HTML positions data-agent-action rectangles. Targets must be visible,
axis-aligned, nonoverlapping, and at least 48 dp. Notification access still
requires the user's actual action in Android settings.

## MCP stdio

~~~sh
python widgetctl.py --serial DEVICE mcp
~~~

Configure an MCP client with that executable and argument list. Connection is
lazy: initialization and tool discovery work before a device is connected.
Supported MCP protocol revisions are 2025-11-25 and 2025-06-18; the separate app
protocol version is 1. Stdout contains JSON-RPC only.

Tools are widgets_capabilities, widgets_list, widgets_export, widgets_preview,
widgets_apply, widgets_pin, and widgets_pin_status. Schemas describe local paths,
IDs, dimensions, and revisions. Preview returns image content; application errors
return isError: true with a stable code.

## Errors, receipts, and recovery

- conflict: content, frame, or media snapshot changed; export/recheck before retry.
- render_failed: fix the candidate; existing authored files remain installed.
- unknown_widget: run list; that instance no longer belongs to the provider.
- unsupported_version/unsupported: inspect capabilities and installed APK version.
- busy: bounded request/pin capacity is full; clean verified requests or allow expiry.
- recovery_failed: restored files still need native publication; export that widget to retry or repair it.
- transport_error: interrupted delivery/result; preserve the returned requestId.
- outcome_unknown: execution began without a durable result; reconcile content.

After interrupted transport, read the same receipt before repeating a mutation:

~~~sh
python widgetctl.py --serial DEVICE result REQUEST_ID
~~~

Repeated result reads never execute again. The companion cleans verified results
but retains uncertain ones. Death after publication and before result persistence
can leave an uncertain outcome even when new content is installed. Use exported
content revisions to reconcile it, not a blind retry.

Cached receipts are served before recovery. Discovery and unrelated instances
remain usable when one widget cannot recover. A selected-instance export retries
its publication; if rendering still fails, the bundle remains exportable with
recoveryRequired true and a structured recoveryError. Repair it and apply the
fresh revision. Successful apply clears the pending publication marker.

## Public wire contract

Authority: content://dev.miyonlama.agentwidget.agent. Stream UTF-8 JSON with
adb shell content write --uri URI to /v1/requests/LOWERCASE-UUID. Read
/v1/responses/SAME-UUID with content read. Delete /v1/requests/SAME-UUID with
content delete after verifying its result. Use binary subprocess pipes, never
shell-interpolated HTML or base64 command arguments.

~~~json
{"version":1,"operation":"list","parameters":{}}
~~~

Success has version, requestId, ok:true, and result. Failure has version,
requestId, ok:false, and error with code/message. Wire bundles contain html,
dataJson (exact JSON text), assets (relative name to base64 bytes), and optional
name. Export takes exactly one widgetId/template; preview takes bundle/width/
height; apply takes widgetId/expectedRevision/bundle; pin takes bundle;
pin_status takes requestId. Unknown operation/parameter fields fail explicitly.

Limits: 1 MiB HTML, 1 MiB data, 128 assets, 8 MiB per asset, 16 MiB total decoded
content, 32 MiB per request, preview sides 64–2048 pixels. At most 32 transport
requests are retained for 30 minutes. Expiry cleanup is opportunistic on later
operations, not a background service. Force-stop recovery requires reopening
the app. No untested Android/launcher compatibility is implied by the protocol.

## Reproduce release acceptance

The distribution can contain only the non-debuggable APK, this guide,
widgetctl.py, and the acceptance directory. Install the APK with adb install -r,
then open Agent Widget once. Copying these artifacts to an empty directory is
sufficient; the acceptance script imports no application or repository code.

First pin acceptance/fixture through the companion and confirm it in the launcher.
Read pin-status to obtain the actual newly installed ID, then run:

~~~sh
python acceptance/verify.py --adb PATH_TO_ADB --serial DEVICE --widget DISPOSABLE_ID --out ./acceptance-results
~~~

This script changes that disposable widget. It checks non-debuggability,
discovery, isolated previews, complete byte-preserving export/import, data and
asset updates, stale conflicts, invalid-render preservation, and both supported
MCP revisions. It asserts that every other installed content revision remains
unchanged. Remove the disposable widget through your launcher afterward.

The repository's current release build uses its existing debug signing key.
Non-debuggable behavior has been tested; production signing and distribution
are separate work. Preserve the signing key when updating an existing install.
