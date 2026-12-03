# AgentScreen Widget app interface: Everyday library

Status: Figma design reviewed and approved by the user on 2026-12-03. The user selected visual direction B and authorized native inline implementation. The repaired debug app is installed on the Infinix; the native verification report records checked flows and remaining limits: `docs/superpowers/plans/2026-12-03-app-interface-verification.md`.

Builder check: an independent read-only Android engineering review of this specification and the existing editor, storage, media, and pinning integration reported "nothing important left". No unresolved planning questions remain from that review.

## Intent and confirmed decisions

Revamp the Android application's own interface. Help a person choose a ready-made layout, make simple edits, and add an independent widget to their home screen. Preserve the widget renderer, authored designs, installed instances, and public agent workflow.

The user prioritized people choosing a ready-made widget and selected B, Everyday library, from three interactive browser studies on 2026-12-02. B uses a compact two-column catalog, pale sage surfaces, clear previews, and familiar Android navigation. Onboarding belongs inside the first-add task.

The browser study is a visual and interaction reference. Its simulated permissions and launcher results must become real Android state checks. Its template-ID deduplication must not be copied: several independent instances of the same template are supported.

## Approaches considered

| Direction | Experience and trade-off | Decision |
| --- | --- | --- |
| A: Focused showcase | One large preview leads; comparison takes more scrolling. | Not selected. |
| B: Everyday library | A compact catalog is easy to scan; less visually unusual. | Selected by the user. |
| C: Guided collection | Descriptive rows and inline guidance; fewer choices visible at once. | Not selected. |

Develop B as an editable Figma design first. The browser study establishes the direction; the user must review the detailed Figma screens and flow before native implementation is planned or app code is changed. After approval, implement the design in the existing Jetpack Compose and Material 3 app.

## Figma design and review

The Figma design covers Browse, widget details and simple editing, My widgets, Settings, and the first-add onboarding flow. It includes empty, pending, error, permission, and launcher-handoff states, reusable components, and a clickable prototype. Advanced editing remains discoverable. The user must review and approve the Figma design before the native implementation plan.

