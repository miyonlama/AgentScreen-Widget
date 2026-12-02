# Independent home-screen widgets

Status: approved by the user on 2026-12-01.

## Intent

Allow Clock, Calendar, and the existing Spotify-style capsule to coexist on the home screen. Each instance must keep its own HTML, flat string data, local assets, dimensions, and render diagnostics. Editing, resizing, or failing to render one instance must not change another.

## Approaches

1. **Recommended: one provider, files scoped by Android widget ID.** Supports arbitrary templates and multiple copies of the same template. Reuses the existing editor and renderer. Requires instance selection and launcher configuration. This is the proposed implementation choice.
2. **Separate providers for Clock, Calendar, and Spotify.** Gives separate launcher entries, but duplicates configuration and does not solve independent copies of arbitrary custom widgets. Rejected for those limits.

## User experience

- Add Agent Widget from the launcher as often as needed. Each addition opens configuration for that instance.
- Choose Clock, Calendar, Spotify demo, or an existing custom layout, then confirm to finish adding that widget. Canceling configuration must not change existing widgets.
- The app lists installed widget IDs with their template labels. Selecting an instance scopes preview, template changes, HTML edits, and fields to that instance.
- Preview uses the selected widget dimensions. A new widget gets a useful preview before the launcher has supplied dimensions.
- Saving or applying fields refreshes only the selected instance. The existing Refresh action remains available.
- Bundle the current Spotify fixture, cover, font, and license so it can be selected without ADB uploads. Label it as a static demo.

## Storage and compatibility

- Keep the existing default workspace at `files/layout/`, including its current agent commands and diagnostics.
- Store independent instance workspaces at `files/widgets/<appWidgetId>/`, with `layout/widget.html`, `layout/data.json`, `layout/assets/`, `last-render.png`, and `last-error.txt`.
- Existing widgets without an instance workspace continue using the legacy default. Opening configuration or saving edits for an existing instance first copies its current layout, data, and assets into its own workspace. No existing files are overwritten during migration.
- New instances always use independent workspaces. Choosing a bundled template initializes its own files and any packaged assets.
- Keep HTML and JSON formats unchanged. Local asset requests resolve only within the selected workspace. Existing request blocking and traversal protection remain in force.
- Persist selection metadata across process death. Preserve instance associations when Android reports restored widget IDs.

## Rendering and agent commands

- Render and update each widget independently at its launcher-reported size. Keep render failures and diagnostics scoped to that instance.
- Handle launcher updates and resize callbacks for their supplied IDs. A failure or timeout for one widget must not replace other widgets with an error view.
- Add an optional integer `appWidgetId` extra to SET, REFRESH, RENDER_TEST, and DUMP. Validate explicitly supplied IDs before writing or rendering.
- SET without an ID continues updating legacy data. REFRESH without an ID refreshes all installed widgets from their respective workspaces. RENDER_TEST and DUMP without an ID retain their legacy paths and behavior.
- Explicitly targeted commands affect only the selected instance. RENDER_TEST stays at 720 by 360 pixels. Document paths and ADB examples for discovering and targeting IDs.

## Scope and validation

This changes storage selection, the provider, renderer asset roots, editor selection, launcher configuration, template packaging, tests, and documentation. It does not add Spotify authentication, playback, live calendar integration, or a new clock scheduling service. Existing template behavior remains unchanged.

Verify workspace isolation, migration including assets, invalid ID rejection, targeted writes, template initialization, and independent error handling. Run existing fixture and Android unit tests and build the APK. On Infinix, back up current widget files before testing Clock, Calendar, and Spotify demo together. Verify editing and resizing one leaves the others unchanged. Preserve existing launcher content and leave the requested widgets installed after successful validation.

## Infinix validation (2026-12-01)

- Device: Infinix X6728B at `DEVICE_SERIAL`; launcher: Nova Launcher.
- Installed widgets: ID `41` Clock, ID `43` Calendar, ID `44` Spotify demo.
- Home screenshot: `C:\Users\YOUR_USER\AppData\Local\Temp\opencode\infinix-multi-backup\home-final.png`.
- Before-QA backup: `C:\Users\YOUR_USER\AppData\Local\Temp\opencode\infinix-multi-backup`; pre-edit data backup: `C:\Users\YOUR_USER\AppData\Local\Temp\opencode\infinix-multi-qa-before`.
- Targeted `SET`, `REFRESH`, and `DUMP` succeeded. GUI preview changed correctly across IDs `41`, `43`, and `44`; selection persisted after relaunch.
- Blank render on ID `41` showed `Blank render`; ID `43` retained identical `last-render.png`, and ID `44` remained visible. Clock HTML was restored and its error file cleared.
- Resized Clock independently; Calendar and Spotify stayed unchanged. All three remained visible together.
