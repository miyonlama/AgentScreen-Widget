# Compact music-player capsule design

## Intent

Replace the oversized player fixture with the compact now-playing capsule shown in the user's reference. Keep the fixture useful for renderer QA.

## Goals

- Match the reference composition: rounded dark capsule, small cover at left, compact title and artist, small upper-right badge, time labels, thin progress bar, and five centered dots.
- Use a warm blurred amber/red glow behind the content, restrained contrast, and no large transport controls.
- Keep responsive rendering legible in the 720×360 test frame and the actual 598×149 home-widget capture from this QA run.
- Keep one standalone HTML/CSS file and a flat string-map data file. Preserve local-only cover/font assets and test script.

## Non-goals and constraints

- No sign-in, API, playback, active controls, or remote requests.
- No Spotify branding, official cover art, or real-person metadata. Use fictional copy and original local artwork.
- No editor, app-renderer, or data-schema redesign.
- Preserve device backup and restoration requirements for QA.

## Approaches

1. **Compact capsule matching the supplied reference — selected.** Rebuild the fixture around its compact cover-and-metadata composition. This addresses the mismatch directly while preserving existing QA constraints.
2. **Restyle the current full player.** Keep the large cover and transport controls, but change its colors and corners. Rejected because it keeps the structure the reference replaces.

## Visual and data direction

Use a wide, deeply rounded near-black card with soft warm color blooming behind the center. Place a small square cover on the left. Give the title two compact lines, artist one muted line, and a small pill badge at upper right. Along the bottom, show elapsed and remaining labels around a thin progress line. Center five small dots below it. The dots and badge remain static decoration.

Keep data flat and string-valued: title, artist, badge, elapsed, remaining, and progress. Clamp progress to 0–100 as today. Provide safe text defaults. Keep original cover art and local font; remove visual treatments that support the rejected large player.

## Acceptance

- The fixture visually follows the supplied reference at both target sizes.
- Missing or hostile text stays safe; invalid progress remains bounded.
- Existing local asset, unit, build, and device restoration checks pass.
