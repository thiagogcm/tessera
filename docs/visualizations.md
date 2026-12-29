# Linked visualizations

Use one snapshot and several views of it. The [checkout](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/WaterfallDemo.java) links spans to services. The [build](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/BuildDemo.java) links a dependency graph to a timeline and a task inspector. Both render a complete document before the Web Image runs.

| Start here | Run |
| --- | --- |
| [Static HTML bars](../examples/static/example/Waterfall.java) | `just api waterfall` then `just check-example waterfall` |
| [Brush, pick and zoom](../examples/live/example/Brush.java) | `just api brush` then `just check-example brush` |
| Real browser tests with the published images | `just wasm-verify` |

Follow the [browser setup](browser-rendering.md#build-and-verify-the-showcase) to build and serve the examples. Visit `/build/` and choose **Lint**. Bundle waits for Web Image, so Lint could finish 38 seconds later without delaying release. Turn on **Critical path**. Lint leaves the timeline and stays pinned in the inspector. **Zoom to task** reveals it. Go Back to revisit the previous selection.

## Project once

Import the data and scale types from `dev.nthings.tessera.visualization`. They live in the portable module and use no browser classes.

```java
var tasks = new IntervalSeries<>(List.of(
    new Interval<>("compile", 0, 4, "Compile"),
    new Interval<>("tests", 4, 10, "Unit tests")));
var view = TimeViewport.full(new TimeWindow(0, 10));
var plot = new IntervalPlot<>(tasks, view.domain(), 500, 24);
var svg = plot.svg("Build overview");
for (var bar : plot.bars()) {
  svg.child(bar.rect());
}
```

Keep `plot` for the lifetime of this snapshot. Its viewBox starts at zero. `plot.pick(x, y)` takes local SVG coordinates and returns the interval on the painted lane. A point gets a one-unit mark even at the right edge. Keep a separate keyboard target with a readable name and the original duration. A clipped interval keeps its lane. For empty data, choose an explicit nonempty window and render an empty-state message.

- `TimeWindow` works in integer units. Start and end may be epoch nanoseconds if the difference fits a signed long. Projection subtracts the origin before converting to double. Use `window.ticks(4, format)` for up to five labels including both ends. Place each label at its tick's actual normalized position.
- `LinearScale` projects continuous measurements. `fraction` and `valueAt` clamp at either end.
- `BandScale` places ordered, unique category keys at equal intervals. Use `center` for labels and `keyAt` to pick a band. Out-of-bounds positions return empty.
- `TimeViewport` returns new values. Assign the result of `view.pan(delta)`, `view.zoom(2, .5)`, `view.brush(first, last)` or `view.reset()`. Always paint the overview against `domain()` and detail bars against `window()`. Resizing a panel changes tick density, never the time domain.

## Wire a live surface

Keep one `TimeBrush` per stable host. Bind the same `ElementRef` every render. For an SVG with a zero-based horizontal viewBox, pass the width in user units. Give `brush.overlay()` a background and place it inside the same positioned wrapper as the SVG. For a rectangular HTML surface use `TimeBrush.html(ref)`, apply `TimeBrush.PREVIEW` to the host and consume `START` and `WIDTH` on a child with `CssNumber.property`.

Make the surface focusable and preserve vertical scrolling and pinch zoom with `TouchAction.PAN_Y_PINCH_ZOOM`. The brush owns its pointer, keyboard, wheel and blur handlers. Moves update two custom properties once per animation frame. Release commits a nonempty range once. Escape, cancellation, blur, lost capture and disposal discard a pending preview. Keep the binding stable during unrelated updates and key the surface by snapshot when replacing it.

| Input | Result |
| --- | --- |
| Drag either way | Select a range in the full domain |
| Tap an SVG bar | Pass its local coordinates to the application's pick handler |
| Left or Right | Pan by one tenth of the visible duration, at least one unit |
| + or − | Zoom around the center |
| Alt + wheel | Zoom around the cursor, clamped to the visible range |
| Home | Restore the full domain |
| Native range input | Adjust one endpoint, with its formatted value announced through `aria-valuetext` |

Bind `TimeSlider.START` and `TimeSlider.END` to labelled range inputs. They use relative offsets and clamp edits to leave at least one unit visible. The input value itself is a browser number. For exact edits over domains wider than double precision, provide a separate integer editor.

## Coordinate views

Use `LinkedSelection.selected()` for the inspector and `highlighted()` for temporary emphasis. `LiveElement.highlight(root, selection, key)` handles focus and pointer previews. Clear previews before hiding interactive marks. Filter or sort a projection of the series while keeping the original key index for pinned details.

Keep application keys separate from DOM ids. Bind each detail to a scoped `ElementRef`, keep its target mounted, and use ordinary links. Read `BrowserServices.fragmentTarget` on startup and subscribe to `onFragmentChange` in a keyed effect. An SVG tap can use `goToFragment(ref)` to reach the same destination. Use local selection for transient data that another visit cannot restore.

The [build graph](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/BuildChart.java) draws directed edges with `SvgPath.horizontal` and routes longer edges around other nodes with `lineTo` and `curveTo`. A scoped `markerEnd` points to the arrow definition. `SvgTag.TEXT_PATH` links to a path with `href(edge.ref())`. Anchor hints on the HTML task links so focus and popover positioning stay independent of SVG transforms. The scoped scroll timeline indicates horizontal position. All task values and links remain available with motion disabled.
