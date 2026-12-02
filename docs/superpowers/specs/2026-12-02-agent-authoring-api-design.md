# Agent authoring API and source-independent delivery

## Intent and authorization

Agent Widget is a runtime for independent widgets authored by AI agents. A person
with the installed APK, public documentation, and a companion tool must be able
to create a new design and change an existing instance without application
source, rebuilding, root, `run-as`, or private staging paths.

On December 2, 2026 the user accepted the recommended app-owned API, companion
CLI, MCP adapter, and APK-only acceptance milestone and asked to write it down
and begin. This document records that direction. Implementation details below
are engineering choices, not additional user requirements.

## Current behavior and gaps

The renderer already reads arbitrary HTML, a flat JSON string map, and local
assets at runtime. It supports independent instances, scoped media values and
actions, and diagnostic renders. No new template requires recompiling the APK.

The existing interface combines exported broadcasts, external file paths,
launcher dumps, and diagnostic files. Some app-created directories reject
direct shell writes. Broadcast delivery does not establish render completion.
The receiver accepts commands from unrelated local applications. Discovery,
bundle transfer, revision checks, and adding an instance lack a coherent API.

## Goals

- Discover protocol/app versions, capabilities, templates, instances, and frames.
- Export an instance or bundled template as ordinary editable files.
- Preview an original local design at explicit pixel dimensions without changing
  installed files, home views, live-consumer registrations, or action authority.
- Apply a complete bundle to one existing instance with a required content
  revision, preflight rendering, recoverable replacement, and a confirmed
  publication result. Preserve the old workspace on validation or render errors.
- Request a launcher-mediated addition using a staged custom design; distinguish
  request acceptance from user confirmation, configuration, and installation.
- Provide one dependency-free desktop CLI and a thin MCP stdio adapter sharing
  the same operations, validation, device selection, and error handling.
- Make the supported path work with a non-debuggable release APK.
- Restrict agent commands to the authorized ADB shell rather than all local apps.

## Non-goals and preservation

No LAN/cloud endpoint, account, persistent foreground service, launcher
replacement, visual editor, new rendering schema, new native data source, or new
widget preset is included. Retain the existing HTML/data/assets contract, media
behavior, and legacy ADB command names and targeting. Raw legacy filesystem
writes remain an advanced, non-transactional path.

Preserve widgets 46–49, original authoring workspaces, Gothic home, Nova
configuration, prior evidence, branch/worktree, and untracked `.superpowers/`.
Use a disposable instance for destructive acceptance cases. Do not push, merge,
replace the default home, grant notification access, or delete the worktree.

## Approaches

1. **Wrap current broadcasts and file pushes.** Smallest host change, but cannot
   solve owner-only storage, complete-bundle commits, or meaningful completion.
2. **App-owned API over ADB, CLI, and MCP — selected direction.** Retains the
   established connection while moving file operations and validation into the
   app. Structured tools remove protocol memorization from the agent.
3. **Paired LAN API.** Removes ADB setup but introduces network authentication,
   discovery, and background-server lifecycle. Defer until connection setup is
   demonstrated to be the remaining obstacle.

For approach 2, use an Android ContentProvider with streamed JSON requests and
responses through the system `content` command. This engineering choice avoids
an HTTP server, new dependencies, and a permanent service. A socket transport
can be added later behind the same operation contract if measurements justify it.

## Transport, trust, and resource bounds

- Authority: `dev.miyonlama.agentwidget.agent`; protocol version: integer `1`.
- The provider requires the platform `android.permission.DUMP` permission and
  verifies the actual Binder caller UID is the Android shell UID. Neither a
  package-name argument nor a token stored in authored HTML establishes trust.
- Protect the existing widget receiver with the same shell/system permission;
  app-originated and Android system widget broadcasts must continue working.
  Verify normal configuration, update, resize, and deletion on-device.
- Write UTF-8 request JSON to `/v1/requests/<uuid>` using `content write`. Read
  `/v1/responses/<uuid>` to execute it synchronously and obtain UTF-8 JSON.
  The companion uses binary-safe subprocess pipes, no shell interpolation.
- Cache each completed response under its unique request ID for replay-safe
  reads. Never silently re-execute an apply after a lost result. Reject an
  overwritten request ID. Delete both sides explicitly after transfer; expire
  abandoned requests after 30 minutes and bound outstanding requests.
- Bound request size, asset counts, decoded bytes, dimensions, rendering time,
  and retained staging. Reject malformed paths, symlinks, unsupported asset
  types, non-string data values, and unsupported protocol/operation fields.
- Only authored bundles and rendered diagnostics cross this boundary. Never
  export session tokens, PendingIntents, action stores, or arbitrary app files.

## Bundle and revision contract

A wire bundle contains `html` (UTF-8 string), `dataJson` (the original JSON text,
validated as a flat string map), `assets` (relative asset name to base64 bytes),
and an optional display `name`. On disk it remains `widget.html`, `data.json`,
`assets/`, plus optional `name.txt` in the exported bundle directory.

Limits: 1 MiB each for HTML and data, 128 assets, 8 MiB per asset, 16 MiB total
decoded authored content, and 32 MiB per request. Asset names are slash-separated
relative paths with no empty, dot, dot-dot, backslash, absolute, or control
segments. Preserve existing request blocking and supported image/font formats.
Preview dimensions are 64–2048 pixels per side, at most 4,194,304 pixels.

A SHA-256 content revision covers exact authored HTML/data/name and sorted asset
paths/bytes. Runtime media fields, generated artwork, diagnostic output, and
publication revisions do not change it. Every apply requires the revision last
read by its caller; a mismatch fails without replacing current user content.

## Operations

Every response includes protocol version, request ID, and `ok`. Success contains
`result`; failure contains a stable error `code` and useful `message`. Broadcast
acceptance is never represented as publication success.

