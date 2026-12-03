# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users and purpose

AgentScreen Widget helps people choose a ready-made widget layout, make simple edits, and add it to their Android home screen. The user selected a template-first app experience. Its public ADB API, standalone CLI, and MCP adapter also let agents create and change independent widgets without app source or rebuilding, using HTML, flat string-map JSON, and local assets. Advanced human editing remains available. The separately approved Gothic theme styles the user’s existing Nova Launcher.

## Operating context

The current theme targets the Infinix X6728B at 720 × 1600. Nova owns wallpaper, shortcuts, folders, and placement. Agent Widget owns the rendered widget content.

## Capabilities and constraints

Widget instances use independent local files and assets. The renderer produces static bitmaps and blocks remote, file, and content requests. The agenda is a labeled editable sample, not a live calendar. Preserve the user’s restorable launcher and widget backups before applying a theme.

The optional Live media preset follows the active Android media session. It updates artwork, metadata, playback state, and supported native controls from media events. HTML authors position the measured action rectangles; the runtime validates geometry and stale action authority. Only the exact string `"true"` at `agent.media.enabled` enables the source. Runtime media values never overwrite authored data, and media events preserve unsaved editor drafts.

Notification access requires the user’s action in Android settings. URI-only artwork uses a local placeholder. The first tested combination is Infinix X6728B, Android 15, and Nova 8.8.8; other hosts and older Android versions require separate verification. No player pinning, seeking, continuous progress, volume, queues, remote artwork fetching, or permanent foreground service is included. Spotify demo remains a static example.

## Brand commitments

For the Android app interface, the user selected B, Everyday library: a compact two-column gallery, pale sage surfaces, clear previews, and familiar Android navigation. First-use guidance belongs in choosing and adding a widget. This applies to the app shell, separately from the Gothic theme and authored widget designs.

For `themes/gothic/`, the user approved a monochrome cathedral wallpaper, smoky agenda, ornate silver lily and candle frames, silver icons, and a dark dock based on their supplied home-screen reference.
