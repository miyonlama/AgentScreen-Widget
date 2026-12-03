# Gothic Home Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Apply the approved monochrome Gothic theme to the physical Infinix home screen.

**Architecture:** Reuse Nova Launcher and the three existing Agent Widget instances. Store a reusable local theme under `themes/gothic/`; derive a restorable Nova theme backup from the verified original export. Keep the original archive unchanged and preserve displaced shortcuts on a second page.

**Tech Stack:** Plain HTML/CSS, flat JSON, PNG/JPEG, Node built-in tests, Python standard-library ZIP/SQLite tools, existing Nova icon pack, Android CLI, ADB.

**Spec:** `docs/superpowers/specs/2026-12-01-gothic-home-design.md`

## Global Constraints

- Target only Infinix X6728B at `DEVICE_SERIAL`.
- Keep `widget.html` plain HTML and `data.json` a flat string map.
- Use local assets only. Preserve renderer restrictions and ADB commands.
- Keep current Nova export and widget-file backup unchanged.
- Keep working app shortcuts and preserve displaced content.
- Agenda entries are labeled samples, not a claim of calendar integration.
- Create no new app dependencies or launcher replacement.

## Review Focus

- Launcher restore may allocate fresh widget IDs: rediscover IDs and bind each theme component before writing instance files.
- Wallpaper scaling may hide architectural details: inspect the physical 720 × 1600 screenshot after applying.
- Narrow or short widget bounds may clip text: inspect each actual frame and test alternate viewports.
- Icon replacement may break shortcuts: use resolved installed app components and test dock launches.
- Backup transformation may disturb unrelated content: assert original shortcut records remain and original archive hash stays unchanged.

---

### Task 1: Build the reusable visual theme

**Files:** `themes/gothic/wallpaper.png`, `themes/gothic/agenda/{widget.html,data.json}`, `themes/gothic/{lilies,candles}/{widget.html,data.json,assets/photo.png}`, `themes/gothic/theme.test.mjs`, `themes/gothic/README.md`.

**Interfaces:** Each component supplies `widget.html`, a string-map `data.json`, and optional `assets/`. Use existing renderer and broadcasts.

- [ ] Write tests asserting flat data, local asset references, transparent roots, sample agenda disclosure, and image existence. Run `node --test themes/gothic/theme.test.mjs` and confirm missing fixtures fail.
- [ ] Generate original cathedral, lily, and candle imagery. Create responsive glass agenda and two silver-frame photo layouts.
- [ ] Run theme tests and existing Spotify fixture tests. Inspect renders at actual widget dimensions.

### Task 2: Apply a reversible Nova layout

**Files:** `themes/gothic/build_nova.py`, local backup/output under `C:/Users/YOUR_USER/AppData/Local/Temp/opencode/gothic-home-*`.

**Interfaces:** `build_nova.py ORIGINAL OUTPUT ICON_DIRECTORY` transforms a copy of the verified export, preserving unrelated archive entries and database records.

- [ ] Add an assert-based self-check for preservation of original shortcuts, unchanged input hash, valid widget bounds, and nonoverlapping interactive app cells.
- [ ] Build a 4-column Nova layout: full-width top agenda; middle-left lilies with apps on the right; lower-right candles with apps on the left; four working dock shortcuts. Keep original shortcuts and folders on page two.
- [ ] Import through Nova’s restore UI. Rediscover widget IDs, configure any required placeholders, upload component files to the corresponding independent workspaces, and target REFRESH.
- [ ] Apply cathedral wallpaper to the home screen, preserving the lock screen. Check image crop, labels, spacing, glass contrast, and icon consistency.

### Task 3: Verify and preserve the finished setup

**Files:** `themes/gothic/README.md`, final screenshot and Nova export in a local `gothic-home-after` backup folder.

- [ ] Visually inspect the full home screen on Infinix and fix clipping or poor placement. Verify four dock shortcuts launch the intended installed apps.
- [ ] Check targeted widget refreshes and render diagnostics. Re-run theme and Spotify tests plus `git diff --check`.
- [ ] Export the final Nova setup, pull final widget files, record IDs and restoration steps, and save the final screenshot.
