# Agent customization toolkit design

## Intent

Make Agent Widget more expressive for agent-authored widgets, especially photo-led cards and oversized outlined typography like the supplied references. Win through editable HTML/CSS and reliable ADB workflows, not through a KWGT-style visual editor.

## Goals

- Preserve plain `widget.html` and flat string map `data.json` as the complete widget contract.
- Support local images and fonts beside the HTML, without granting templates arbitrary filesystem or network access.
- Document and demonstrate gradients, transparency, borders, rounded masks, shadows, text outlines, image filters, and responsive layout using normal CSS.
- Make editor preview render at the first installed widget's reported frame, with the existing stable canvas as fallback.
- Re-render the home widget when the launcher reports a changed frame, so responsive HTML receives new dimensions.
- Keep agent operation through ADB and retain current render/error behavior.

## Non-goals

- No visual layer editor, new layout schema, or replacement of raw HTML.
- No launcher icons, wallpaper, search bar, or dock controls; screenshots include launcher-owned elements.
- No formula language, tap regions, animation system, remote assets, or broad KWGT parity claim in this milestone.

## Constraints and calls

- Templates remain standard HTML/CSS and use `window.agentData` for existing string fields.
- Store assets under `layout/assets/`. Templates reference them with relative URLs. Renderer must resolve requests only inside that directory; reject traversal and remote requests.
- Keep effects in CSS, not a parallel style configuration. Add small reference recipes and examples to bundled templates and README.
- Continue the existing preview-sizing work in `WidgetSizing.kt` and its tests; preserve the current dirty edits.
- Existing renderer captures a static bitmap. Effects must work in that capture; animation and network loading stay unsupported.

## Approaches

1. **Docs and template recipes only:** least work, but photos and fonts remain awkward to package.
2. **HTML/CSS toolkit with scoped local assets and frame-matched preview — selected:** keeps full HTML flexibility, supports the reference styles, and preserves the agent-first file contract.
3. **Visual style editor or new property schema:** offers sliders, but conflicts with the established plain-HTML workflow and creates a second layout model.

## Scope and verification

Add local asset loading and ADB usage documentation, include examples for gradient/photo surfaces, shadows, outlined type, and responsive sizing, and finish the editor preview sizing fix. Refresh the home bitmap after launcher resize. Add focused tests for asset path containment and sizing fallback. Verify a template using local image/font assets renders at current and resized home frames and at the 720x360 test canvas, with transparency intact and no external requests.

## Deferred

Clickable regions, richer data expressions, charts, and motion can follow as separate milestones after the static styling and asset path is reliable.
