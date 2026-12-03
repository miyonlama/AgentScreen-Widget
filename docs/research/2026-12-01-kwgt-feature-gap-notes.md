# KWGT feature-gap notes

Recorded December 1, 2026. Agent Widget baseline: local commit `cbc71b9`.

## Purpose and evidence

The user supplied KWGT screenshots as a reference and requested notes on missing features. This is a comparison, not an approved implementation plan, a request to copy KWGT, or a commitment to add every feature.

Evidence: the supplied formula-editor, item-tree, Globals, Flows, Touch, Text, FX, and Layer screenshots; the current app source; and official Kustom documentation listed below. Screenshot observations are labeled [S]. Code references are [C1]–[C7]; official references are [K1]–[K11]. A menu entry establishes that a feature is exposed, not that it works with every Android version, player, permission, or provider.

The central difference is data, interaction, and authoring support. Agent Widget already renders many comparable static visual effects through HTML/CSS. It publishes a bitmap rather than a persistent interactive web page. [C1–C3]

## Current baseline

- Independent widget workspaces, templates, raw HTML editing, editable string fields, previews, and targeted agent updates already exist. [C1, C2, C5]
- The preview renders on load, template selection, Save, Apply, and Refresh. It is not a continuously updating element editor while typing. [C1]
- Local images and fonts, responsive layout, gradients, transparency, rounded corners, borders, shadows, outlines, and image filters are already documented capabilities. [C3, C4, C7]
- The published RemoteViews contains an image; publish() sets its bitmap without adding click actions. The temporary WebView executes JavaScript during rendering and is then closed. [C2, C3, C6]
- updatePeriodMillis is zero. Refreshes come from widget lifecycle/size events, boot, saves, or agent commands; no autonomous clock/data scheduling service is present. The Clock template displays supplied strings rather than maintaining its own ticking clock. [C1, C2, C7]

## Live data and update gaps

The screenshots expose the following data families, also listed in Kustom's function reference. These are missing built-in providers in Agent Widget; an agent supplying a field is not the same as the app acquiring and updating that data itself. [S, K1, C2, C5]

| KWGT capability | Agent Widget today | Gap to record |
| --- | --- | --- |
| Music info and queue: title, artist, artwork, playback state, position, next tracks | Spotify is a static demo with supplied fields | Real media-session data, artwork, queue handling, and event-driven updates. Kustom documents notification access and player compatibility requirements. [K8] |
| Calendar event titles, times, and multiple events | Calendar template and Gothic agenda use supplied/sample content | Calendar integration, selection, event queries, and updates. The Gothic agenda must remain labeled sample content under the existing scope. |
| Battery, system info, next alarm, network status, traffic, CPU/memory/storage | Arbitrary strings can be displayed | Native collection, normalization, refresh triggers, and availability handling for each source. |
| Location, current weather, forecasts, air quality, astronomy | No built-in provider | Location/manual-place settings, providers, caching, update policy, and astronomy helpers. These categories have different permission and network needs. [K7] |
| Notifications and unread counters | No notification listener or counter provider | Access setup, source selection, and filtering; do not assume universal unread-count support. |
| Fitness/activity, steps, calories | No fitness integration | Provider integration and availability checks; a menu label alone does not establish current provider compatibility. |
| Date/time, relative time, date parsing, timezones | Supplied strings; custom JavaScript can calculate values when rendered | Convenient built-in bindings and refresh scheduling. Formatting is not inherently beyond the renderer. |

Kustom documents data-dependent redraws and battery-aware update modes. Its Battery Usage page describes minute/data-change updates by default and an optional Fast mode. The KWGT FAQ still says per-second updates are disabled. Record that documentation discrepancy rather than treating either statement as a universal behavior guarantee. Do not equate KWGT updates with KLWP's animation runtime. [K5, K6]

## Formulas, reusable settings, and automation

