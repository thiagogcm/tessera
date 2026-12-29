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

Keep one `TimeNavigation` per linked set of controls. Use `TimeNavigation.full(domain)` for a fixed range or pass a `SeriesView` for live data. All inputs read the current viewport when the event arrives. Commit custom navigation synchronously.

```java
// Keep these fields on the component.
private final TimeNavigation navigation = TimeNavigation.full(plot.window());
private final TimeBrush brush = TimeBrush.svg(plot, (_, row) ->
    navigation.navigate(navigation.viewport().brush(row.start(), row.end())));

// During rendering, place both children inside a positioned wrapper.
var overview = brush.bind(root, svg, navigation);
var preview = brush.overlay().bg(accent);
var start = TimeSlider.START.bind(input(InputType.RANGE).ariaLabel("Start"), navigation, n -> n + " s");
```

Keep one brush per stable host. Pass an `IntervalPlot` to receive a picked row, or a zero-based SVG width in user units to receive a local point. For an HTML overview use `TimeBrush.html()` and read `START` and `WIDTH` on a child with `CssNumber.property`. Label the host. Binding installs the internal refs, focusability, vertical scrolling and pinch zoom policy, and preview properties. You can still add your own ref for resize observation.

The brush owns its pointer, keyboard, wheel and blur handlers. Moves update two custom properties once per animation frame. Release commits a nonempty range once. Escape, cancellation, blur, lost capture and disposal discard a pending preview. Keep the binding stable during unrelated updates and key the surface by snapshot when replacing it.

| Input | Result |
| --- | --- |
| Drag either way | Select a range in the full domain |
| Tap an SVG bar | Select the hit row or handle the local point |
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

## Follow a live service

Visit `/monitor/` in the [browser showcase](browser-rendering.md#build-and-verify-the-showcase). The [checkout monitor](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/ServiceDemo.java) simulates one batch of requests per second. Two reports are missing from every minute. The median, p95 and slowest duration are computed separately from the requests in each batch. The shaded region shows the interval between the median and p95. The [table and charts](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/ServiceChart.java) also work at `/monitor/static/` without loading a Web Image.

1. Choose **Pin peak** to inspect the second with the highest p95. The pin includes the slowest request in that second.
2. Select **15 s** to zoom both plots. Use **Earlier** and **Later** to pan. A pin outside the window remains in the inspector.
3. Follow a point with the pointer or focus a plot and use the arrow keys. **Home** and **End** reach the first and last reported observations. Click or press **Enter** to pin. **Escape** clears the preview.
4. Choose **Follow live**. The charts return to the current minute. The inspector retains its pinned sample even after that sample leaves the history.

### Choose the clock and the aggregation

Run `just api "live dashboard"` for the [complete consumer](../examples/live/example/Monitor.java). Run `just check-example monitor` to verify it on the classpath and module path.

```java
var latency = new RollingSeries<Integer>(60, Math::max);
latency.add(8, 120);
latency.add(8, 240);
latency.add(10, 0);
var view = new SeriesView<>(latency.snapshot(10));
var plot = new SeriesPlot<>(view.visible(), new LinearScale(0, 500), 800, 180);
var svg = plot.svg("Slowest request per second")
    .child(plot.line(ms -> ms).stroke(CssColor.srgb(0x066e68)));
```

Use one integer per reporting interval. Here 8 has a maximum of 240, 9 has no observation and 10 has a measured zero. A 60-tick snapshot ending at 10 spans −49 through 10 inclusive. A late observation can update a retained bucket. Older observations return false. Advancing the clock with `snapshot(now)` expires data even when the source is silent.

The reducer combines values from the same tick. Choose immutable payloads and a pure function. Keep distributions or request samples if you need percentiles across buckets. Averaging p95 values gives a different statistic. If writers run on other threads, synchronize writes and snapshot capture together. Pass snapshots to the view on the UI thread.

### Connect plots and timers

- Share one `SeriesView` across plots and use its `visible()` slice for each axis. Call `view.navigate(view.viewport().zoom(2, .5))` to freeze and zoom. `update` continues to accept new history while paused. `follow` switches to the latest full snapshot.
- `SeriesPlot.line`, `step`, `area` and `band` use separate SVG subpaths for each continuous run. Supply the lower and upper bounds for a band, for instance a precomputed confidence interval. Use `nonScalingStroke()` on custom guides. A round cap makes an isolated point visible on a line.
- Bind one `TimeCursor` to both plots with distinct stable element references. Draw the crosshair from `cursor.preview(data)`. It snaps to an observed time and never fabricates a value inside a gap. The binding exposes keyboard controls and formatted slider values. Supply a readable table for the complete data.
- Use `services.visibleInterval` in a keyed effect on a stable panel. The timer refreshes immediately when the panel enters the viewport of a visible page. It stops offscreen, when the page is hidden and on disposal. Read elapsed time from the source clock on return. Keep collecting observations independently of this display timer.