An apply receipt reports `publicationState: accepted_by_system`: Android accepted
the native RemoteViews update. It does not claim that a launcher drew a frame;
that requires separate visual verification. Persist a started marker before
executing a request. If the process dies without a durable result, subsequent
reads return `outcome_unknown` and never execute that request again. The caller
can reconcile the content revision through list/export before a new request.

| Operation | Input and result |
| --- | --- |
| `capabilities` | App/protocol versions, available operations, limits, templates, native sources/actions, and pin support. |
| `list` | Installed IDs, display names, content revisions, current frame dimensions, and media opt-in state. |
| `export` | Installed ID or template name; returns complete bundle and content revision where applicable. |
| `preview` | Bundle and explicit width/height; returns PNG, dimensions, and non-executable interaction bounds. No installed instance is required. |
| `apply` | ID, expected revision, bundle; returns ID, new content revision, publication revision, and actual frame only after publication. |
| `pin` | Validated bundle; stages a bounded pending design and returns an app launch action for the companion. Returns a pending request ID, never an installed ID prematurely. |
| `pin_status` | Pending request ID; reports pending, installed ID, expired, or unsupported. |

Errors include `invalid_request`, `unsupported_version`, `unknown_widget`,
`conflict`, `render_failed`, `publication_failed`, and `unsupported`. A changed
frame or live source during preflight is a conflict requiring a fresh attempt.

## Apply, publication, and recovery

1. Decode and validate the candidate into a private staging workspace.
2. Read the selected widget frame and media snapshot. Render against staged
   assets using the normal renderer. A failed preflight touches no home views.
3. On the main thread, recheck installed membership, expected content revision,
   frame, and relevant live-session snapshot. Cancel that instance's old queued
   render so it cannot overwrite the accepted publication.
4. Install the complete candidate workspace through a journaled sibling-directory
   swap. Preserve the old instance directory until native publication succeeds.
   Shared legacy content is copied into the selected instance, never overwritten.
5. Publish the validated bitmap and native regions using the existing publisher
   and action-authority rules. Write diagnostics and the publication revision.
6. Finalize the transaction, notify the editor, and reconcile live consumers.
   If publication throws, restore the prior workspace and request restoration
   of its publication; report any incomplete recovery explicitly.

Recover an interrupted, uncommitted swap before managed workspace reads. A
committed journal keeps the new instance and cleans backup/staging. Recovery
must not resurrect a deleted widget. Application-managed edits are serialized
around the final swap; raw external legacy writes cannot provide transactional
guarantees and are documented accordingly.

After interrupted rollback, invalidate stale action authority and republish the
restored workspace before reporting API recovery as complete. Retain a recovery
marker and return `recovery_failed` if that publication fails. Ordinary app
lifecycle refreshes may complete recovery too. An uncertain request remains
uncertain even after filesystem recovery; recovery never replays its mutation.

## Addition and user control

Use Android's existing widget pin API when the launcher supports it. The provider
only stages the design. The companion uses an explicit `am start` to bring the
app foreground; the app then requests the launcher confirmation. Pinning does
not invoke the normal configuration activity. A private completion receiver
verifies the returned widget ID is installed and was absent before the request,
then renders and installs the staged design for that new ID. A mutable callback
PendingIntent is necessary for the system-supplied ID and must have an explicit
component, unique unguessable request URI, and one-shot delivery.

The staged bundle is identified by that pending ID, never an arbitrary path
from an intent. The user or launcher may cancel; status remains pending until
installation or expiry. Return a distinct failed status if post-pin rendering
fails. Keep normal manually added widget configuration intact and notification-
access consent entirely in Android settings.

## Companion tool and MCP

Use Python 3 standard library so the public companion needs no repository build
or package installation. Commands cover `capabilities`, `list`, `export`,
`preview`, `apply`, `pin`, and `pin-status`; `mcp` serves the same operations over
newline-delimited stdio JSON-RPC with explicit supported protocol revisions.
MCP tools describe arguments and return useful text plus preview image content.
No protocol logging goes to stdout in MCP mode.

Select one serial explicitly, or auto-select only when exactly one authorized
device is connected. Fail clearly on ambiguity. Never use `run-as`, chmod,
root, source introspection, private staging paths, or guessed instance IDs.
Export writes to a new/empty local directory unless overwrite is explicit.
The CLI records request IDs and distinguishes a lost result from a failed apply.
Document current MCP compatibility rather than claiming every client version.

## Verification and acceptance

- JVM tests: bundle validation, path containment, exact revisions, stale writes,
  successful swaps, rollback, interrupted recovery, and preservation of siblings.
- Companion tests: argument validation, binary transfer, device ambiguity,
  transport errors, output safety, and MCP initialize/list/call/error behavior.
- Existing JVM, Node, Nova, and native media regressions remain green.
- Build a non-debuggable release APK and distribute it with only the companion
  and public authoring guide to an isolated acceptance directory.
- Using only those artifacts, discover, export, author a novel design, preview
  multiple frames, apply to a disposable instance, update data/assets, reject a
  stale revision and invalid render, export again, and verify byte preservation.
- Verify ordinary local apps cannot invoke either the new API or legacy writes.
- Exercise launcher-mediated addition/cancellation where available, and keep
  platform-owned confirmation distinct from API request acceptance.
- Recheck original widget authored hashes and launcher state after device tests.
  Do not claim unperformed native checks or device compatibility.

## Primary references

- Android ContentProvider openFile and Binder caller identity documentation.
- AOSP `content` command implementation for streamed read/write behavior.
- Android AppWidgetManager requestPinAppWidget and configuration documentation.
- MCP published stdio, lifecycle, and tools specifications; advertise tested
  supported revisions explicitly.