Review file: [AgentScreen — Everyday Library](https://www.figma.com/design/HZw6m9TYZumI9M8NN9y2W5/AgentScreen-%E2%80%94-Everyday-Library?node-id=1-76). Imported and checked on 2026-12-02: 36 phone screens across light and dark appearances, one expanded-window composition, 15 native editable components, and 209 valid prototype links across eight flow entry points.

Present-mode checks covered first-add, simple-edit navigation, the optional-media grant and skip branches, detail scrolling, advanced editing, and dark navigation.

Motion was added on 2026-12-03 as a Figma-only review layer: Smart Animate carries the widget preview from gallery into details and between filters, slide-in/out shows bottom sheets, Push shows drill-down and Back, bottom-navigation tab changes are instant, and remaining transitions dissolve. All 209 links were verified; durations stay at or below 0.32s. Figma Present cannot read Android's reduced-motion setting, so that behavior belongs to the native implementation contract, not this prototype. Launcher placement and Android permission screens are illustrative. Text fields use fixed prototype samples; the editable Figma layers are the design deliverable. No native source or device state changed. Private import receipts and visual evidence remain under `.superpowers/brainstorm/368-1796223340/figma/`.

## Product boundaries

- Keep the application ID, provider authority, component identities, protocol, CLI/MCP behavior, permission checks, and per-instance files compatible.
- Preserve widget HTML, assets, native media controls, existing instances, launcher placement, and the Gothic home-screen theme.
- Retain HTML editing, generic data fields, custom agent-authored layouts, refresh, media recovery, and measured tap-region diagnostics.
- Use the existing dependencies and Android APIs. No accounts, analytics, network catalog, visual widget builder, new live data source, or permanent service is needed.
- Connect the new UI to the existing renderer, pin store, and publication path. Do not build parallel implementations of them.

## Catalog truth and basic controls

The presets are not equally live. Describe current behavior rather than imply new integrations:

| Preset | Basic controls | Required explanation |
| --- | --- | --- |
| Clock | Name; existing time text, date text, and caption fields. | Editable clock layout. Stored time does not currently advance as a live clock. |
| Calendar | Name; existing month/progress/dot-count fields with friendly labels. | Editable month-progress sample, without calendar sync or automatic rollover. |
| Live media | Name; current media status and access/recovery action. | Android's active media session and supported controls after optional notification access. Runtime metadata is read-only. |
| Prayer | Name; existing schedule/countdown text fields. | Manual/sample schedule and countdown text, without location calculation or an automatic countdown source. |
| Spotify demo | Name; existing demonstration title, artist, and progress fields. | Static example, without a Spotify connection or playback control. |

Keep internal template names and directory mappings compatible. Use short visible tags such as Manual values, Editable sample, Optional media access, and Static demo. Label illustrative gallery data. Friendly controls update supported keys in the existing flat string map, preserving unrelated keys, assets, and HTML.

Recognize a bundled layout from its authored HTML, not its editable display name. Modified or unknown layouts retain the generic fields and HTML editor. Do not guess a template and replace custom content.

## Navigation and entry modes

Use Browse, My widgets, and Settings as the three primary destinations. Use a native bottom navigation bar on compact phones and an appropriate rail on expanded windows. Details and advanced editing are subordinate screens with normal Android Back behavior.

| Entry | Destination and rules |
| --- | --- |
| Normal launch, no installed widgets | Browse with first-widget copy and a small dismissible help opportunity. No blocking introduction. |
| Normal launch, installed widgets | My widgets. Retain a valid last-selected ID for later editing rather than opening a raw editor immediately. |
| Browse item | A new draft for that template. Opening it changes no installed content. |
| My widgets item | Details for that exact installed ID, authored bundle, and loaded revision. |
| Launcher configuration/reconfiguration | Details scoped to the launcher-supplied ID and staged files. Keep RESULT_CANCELED until successful confirmation. Onboarding never intercepts this entry. |
| Media setup action | Media access/recovery for the valid requested ID. Preserve the existing invalid-ID fallback. |
| Agent pin action | The existing foreground AgentPins bridge, without a detour through onboarding or Browse. |

App bars use AgentScreen. Android's visible app name may use AgentScreen Widget; keep package/component identities unchanged and update help text consistently.

## Browse

Match B's first viewport: app bar, short first-widget heading, one supporting sentence, All/Everyday/Media filter chips, two-column preview grid, and persistent navigation. Preserve the demonstrated display order: Clock, Calendar, Live media, Prayer, Spotify demo.

Render real template thumbnails with clearly illustrative data in isolated cache storage. Gallery rendering must not publish, request media access, subscribe every tile to playback, or mutate a workspace. Bound the cache and render queue. A failed tile gets a retry state without blocking the collection. Retain filter state when returning from details.

Five presets need neither search nor an introductory carousel. Keep the first action choosing a layout.

## Details and editing

Keep a substantial preview above friendly controls. A new draft uses Add to home screen; an existing instance uses Save changes; launcher configuration uses its appropriate Add/Save completion action. Show rendering/saving state and prevent duplicate submissions.

Names use existing name.txt metadata and bundle limits. Preserve Unicode and unedited existing values; do not silently shorten content to fit controls. Keep a single draft shared by basic controls and advanced HTML/data editing. Advanced tools also retain media tap-region diagnostics. Replacing an existing layout with another template needs explicit confirmation.

Changes stay staged until an explicit successful save or add. Switching templates or leaving a dirty draft requires a clear discard decision. Preserve the draft through Android settings and rotation, with the selected instance and entry mode. Do not put large HTML/assets into an oversized saved-state Bundle. Missing or stale restored draft references must fail visibly rather than publish or overwrite something else.

Media events may update preview state but never reload saved authored files over unsaved edits. Runtime media values remain read-only and outside stored data. Preview images do not gain live widget action authority.

## My widgets and Settings

Enumerate installed IDs through AppWidgetManager. Show preview cards and friendly names, using IDs as secondary information where needed. Include custom and agent-created layouts; distinguish identically named instances. Another copy of a template creates a fresh instance, never a template/name/hash-based replacement.

The empty collection explains what belongs here and offers Browse widgets. Unreadable or broken instances remain discoverable with recovery/repair access. Resume and external changes refresh discovery without silently replacing a dirty draft. Removal stays launcher-owned; provide truthful home-screen removal guidance rather than a misleading in-app unpin button.

Settings initially contains getting-started guidance, media access/recovery, agent setup, and About/licenses. Agent setup explains authorized ADB and the existing CLI/MCP workflow. It does not add an account connection or network service. Help is concise, contextual, dismissible, and replayable.

## First-add onboarding and launcher handoff

1. Open directly into Browse for a first-time user.
2. Let the person choose a preset and immediately inspect a real sample preview.
3. Offer optional edits and explain manual/sample behavior at the relevant fields.
4. Validate and stage the candidate with existing AgentPins.stage. Request pinning in the foreground using AgentPins.request and its existing callback/store.
5. Explain that the launcher asks for confirmation. Retain the scoped request ID and show Waiting for launcher while pending.
6. After a verified installed status and fresh widget ID, show that instance in My widgets. This proves creation, not launcher drawing completion.

A dismissed launcher may supply no cancellation signal. Reconcile the saved request and installed IDs on return. If still pending, say the addition is unconfirmed: do not fabricate cancellation/success or resubmit automatically. Preserve pending request identity across recreation/process interruption and offer a status check. A fresh attempt requires an explicit decision with an explanation that an uncertain earlier attempt might still complete.

If pinning is unsupported, offer launcher widget-picker instructions and a way back to the draft. Do not change the default launcher. Local hint dismissal must never gate browsing, installed instances, launcher configuration, or agent actions.

## Optional live media access

Present existing states clearly: playing, paused, reconnecting, permission required, nothing playing, and unavailable. Keep recovery available from selected live-widget details and Settings.

Explain broad notification access before opening real Android settings. Only the person grants it there. Allow declining and continuing with static layouts, or adding live media in its honest permission-required state. Check actual access on resume; a button press is not a grant. Preserve draft edits through the settings round trip, and keep media actions and request blocking unchanged.

## Saving, concurrency, and recovery

Keep one draft/controller path for basic and advanced editing. The activity owns Android entry/lifecycle handling; screen composables do not own publication or persistent pin identity. Use small component boundaries without introducing a framework.

For installed instances, retain the loaded content revision and reuse the existing in-process, revision-checked transactional publication path, including rollback/recovery and bounded staging. Do not call the public provider to circumvent shell-UID checks. A conflict retains the draft and requires reloading the changed source before another save; never silently overwrite an agent's newer bundle.

Launcher configuration retains scoped staging and Android result semantics. Only successful confirmation commits the target. Canceling or failing must not change another instance. Publication/recovery failure keeps repair access and a truthful status.

Preserve selected-ID guards, stale-preview suppression, artwork-lease cleanup, listener lifecycle, and saved-file-change detection. Never display a completed render for an instance the person has already left.

## Native visual and accessibility contract

Light appearance follows B: sage primary (#32644c), pale green background (#f6f9f5), white cards, muted green text, restrained rounded surfaces, and Material 3 controls/navigation. Use native Material type roles and Roboto, not browser CSS pixel sizes.

Follow system light/dark appearance with a paired sage dark scheme. Honor font scaling, right-to-left layout, system/keyboard insets, screen readers, and reduced motion. Use at least 48dp touch targets. Wrap labels instead of overlapping them; keep editing actions reachable with the keyboard open.

Expanded windows keep the information hierarchy with an appropriate rail and useful content widths. Preview aspect ratios follow the widget frame. App adaptation must not change widget rendering or tap geometry.

The signature interaction is preview continuity: the chosen layout remains the anchor from gallery to edits to launcher handoff. Any motion uses standard Material patterns and respects the system animation setting.

## Verification and preservation

- Host checks: entry routing, honest catalog metadata, filters, known/custom layouts, independent copies, name preservation, dirty navigation, revision conflicts, uncertain pins, and media-return draft preservation.
- Native checks: Browse, details, empty/populated/broken My widgets, Settings, advanced tools, loading/error/retry, permission decline/grant, and launcher confirmation with disposable instances. Verify screen-reader labels and keyboard reachability.
- Capture a compact phone in light/dark mode, larger font scaling, and an expanded-window layout. Browser studies are not native screenshot evidence.
- After integration, run the existing JVM, Python, Node, build, authoring API, and relevant native media regressions. Specifically exercise launcher configuration and the agent-pin entry.
- Before device mutation, capture/export the existing baseline. Use disposable QA widgets. Preserve original authored files, widget IDs, media behavior, launcher layout, backups, local history, and private evidence. First-use testing must not clear primary app data or uninstall the existing app.

## Builder decisions and approval boundary

The builder may decide small file/component boundaries, coroutine ownership, bounded cache details, native type-role mapping, and paired dark tokens consistent with B. Keep existing dependencies and screen state as simple as the flow permits.

The user approved B and template-first activation, required Figma before app changes, then approved the Figma design and selected native inline implementation. That approval boundary has been satisfied. Native code and a debug installation now exist; the verification report distinguishes observed checks from remaining native scenarios and release-build limits. Production publication and changes to existing widget content remain outside this interface task.