| Reference feature | Current equivalent | Missing part |
| --- | --- | --- |
| Formula editor with evaluated preview, basic error feedback, examples, and favorites | Raw HTML editor plus whole-widget render preview | Guided expression editing and discovery. The screenshot's $mi(title)$ is a Kustom media binding; it is not an expression our app understands. [S, K1] |
| If/else, loops, local variables, math, text/regex conversion, date parsing | Ordinary JavaScript executes during rendering | Built-in helpers and approachable controls, not the underlying ability to compute. JavaScript variables here do not establish durable widget state. [S, C3, C6] |
| BBCode/text formatting shortcuts | HTML and CSS | Editor convenience and safe authoring controls, not basic styled-text rendering. [S] |
| Globals for text, numbers, colors, toggles, lists, images, fonts | A flat string map can feed multiple elements if the template binds them | Typed controls, property linking, defaults, and discoverability. Kustom globals are scoped to the preset/component context; do not assume automatic synchronization across separate widgets. [K2, C1, C5] |
| Global history | Current field values on disk | Historical values with index/time lookup. This differs from editor undo or preset revision history. [K2] |
| Bitmap palette, color editor, color maker | CSS colors and filters; custom JavaScript can calculate colors | Ready-made image palette extraction and visual color tools. [S] |
| Timer utilities, changing image/text selections | An external agent can change fields and request a render | Persistent scheduling, autonomous state changes, and update controls. A timer in a short-lived render is not an ongoing home-screen timer. [S, C3] |
| Flows with triggers and multiple actions | SET/REFRESH and external scripts | An in-app trigger/action workflow, formula-change triggers, schedules, intermediate values, and visible failure state. Kustom documents manual, scheduled, and formula-based triggers. [K3] |

The Flows tab is empty in the supplied preset. That shows the editor exposes Flows; it does not mean this particular widget uses an automation. [S]

## Touch and action gaps

The screenshots offer app, shortcut, and activity launches; music controls; global toggles; links; flow triggers; volume changes; and blocking touch. None of these is currently wired into Agent Widget's published bitmap. [S, C2]

- Separate actionable regions are missing. An HTML button or onclick handler alone would only draw a control in the resulting image. [C2, C3]
- Music transport and volume actions need actual native behavior; decorative play icons do not provide it. [C2, K8]
- Global switches and flow triggers need state changes followed by a new render. [S, C2]
- Nova dock shortcuts are launcher-owned actions, not evidence that the widget supports taps. [C7]

## Visual editor and reuse gaps

| Visible/reference capability | What already exists | What is missing |
| --- | --- | --- |
| Item hierarchy, nested groups, item selection outlines, reordering | HTML DOM nesting and CSS positioning | Visual item selection, tree controls, and direct manipulation. [S] |
| Text/Paint/FX/Position/Touch property panels | CSS typography, shadows, transforms, colors, opacity, filters | On-device property inspectors, sliders, numeric controls, and property-to-data/formula linking. [S] |
| Group scale, opacity, visibility, rotation, positioning | CSS transforms, opacity, layout, and conditional rendering in custom code | Discoverable grouped controls. Kustom distinguishes overlapping groups and automatically stacked groups. [S, K4] |
| Font, image, and icon selection | Local images/fonts and template-owned assets | Browsers/pickers and reusable icon-pack selection. Exact SVG, mask, shader, and filter parity was not tested. [S, C4] |
| Reusable Komponents | Templates and copied local assets | Packaged subcomponents with exposed settings and reuse across presets. [K4] |
| Preset loading/import and exportable groups | Bundled templates; manual copying/backups | A user-facing preset/package import/export workflow. Kustom documents importing .kwgt packages and exporting reusable Komponents. [K4, K6] |
| Save/history toolbar | Save/Apply, staged configuration, atomic file writes | A dedicated revision-history workflow. The screenshot contains a history-shaped icon, but its precise undo/restore semantics were not tested. [S, C1] |

Shadows, blur-like image effects, typography, rounded shapes, layers, and transparency should not automatically be labeled missing rendering features. The strongest demonstrated gap is convenient editing; exact effect parity requires targeted tests. [C3, C4, C7]

## Integration and separate product scope

- Web Get: Kustom documents HTTP retrieval with RSS, text, XML, JSON, regex, and HTML parsing. Agent Widget intentionally blocks remote requests; externally prepared data can already arrive through fields/files. Keep the renderer's remote/file/content restrictions intact. Any future data acquisition would be a separate scope decision. [K9, C3–C5]
- Broadcasts/Tasker: external string updates are partly covered by our exported SET broadcast. Kustom has its own named broadcast-variable interface. Missing parts are compatibility, convenience, and a user-facing integration workflow, not the complete absence of external control. No Tasker integration was tested. [K10, C2, C5]
- Shell commands: the screenshot lists a shell function. Our agent running ADB commands is not an on-device template shell bridge. Record this as a different trust/privilege boundary, not an automatic requirement. [S, C3, C5]
- KLWP is the live-wallpaper product. Whole-screen animation, wallpaper gestures, and continuous rendering are separate from the current widget runtime. Applying a static Home wallpaper through Nova does not implement KLWP-like behavior. [K5, K6, C7]
- KLCK is the lock-screen product. Its FAQ describes an overlay over the system lock screen, not a secure lock-screen replacement. This remains separate from the widget project and the approved theme. [K11]

