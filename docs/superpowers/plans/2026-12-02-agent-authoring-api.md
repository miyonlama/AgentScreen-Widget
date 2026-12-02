# Agent Authoring API Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** Author and change independent widgets using only a release APK, public companion, and documented ADB API.

**Architecture:** An authenticated ContentProvider accepts streamed, bounded JSON requests and returns replay-safe JSON results. The app validates, previews, and installs authored bundles; a Python CLI and MCP stdio adapter share that interface. Existing renderer, native action authority, editor, and launcher configuration remain authoritative.

**Tech Stack:** Kotlin/Android SDK 26+, existing coroutines/JSON dependencies, Python 3 standard library, ADB `content` IPC. No new dependency or persistent service.

**Spec:** `docs/superpowers/specs/2026-12-02-agent-authoring-api-design.md`

## Global Constraints

- Protocol version `1`; authority `dev.miyonlama.agentwidget.agent`.
- 1 MiB HTML, 1 MiB data, 128 assets, 8 MiB per asset, 16 MiB total decoded content, 32 MiB request.
- Preview sides 64–2048 px, at most 4,194,304 pixels; flat string-map JSON.
- Requests expire after 30 minutes; cap outstanding IDs and never replay an uncertain mutation.
- Preserve widgets 46–49, Gothic home, existing workspaces/evidence, branch, and `.superpowers/`.
- Require an expected content revision for apply; report success only after native publication.
- No root, `run-as`, chmod, private-path requirement, LAN/cloud service, dependency, push, merge, or home replacement.
- Use the existing isolated `transparent-canvas` worktree and Native execution.
- Identify Infinix X6728B by hardware serial `DEVICE_SERIAL`; explicitly target its current ADB transport.

## Review Focus

1. Process death between workspace renames: recover one complete authored version without disturbing another instance.
2. A human edit, resize, or player switch during preview: fail stale apply without overwriting newer state or installing stale tap authority.
3. A lost ADB response after publication: do not repeat a mutation or report success from broadcast acceptance.
4. A malicious ordinary app or bundle path: reject unauthorized IPC and traversal without weakening normal widget lifecycle delivery.
5. Pin confirmation/configuration differences: report only genuinely installed IDs and never overwrite an older instance.

## File Map

- `AgentBundle.kt`: bounded wire bundle, exact content revisions, staging, safe directory transaction/recovery; JVM-testable.
- `AgentApi.kt`: operation validation, capabilities/list/export/preview/apply dispatch, structured results.
- `AgentApiProvider.kt`: shell-authenticated request/response file streaming, lifecycle, replay guards.
- `AgentPins.kt`: staged pin request/status, foreground request, private completion receiver.
- Existing `WidgetPublisher.kt`: reuse native publication for a preflight-rendered result.
- Existing `WidgetInstances.kt`: recover transactions before managed reads.
- Existing `GuiActivity.kt`: dispatch the explicit foreground pin request.
- Existing manifest: provider, private pin receiver, legacy receiver permission.
- `tools/widgetctl.py`: public dependency-free CLI and MCP adapter.
- Matching JVM/Python tests and `docs/agent-api.md`: protocol, usage, troubleshooting, limits.

### Task 1: Validated bundles and recoverable installation

**Files:** Create `app/src/main/kotlin/dev/miyonlama/agentwidget/AgentBundle.kt`; create `app/src/test/kotlin/dev/miyonlama/agentwidget/AgentBundleTest.kt`; modify `WidgetInstances.kt`.

**Interfaces:** `AgentBundle.fromJson(JSONObject)`, `AgentBundle.read(File)`, `toJson()`, `revision(): String`, `write(File)`; `AgentWorkspace.install(root: File, staged: File, publish: () -> Unit)` and `recover(root: File)`. All user-facing validation failures carry stable error codes.

- [x] Write tests for exact HTML/data/font-byte round trips, asset ordering-independent revisions, exclusion of diagnostics, non-string JSON, malformed base64, traversal/backslash/symlinks, size limits, and stale expected revision checks.
- [x] Run `:app:testDebugUnitTest --tests '*AgentBundleTest'`; confirm missing implementation failure.
- [x] Implement bounded parsing, SHA-256 length-framed hashing, safe staging, and journaled sibling-directory swap. Preserve unknown existing instance-root files; never copy the entire shared legacy root.
- [x] Add swap tests asserting publish failure restores exact old files, interrupted uncommitted transaction recovers old state, committed cleanup keeps new state, and sibling widget remains unchanged.
- [x] Run focused tests; integrate recovery before `WidgetInstances.readRoot/ensure`; rerun instance/editor tests.
- [x] Commit this independently tested change.

