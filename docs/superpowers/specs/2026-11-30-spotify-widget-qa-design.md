# Spotify-style widget QA fixture

> Visual direction superseded by `docs/superpowers/specs/2026-12-01-spotify-capsule-design.md`. Earlier QA constraints remain: static content, local assets, fictional metadata, and full device restoration.

## Intent

Create a polished, reusable music-player fixture that exercises local images,
local fonts, gradients, shadows, outlined text, flat agent data, and responsive
HTML rendering on the connected Android widget.

## Goals

- Store one standalone template and its data/assets under `templates/spotify/`.
- Use an original cover illustration and a bundled, licensed font asset.
- Render album art, track and artist, album label, progress, and transport controls.
- Match a dark, energetic streaming-player mood with restrained Spotify-green
  accents, clean hierarchy, and readable content at the 720×360 QA size.
- Back up the device's active `widget.html` and
  `data.json` before temporary installation; restore both and refresh
  after QA. Leave unrelated device assets untouched.

## Non-goals and constraints

- No Spotify login, API, audio playback, or working buttons. Renderer produces a
  static bitmap, so playback controls are illustrative only.
- Do not use Spotify's logo, official cover art, or misleading artist identity.
- Preserve the current app implementation and user edits. Add a QA fixture;
  do not add a new in-app editor mode.
- Keep the template as plain HTML/CSS and data as a flat string map.
- Device: `192.168.101.8:5555`. Validate `RENDER_TEST` at 720×360 and
  the existing home widget when available. Restore device state after capture.

## Approaches

1. **Repo-only example:** safest for the device, but does not validate installed
   WebView asset loading or home-screen rendering.
2. **Reusable fixture plus temporary device QA — selected:** keeps all sample
   files in `templates/spotify/`, installs them only after backup, exercises the real
   renderer, then restores the active layout. This matches the requested QA
   goal while limiting device changes.
3. **Built-in template-picker entry:** convenient for future reuse, but expands
   app behavior and review scope without helping this one QA run enough to
   justify it.

## Visual and data direction

Use a wide card with square cover art on the left and compact playback details
on the right. Give the artwork warm midnight color and dimensional light; use a
near-black card, a thin soft edge, a quiet green progress accent, a custom-font
track title, and small outlined accent text. Include clear previous, play, and
next symbols with enough spacing. Keep all content static and legible at 720×360;
use CSS constraints to avoid clipping on shorter frames.

The fixture's string data supplies title, artist, album, elapsed time, and
duration. Fixed decorative defaults remain safe when optional keys are absent.
QA verifies the local cover/font, feature styling, bitmap output, and restoration.
