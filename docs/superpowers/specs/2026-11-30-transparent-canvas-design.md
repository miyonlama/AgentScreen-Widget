# Transparent canvas widget — design

Date: 2026-11-30
Status: proposed — approach chosen, awaiting approval

## Intent

Make the widget canvas behave like KWGT's frame: transparent by default. A
shape drawn in the template is the background. Text and shapes are placed
relative to the frame, so resizing the widget recomposes the content instead
of scaling one fixed screenshot.

## Why

Current templates bake `background:#0b0b0d` into `html,body` and pin
`.card{height:160px}`. The renderer captures one bitmap. `WidgetSizing`
floors it to 720x360 and `fitCenter` scales it into whatever frame Nova
gives. The home widget therefore letterboxes, crops, or goes blank. The fix
committed as `88a7315` made it readable but kept the wrong model.

## Goals

- Root canvas transparent. Background is a shape element inside the HTML.
- Bundled templates use `%`, `inset:0` and `clamp()`/`vw`, not fixed px height.
- Render at the widget frame size, not a 720x360 design canvas.
- Agent API unchanged: plain `widget.html`, flat `data.json`, same broadcasts.
- GUI unchanged; preview stays at 720x360 as a stable check.

## Non-goals

- KWGT-style visual layer editor or drag/drop property panels.
- A new layout format, layer JSON, or compiler.
- Launcher replacement, icon packs, tappable widget zones.

## Anti-goals

- Baked opaque `html,body` background in any bundled template.
- Fixed pixel height that ignores the frame.
- Returning to one fixed bitmap scaled by `fitCenter`.

## Constraints and evidence

- Kotlin, AGP 9.2.1, compileSdk 37, minSdk 26, targetSdk 37, Compose GUI.
- Vendored shooter captures via WebView on a `Presentation`/virtual display.
- Device probe: HTML with `background:transparent` produced a bitmap with
  alpha 255 and white corner pixels. Capture is currently opaque.
- `WidgetRenderer.isBlank` rejects a uniform bitmap. A canvas with no shapes
  is a valid failure.
- Nova reports about 164x13dp through `OPTION_APPWIDGET_MIN_HEIGHT` while the
  visible frame is about 162x45dp on the Infinix (density 320, 2x).
- Data is injected into `<head>` before load; no mid-render updates.
- `RENDER_TEST` at 720x360 stays as the ADB verification path.

## Approaches

1. **Transparent canvas + responsive HTML, render at frame size.** Chosen.
   Templates keep one plain HTML file. Background becomes a shape element.
   Renderer uses the frame size from `WidgetSizing`. Agent customizability
   stays; no new format. Cost: agent templates must be responsive, and the
   capture path must be made transparent.
2. **Transparent canvas on a fixed 720x360 design space.** Less template churn
   but still a scaled screenshot with letterboxing. Rejected.
3. **Full KWGT layer model.** JSON layers, GUI editor, compiler to HTML.
   Rejected: new format agents cannot author safely, reverses the stated
   priority.

## Decisions made

- Replace the 720x360 floor in `WidgetSizing` with a small degenerate guard
  (for example 64px), so the render follows the frame.
- Make capture transparent. First try setting the shooter WebView and the
  `Presentation` window background to `Color.TRANSPARENT`. If the bitmap is
  still opaque, fall back to a color-key alpha conversion in `WidgetRenderer`
  using a magenta sentinel. Builder verifies with a pixel-alpha probe.
- Rewrite the three bundled templates: transparent root, `.bg` shape with
  `position:absolute;inset:0`, text sized with `clamp()`/`vw`, no fixed
  160px card height.
- Keep `RENDER_TEST` at 720x360. Keep `widget_image.xml` at `fitCenter` for
  the first device pass; change only if the result shows a real defect.
- Update `WidgetSizingTest` to assert frame-following sizes, and add a unit
  test for the color-key alpha conversion if that path is used.
- Agent API and `data.json` shape unchanged.

## Left to the builder

- Exact CSS values for each bundled template.
- Which transparency path works on the Infinix; verify by reading corner alpha.
- Whether `RENDER_TEST` should also render at a frame-like size.
- Device checks: home widget at current small frame, a resized frame, and an
  agent `SET` while the GUI is open.

## Builder-check resolutions (builder calls)

1. Shapes may be rounded or clipped. True alpha capture is the first path; a magenta color-key fallback is reserved only if alpha capture proves impossible. Bundled templates never use magenta, and the README will reserve it if the fallback ships.
2. Reported `OPTION_APPWIDGET_MIN_*` values are the source of truth for render size. To avoid a degenerate 13dp height, height is floored to one quarter of the reported width, which matches the observed 162x45dp frame at 328px width.
3. `fitCenter` stays for the first device pass. If the render aspect differs from the frame and content is visibly letterboxed or clipped, the builder may switch the ImageView scale type based on device evidence.
4. In a very small frame, text uses `clamp()` with a legible lower bound and may overflow; it must never crash. No separate tiny-frame layout is added.
5. Magenta is reserved if the color-key fallback is used. Agent templates are not rejected or rewritten; the caveat goes in the README.
6. `SET` continues to write `data.json`, call `refresh`, and send `STATE_CHANGED`. The home widget re-renders through the provider; the open GUI reloads through the receiver. This is unchanged from the current app.
7. The renderer passes `layoutWidth = width`. Templates that use `vw` get a viewport equal to the render width; the builder injects a viewport meta tag when absent.
8. The builder verifies alpha end-to-end: capture pixel alpha, PNG round-trip, and the bitmap set into `RemoteViews`. If any stage flattens alpha, the color-key fallback is used instead.
9. The renderer does not rewrite or validate agent HTML. Only bundled templates are converted to the transparent responsive model; the requirement is documented for custom templates.