### Task 2: App-owned discovery, export, preview, and apply

**Files:** Create `AgentApi.kt`, `AgentApiProvider.kt` and focused tests; modify `WidgetPublisher.kt` and manifest.

**Interfaces:** `AgentApi.execute(request: JSONObject): JSONObject`; streamed `/v1/requests/<uuid>` writes and `/v1/responses/<uuid>` reads; `WidgetPublisher.publishPrepared(context, widgetId, revision, outcome, isCurrent): Boolean` reuses the exact native authority path.

- [x] Write failing tests for strict protocol/parameter validation, mandatory revision, cached results, started-without-result behavior, request bounds, and expiry.
- [x] Implement provider permission plus Binder shell-UID verification, bounded pipe upload, durable started/result files, explicit cleanup, and finite request retention.
- [x] Implement `capabilities`, `list`, `export`, and isolated `preview`, preserving exact authored data text and excluding native authority.
- [x] Implement `apply`: staged preflight; main-thread revision/installed/frame/source checks; invalidate old render; journaled install; publish prepared result; rollback and explicit recovery reporting.
- [x] Guard legacy receiver with `android.permission.DUMP`; preserve same-app/system delivery.
- [x] Run JVM tests and debug build. Exercise binary request/response and permission behavior on a disposable device fixture before trusting the transport.
- [x] Commit after operation and transport checks pass.

### Task 3: Companion CLI and MCP

**Files:** Create `tools/widgetctl.py` and `tools/test_widgetctl.py`.

**Interfaces:** CLI commands `capabilities`, `list`, `export`, `preview`, `apply`, `pin`, `pin-status`, `result`, `mcp`; use only the public authority and explicit ADB serial. Shared transport/operation functions back all MCP tools.

- [x] Write failing unittest cases for device ambiguity/offline devices, binary stdin/stdout, shell-free arguments, missing/invalid local files, export overwrite refusal, and structured app errors.
- [x] Implement subprocess transfer with bounded time/output, UUID receipts, lost-result retention, and best-effort cleanup only after a verified response.
- [x] Implement local bundle load/export, exact byte handling, and useful JSON output. Require `--if-revision` for apply.
- [x] Add failing MCP tests for initialize negotiation, notification silence, ping, tools/list, tools/call, preview image results, invalid requests, and stdout purity.
- [x] Implement MCP stdio with declared tested protocol revisions and no extra dependencies.
- [x] Run `python -m unittest discover -s tools -p test_widgetctl.py -v`; commit after pass.

### Task 4: Launcher-mediated addition

**Files:** Create `AgentPins.kt` and tests; modify `AgentApi.kt`, `GuiActivity.kt`, manifest, and companion pin dispatch.

**Interfaces:** API `pin` returns `requestId` and an explicit public app launch action; `pin_status` returns pending/installed/failed/expired/unsupported. Foreground dispatch invokes requestPinAppWidget; private one-shot completion handles the new ID.

- [x] Write failing tests for token/path validation, TTL, unsupported host, duplicate callback, old/foreign widget ID, and pending versus installed status.
- [x] Implement bounded pending bundle storage, foreground launch, explicit mutable one-shot callback, and installation only into a verified newly created widget ID.
- [x] Keep ordinary manual configuration and existing notification consent unchanged.
- [x] Exercise real launcher request/confirmation/cancellation with a disposable design; inspect actual files/status before declaring installation.
- [x] Run JVM/companion checks and commit.

### Task 5: Public contract and APK-only acceptance

**Files:** Create `docs/agent-api.md`, release acceptance fixture/script, and `docs/research/2026-12-02-agent-api-verification.md`; update README/PRODUCT/CI as needed for the shipped interface.

- [x] Document supported artifacts, commands, schemas, error codes, revisions, connection setup, pin states, limits, and recovery without referring users to source or private paths.
- [x] Run full JVM/Node/Nova and existing native media regressions; build debug and non-debuggable release variants.
- [x] Preserve current authored hashes and launcher state before installation/testing; use explicit verified Infinix transport.
- [x] Copy only release APK, companion, authoring guide, and novel fixture to an isolated acceptance directory; use no repository/imported project internals during the acceptance run.
- [x] Verify discover/export/preview/apply/data+asset update/stale conflict/invalid render/export recovery through the shipped companion.
- [x] Verify ordinary app rejection and normal system/widget lifecycle. Remove only newly created QA state; preserve 46–49 and all baseline hashes.
- [x] Obtain one independent whole-feature review, fix grounded consequential findings, rerun affected checks, and record honest limitations.
- [x] Commit final docs and deliver locally; no push, merge, or worktree removal.