## Boundaries retained from the user's request

These are reference notes only. No feature is approved or prioritized for implementation by this comparison. Preserve plain HTML/CSS, the flat string-map data.json contract, local-only assets, independent widget instances, and existing launcher/widget backups. Keep sample agenda content visibly labeled. No phone changes, runtime changes, dependencies, commits, merges, or pushes are part of this notes task.

Verification for this note is source inspection and documentation comparison. No new device session, Kustom hands-on test, Android build, or runtime regression suite was needed or run.

## Current source references

- [C1] [GuiActivity.kt](../../app/src/main/kotlin/dev/miyonlama/agentwidget/GuiActivity.kt): EditorScreen(), renderPreview(), Templates/Edit/Fields, staging and save actions.
- [C2] [AgentWidgetProvider.kt](../../app/src/main/kotlin/dev/miyonlama/agentwidget/AgentWidgetProvider.kt): SET/REFRESH dispatch, lifecycle refreshes, publish(). Also [BootReceiver.kt](../../app/src/main/kotlin/dev/miyonlama/agentwidget/BootReceiver.kt).
- [C3] [WidgetRenderer.kt](../../app/src/main/kotlin/dev/miyonlama/agentwidget/WidgetRenderer.kt): short-lived shooter, data injection, CSP, and request interception.
- [C4] [WidgetAssetResolver.kt](../../app/src/main/kotlin/dev/miyonlama/agentwidget/WidgetAssetResolver.kt): supported local file types and request restrictions.
- [C5] [AgentActions.kt](../../app/src/main/kotlin/dev/miyonlama/agentwidget/AgentActions.kt), [AgentData.kt](../../app/src/main/kotlin/dev/miyonlama/agentwidget/AgentData.kt), [WidgetInstances.kt](../../app/src/main/kotlin/dev/miyonlama/agentwidget/WidgetInstances.kt), and [AndroidManifest.xml](../../app/src/main/AndroidManifest.xml).
- [C6] [WebShooter.kt](../../app/src/main/kotlin/dev/gonodono/webwidgets/shooter/WebShooter.kt): JavaScript-enabled temporary WebView and bitmap capture.
- [C7] [README.md](../../README.md), [PRODUCT.md](../../PRODUCT.md), [widget_info.xml](../../app/src/main/res/xml/widget_info.xml), and bundled [Clock](../../app/src/main/assets/templates/clock/widget.html)/[Calendar](../../app/src/main/assets/templates/calendar/widget.html) templates.

## Official Kustom sources

Accessed December 1, 2026. Documentation may cover multiple Kustom products or retain older behavior; it is not a compatibility test of the user's installed version.

- [K1] Functions: `https://docs.kustom.rocks/docs/reference/functions/`
- [K2] Global Variables, types, persistence, and history: `https://docs.kustom.rocks/docs/reference/globals/`
- [K3] Flows: `https://docs.kustom.rocks/docs/reference/flows/`
- [K4] Groups explained (Overlap, Stack, Komponent): `https://docs.kustom.rocks/docs/general_information/groups_explained/`
- [K5] Battery Usage: `https://docs.kustom.rocks/docs/general_information/battery_usage/`
- [K6] KWGT FAQ: `https://docs.kustom.rocks/docs/faq/faq_kwgt/`
- [K7] Permissions Explained: `https://docs.kustom.rocks/docs/general_information/permissions_erxplained/`
- [K8] Music controls and formula troubleshooting: `https://docs.kustom.rocks/docs/common_issues/music_player/`
- [K9] WG - web get: `https://docs.kustom.rocks/docs/reference/functions/wg/`
- [K10] Send variables to Kustom via Broadcast: `https://docs.kustom.rocks/docs/developers/send_variables_broadcast/`
- [K11] KLCK FAQ: `https://docs.kustom.rocks/docs/faq/faq_klck/`
