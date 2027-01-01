# Linked visualizations

Use one snapshot and several views of it. The [checkout](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/WaterfallDemo.java) links spans to services. The [build](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/BuildDemo.java) links a dependency graph to a timeline and a task inspector. Both render a complete document before the Web Image runs.

| Start here | Run |
| --- | --- |
| [Static HTML bars](../examples/static/example/Waterfall.java) | `tessera api waterfall` then `tessera examples check waterfall` |
| [Brush, pick and zoom](../examples/live/example/Brush.java) | `tessera api brush` then `tessera examples check brush` |
| [Axes, gaps and linked cursors](../examples/live/example/Monitor.java) | `tessera api "plot frame"` then `tessera examples check monitor` |
| [Period comparisons and annotations](../examples/static/example/Comparison.java) | `tessera api "compare periods"` then `tessera examples check comparison` |
| Real browser tests with the published images | `./mvnw -Pwasm -pl tessera-browser-showcase -am verify` |

Follow the [browser setup](browser-rendering.md#build-and-verify-the-showcase) to build and serve the examples. Visit `/build/` and choose **Lint**. Bundle waits for Web Image, so Lint could finish 38 seconds later without delaying release. Turn on **Critical path**. Lint leaves the timeline and stays pinned in the inspector. **Zoom to task** reveals it. Go Back to revisit the previous selection.

## Project once

Import the data and scale types from `dev.nthings.tessera.visualization`. They live in the portable module and use no browser classes. Browser input for these plots lives in `dev.nthings.tessera.browser.visualization`.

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
- `TimeViewport` returns new values. Assign the result of `view.panBuckets(count)`, `view.zoom(2, .5)`, `view.brush(first, last)` or `view.reset()`. Always paint the overview against `domain()` and detail bars against `window()`. Resizing a panel changes tick density, never the time domain.

### Compose the drawing

`IntervalPlot` and `SeriesPlot` share a `TimePlot` coordinate system. Use `x(time)` and `timeAt(x)` for custom layers. `range(window)` clips a selection to the plot and returns an empty optional if it misses. `rule(time)` clamps to the nearest edge, so check `plot.window().contains(time)` before drawing a pin. A series plot also has `level(value)` for a threshold and `marker(sample, value)` for a constant-size HTML overlay. The overlay follows changes in both dimensions.

```java
var frame = plot.frame(plot.window().ticks(4, n -> n + " s"), List.of());
var surface = frame.svg("Task durations", gridColor);
plot.range(detail).ifPresent(r -> surface.child(r.fill(selectionColor)));
plot.bars().forEach(bar -> surface.child(bar.rect().fill(taskColor)));
var panel = frame.layout(surface);
```

Paint layers in document order. Use a single `PlotFrame` for the SVG grid and the surrounding HTML labels. Set the font and color on `panel`. Tick values can be unevenly spaced, including when an integer domain is shorter than the requested number of divisions. Choose a lower density on narrow panels. `PlotFrame.labels(ticks)` also works over a column of HTML bars from `window.clip(row).map(TimeWindow.Mark::bar)`.

For a categorical or numeric chart, construct `new PlotFrame(width, height, categories.ticks(label), scale.ticks(4, format))`. Positions increase from left to right and from bottom to top. The horizontal labels, marks and sliders keep this coordinate system inside right-to-left documents. A mark at category `key` and value `value` belongs at `width * categories.center(key)` and `height * (1 - scale.fraction(value))` in the SVG.

### Share a series definition

Define each measurement and its unit formatter once. Choose a label and color per trace. A `SeriesMetric<T>` is
also a `ToDoubleFunction<T>`, so a shaded band, legend and marker can all use the same readings.

```java
record Report(int median, int p95) {}
var median = new SeriesMetric<Report>(Report::median, n -> (int) n + " ms");
var p95 = new SeriesMetric<Report>(Report::p95, n -> (int) n + " ms");
var plot = new SeriesPlot<>(data.regular(1), new LinearScale(0, 800), 960, 180);
var times = data.window().ticks(4, t -> t + " s");
var chart = plot.chart("Response time", grid, times, plot.scale().ticks(4, v -> (int) v + " ms"))
    .layer(plot.band(median, p95).fill(green).opacity(.18))
    .line(median.trace("p50", blue))
    .line(p95.trace("p95", green), path -> path.strokeWidth(px(3)));
var active = data.latest();
var card = div(strong(chart.title()), chart.legend(active), chart.layout(active));
```

Use `step(metric.trace("Running", blue))` for values that hold between changes, as in the
[concurrent tasks example](../examples/static/example/Waterfall.java). Share `times` between
different panels on the same window. Use `PlotFrame.stack` to give them the same drawing
edges even when the vertical labels use different units. A heading or legend can span both
columns with `PlotFrame.panel`.

```java
var plots = PlotFrame.stack(
    PlotFrame.panel(h2("Latency"), latency.layout(active)),
    PlotFrame.panel(h2("Throughput"), traffic.layout(active)))
    .rowGap(rem(1));
```

The stack also takes plain layouts. It applies CSS column subgrids to the rows you pass in.
Give the rows equal horizontal padding. The browser sizes the shared column after text
resizes. Horizontal axes hide interior labels as space runs out, keeping the endpoints
anchored even when they need ellipses. Keep exact readings in the table and live labels.

Assemble the chart once per visible snapshot and tick density. A cursor move needs only a
new legend and layout. Pass the same optional sample from this series to both. An empty
selection shows just the metric names and no markers. A retained selection outside the displayed
window hides the markers. Each trace skips its own missing readings. Corrections at the selected timestamp use
the displayed values. Use `chart.layout(active, svg -> …)`
to add a guide to the fresh SVG host or attach the [live cursor](../examples/live/example/Monitor.java).
The underlying paths remain shared. Use `layer` for additional SVG elements in paint order.
For an axis-aligned edge, `path.horizontalTo(x)` or `path.verticalTo(y)` changes just one
coordinate. Both take absolute positions. The heatmap uses these for each cell, preserving
the cell boundaries with fewer coordinates to send to the browser.

### Compare periods and mark events

Use the same snapshot and filters for both periods. For one-second buckets, selecting seconds
37 through 39 compares them with 34 through 36. Both endpoints count. A missing report at
35 leaves a gap opposite 38. The zero at a reported idle second remains a reading.

```java
var selected = new TimeWindow(37, 39);
var reports = history.regular(1);
var current = reports.slice(selected);
var previous = reports.previous(selected);
var plot = new SeriesPlot<>(current, new LinearScale(0, 800), 960, 180);
var chart = plot.chart("Response time", grid, selected.ticks(2, clock), vertical);
var rollout = new Interval<>("release", 38, 38, "Deployment log");
plot.annotation(rollout).ifPresent(mark -> chart.layer(mark.stroke(gold)));
chart.line(p95.trace("p95", green));
previous.ifPresent(ref -> chart.line(p95.trace("Previous p95", violet).against(ref)));
```

Pass `current.series().align(previous)` to the cursor and iterate its samples for the table. The outer
time is the displayed coordinate. Each row has `current()` and `reference()` with the original
reports, including their timestamps. An offset with only an earlier report is still reachable.
An offset missing from both sides contributes no row. Feed the same active row to
`chart.legend` and `chart.layout`. The reference marker can then appear by itself.

- `previous` returns empty when part of the earlier window has expired. Inside retention, check
  the actual sample count. Show coverage for each period and withhold totals-based changes when
  reports are missing. Pool the underlying observations before comparing percentiles.
- `regular(step)` specifies the number of time units per bucket. Use `regular(1000)` for
  one-second observations in milliseconds. Both endpoints and all reports must lie on that
  grid. Gaps are allowed. `bucketCount()` includes the two endpoints.
- Pass the reference to `against` on a line or a step trace. Include both periods when
  choosing a scale. `ref.at(time)` returns the original earlier sample, `ref.sourceTime(time)`
  gives the earlier time even in a gap, and `ref.source()` provides the original series.
  For arbitrary equal-duration periods, use `new SeriesReference<>(baseline, selected)`.
- `annotation` projects a zero-duration interval as a vertical line and clips a longer span to
  a rectangle. Offscreen events disappear. Supply the same intervals to each plot, including
  the overview. Publish their unmodified times, sources and labels alongside the drawing.
  An event near a spike is evidence of timing alone.

Try `tessera api "compare periods"` and `tessera examples check comparison` for a
[complete static page](../examples/static/example/Comparison.java).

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
var range = new TimeControls(navigation, n -> n + " s").endpoints("Start", "End");
```

The [brush example](../examples/live/example/Brush.java) shows the complete mount. Pass a labelled `TagElement` and place the returned `LiveElement` in the layout.

Keep one brush per stable host. Pass an `IntervalPlot` to receive a picked row, or a zero-based SVG width in user units to receive a local point. The SVG band is optional. To show it, place `brush.overlay()` beside the bound SVG in a positioned container. For an HTML overview use `TimeBrush.html()` and read `START` and `WIDTH` on a child with `CssNumber.property`. Label the host. Binding installs the internal refs, focusability, vertical scrolling and pinch zoom policy, and preview properties. You can still add your own ref for resize observation.

The brush owns its pointer, keyboard, wheel and blur handlers. Moves update two custom properties once per animation frame, showing the range that release would commit. Escape, cancellation, blur, lost capture and disposal discard a pending preview. Keep the binding stable during unrelated updates and key the surface by snapshot when replacing it.

| Input | Result |
| --- | --- |
| Drag either way | Select a range in the full domain |
| Tap an SVG bar | Select the hit row or handle the local point |
| Left or Right | Pan by one tenth of the visible duration, at least one bucket |
| + or − | Zoom around the center |
| Alt + wheel | Zoom around the cursor, clamped to the visible range. Small movements add up |
| Home | Restore the full domain |
| Native range input | Adjust one endpoint, with its formatted value announced through `aria-valuetext` |

For a custom layout, bind your own labelled range inputs with `start(input)` and `end(input)` of `TimeControls`. They use relative offsets and clamp edits to leave at least one interval visible. The input value itself is a browser number. For exact edits over domains wider than double precision, provide a separate integer editor.

## Coordinate views

Use `LinkedSelection.selected()` for the inspector and `highlighted()` for temporary emphasis. `new LinkedMarks<>(root, selection)` handles focus and pointer previews: `bind(mark, key)` returns the live mark. Clear previews before hiding interactive marks. Filter or sort a projection of the series while keeping the original key index for pinned details.

Keep application keys separate from DOM ids. Bind each detail to a scoped `ElementRef`, keep its target mounted, and use ordinary links. Read `BrowserElement.fragmentTarget` on startup and subscribe to `onFragmentChange` in a keyed effect. An SVG tap can use `goToFragment(ref)` to reach the same destination. Use local selection for transient data that another visit cannot restore.

The [build graph](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/BuildChart.java) draws directed edges with `SvgPath.horizontal` and routes longer edges around other nodes with `lineTo` and `curveTo`. A scoped `markerEnd` points to the arrow definition. `SvgTag.TEXT_PATH` links to a path with `href(edge.ref())`. Anchor hints on the HTML task links so focus and popover positioning stay independent of SVG transforms. The scoped scroll timeline indicates horizontal position. All task values and links remain available with motion disabled.

## Follow a live service

Visit `/monitor/` in the [browser showcase](browser-rendering.md#build-and-verify-the-showcase). The [checkout monitor](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/ServiceDemo.java) retains 60 seconds of simulated traffic. Each checkout has an ID, one responsible service, an outcome and a duration. Two reports are missing from every minute. The median, p95 and slowest duration are computed separately from the requests in each batch. The dashed line is the median and the solid line is p95. The shaded region spans the two. The [table and charts](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/ServiceChart.java) also work at `/monitor/static/` without loading a Web Image.

1. Choose **Pin peak** to inspect the second with the highest p95. The pin includes the slowest request in that second.
2. Drag over the small latency overview. The preview follows the pointer until release. **Escape** cancels. The totals, line charts, heatmap and **View samples** now describe the same reported seconds. A selection containing only missing seconds shows no traffic or latency estimate.
3. Move **Start** or **End** with the arrow keys, or select **15 s**. Use **Earlier** and **Later** to pan. Choose **Reveal pin** to return to a pinned time outside the visible range while it remains in the minute.
4. Read **Request latency** across the row for a slow band. Its cells show request counts per second. Click or tap a second to keep its counts available when leaving the plot. The next column gives the exact count at that time and **Range** counts the whole selection. Compare the bands with the millisecond columns of **View samples**.
5. Choose **Timeout** in **Error category**. Select the **≥700 ms** range bar with the pointer or Enter. The latency menu shows the same choice. Open **View checkouts** for the individual requests. Every listed request contributes exactly once to the traffic plot, percentile calculation and histogram.
6. Choose **Inventory lookup** in **Service**. The payment timeouts disappear. Reported seconds now show zero requests and a dash for latency. **All** in **Service** restores the matching timeouts while keeping the duration and error filters. **Clear filters** retains the time range.
7. Hover over any detail plot or focus it and use the arrow keys. The same time appears on all three plots. **Home** and **End** reach the first and last reported observations. Click or press **Enter** to pin. **Escape** clears the preview.
8. On the overview, **Home** shows the full frozen minute. **Follow live** advances the window with the current filters. The inspector keeps the pinned reading after eviction. While the report remains available, **Reveal pin** restores the filters and brings its time back into view.

The [distribution panel](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/ServiceDistribution.java) uses exact integer-millisecond frequencies from matching requests in the selected interval. Its p50, p95 and p99 describe the pooled requests. The small overview always shows all traffic so readers can move the range without losing context. The two lines above show p50 and p95 for each second separately. An unreported second has no heatmap column. Dark blue indicates a reported zero in a particular band.

[ServiceFilters](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/ServiceFilters.java)
keeps a filtered result and facet counts for each immutable report in the visible window.
A new tick reuses the summaries of overlapping reports and drops expired ones. A late correction
replaces the report even when its timestamp stays the same. Changing the filters discards the
summaries. Only opening **View checkouts** needs a flattened list of matching requests.

### Investigate a request with the keyboard

In the first minute, choose **Compare spike**. Tab to **Response time**. Press **Home**,
then Right three times. The reading at 00:36 includes the previous period and the rollout.
Tab to **Requests per second**, then to **Requests by second and latency**. The keyboard
position stays at 00:36. A pointer can preview another second temporarily. Moving it off
the plot restores the keyboard reading. **Escape** dismisses the hint and clears the
cursor. A pin stays in place.

1. Open **View samples**. This pauses the feed. Tab past the scrollable table region to
   the [time buttons](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/ServiceSamples.java).
   Only one is in the tab order. Up goes to a newer report and Down to an older one,
   skipping gaps. Home and End follow the table order, newest first.
2. At 00:37, press Enter and choose **Set start here**. At 00:39, choose **Set end here**.
   The three selected seconds contain 494 checkouts. The comparison uses 00:34 through
   00:36. Read the corresponding previous value and event sources in the last columns.
3. Open 00:38 and choose **≥700 ms** in **Band in this second**. The
   [checkout dialog](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/ServiceInspector.java)
   lists four requests, slowest first. Select **C38-66** to read the payment timeout at
   exactly 700 ms. Escape returns focus to the time button and keeps the chart filters.
4. Choose the count **4** under 00:38 in the latency panel to open the same band.
   **Filter charts by ≥700 ms** applies it to the entire interval. In **View checkouts**,
   activate **C38-66** to return to that request. **Pin second** keeps the filtered
   reading while you explore another time.

The recorded report at `/monitor/static/` includes every reported second, latency band
counts, annotations and the spike comparison. Its table opens without JavaScript.
Filtering and individual checkout inspection use the live feed.

### Investigate a latency spike

In the first minute, choose **Compare spike**. This freezes the feed and selects the 11
seconds from 00:33 through 00:43. The [comparison](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/ServicePeriod.java)
uses the same service, error and latency filters for both periods. The recorded minute at
`/monitor/static/` includes the unfiltered comparison.

| Period | Requests | Errors | Pooled p95 |
| --- | ---: | ---: | ---: |
| 00:33–00:43 | 1,515 | 73 | 588 ms |
| 00:22–00:32 | 1,300 | 7 | 227 ms |
| Change | +215 | +66 | +361 ms |

Move the cursor to 00:36. Each dotted line reads from 00:25, three seconds into the earlier
period. Open **View samples** for the paired readings. The [timeline](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/ServiceTimeline.java)
places the simulated deployment at 00:36 and shades the service-wide spike. The spike began
three seconds before the rollout. The two records alone cannot explain the slowdown.

Choose **Earlier** twice. The rollout leaves the detail plots but stays on the overview.
The earlier period now includes missing reports, so the comparison shows observed counts
and withholds changes. Selecting 00:18–00:19 puts both earlier seconds in the reporting gap.
A fully observed interval with zero matching requests still supports a count change.

Each new selection automatically uses the preceding period when it fits in the retained minute.
When a whole spike and its preceding period no longer fit, **Compare latest 15 s** selects a
recent pair instead. The histogram, heatmap and matching checkout list always describe the
selected period.

### Link a full overview and filtered details

Use one `SeriesView` for all the panels that describe the same observations. Prepare the overview
from `view.overview()` and details from `view.visible()`. A brush or slider commits into that
same view, so no panel has to forward events to another. The full domain keeps its coordinates
while the selected interval changes.

```java
// Keep one component for the lifetime of this panel.
var overview = new SeriesOverview<>(view, 15, accent, format, series -> {
  var full = new SeriesPlot<>(series, scale, width, 64);
  return full.chart("Latency overview", grid, full.window().ticks(2, format), List.of())
      .line(p95.trace("p95", green));
});

// During rendering
panel.child(overview).child(live.watch("feed", host, period, overview::dragging));
var range = overview.controls();
panel.child(range.endpoints("Start", "End"))
    .child(range.preset(button("15 seconds"), 15))
    .child(range.panBuckets(button("Earlier"), -5))
    .child(range.panBuckets(button("Later"), 5));
var reports = view.visible().series().samples();
```

The component prepares the chart once per displayed snapshot. A tap opens 15 buckets,
including gaps and both endpoints. A second tap moves the selection without changing its
length. A 15-bucket preset on a one-second grid spans 14 seconds, even when the timestamps
are in milliseconds. Use `viewport.centeredBuckets(time, 15)` for the same operation outside
the overview. Keep a stable SVG width in user units and cache detail geometry by visible slice. Horizontal axes use CSS container queries to thin labels as the plot shrinks, without changing the scale or the positions of grid lines.
Keep recording as usual. Defer a rolling display refresh while `overview.dragging()` is true so
the overview still describes the same time interval when the pointer is released. A cancelled
gesture can continue following live data on the next refresh. The [monitor consumer](../examples/live/example/Monitor.java)
shows the controls and refresh loop together.

The overview describes the selected range and the available keys. A polite status announces
committed changes while paused. Background ticks and drag previews stay quiet. Pan buttons
retain keyboard focus at a boundary and expose `aria-disabled` until movement is possible.

The two native sliders display the formatted time alongside a stable label. Each uses that
same time for `aria-valuetext`. Set the text and accent colors on a parent.

Presets and `panBuckets` both count reporting buckets. Five one-second buckets move the
selection five seconds on either clock. Style `State.PRESSED` on preset buttons and `State.DISABLED`
on pan buttons. To center on the latest report instead of the middle of the displayed range,
use `range.preset(button("Latest 15 s"), 15, current -> current.domain().end())`. The center
is read when the button is activated. Choosing the range already shown changes nothing.
Returning to the full range keeps the display paused until the reader resumes the live feed.

### Cross-filter individual requests

Keep one observation per checkout, with its service, result and duration in a known unit.
Use a stable facet for each choice. A filter is immutable, so changing a menu can leave an
earlier selection intact in a pinned inspector.

```java
record Checkout(String service, String result, long millis) {}
var service = CrossFilter.by(Checkout::service);
var result = CrossFilter.by(Checkout::result);
var slow = CrossFilter.by((Checkout c) -> c.millis() >= 500);
var failures = new CrossFilter<Checkout>().where(result, "timeout").where(slow, true);
var payment = failures.where(service, "payment");
var selected = payment.matches(requests);
var available = payment.counts(service, requests);
```

Each active facet must match. `where` replaces one facet's choices. Use
`payment.toggle(service, "stock")` to include either service in the same result. Toggling
the last choice off clears that facet. `payment.without(service)` keeps the timeout and
duration restrictions. Keep the returned filter after each edit.

Menu counts answer what would match if a reader switched that menu. Supply all requests in
the interval to `counts`. The service counts above include stock timeouts of at least 500 ms,
even when no payments match. Use `getOrDefault(key, 0L)` to display unavailable options.
Counts and matches preserve repeated observations. De-duplicate spans by checkout identity
before building the input.

For a browser menu, keep the options with their facet. A `FacetMenu` binds to an empty
native select and leaves layout and styling to the caller.

```java
var services = FacetMenu.of(service, List.of("stock", "payment"));

// During rendering, with filter held in application state
var counts = filter.counts(service, requests);
var menu = services.bind(select(), "All services", counts, () -> filter, next -> filter = next);
panel.child(label("Service ").child(menu));
```

Omit `counts` for plain labels. With counts, the menu includes zeroes for missing options.
The supplier reads the current filter on each edit, including edits made within one frame.
Clearing the menu removes only that facet. A single select must be able to show the active
choice. Use checkboxes with `toggle` for multiple choices in the same facet. The
[filters example](../examples/live/example/Filters.java) combines a counted service menu
with a boolean facet that uses separate HTML values and display labels.

For a `TimeSeries<List<Checkout>>`, use `view.visible().series().map(payment::matches)` to retain
reported seconds with zero matches. Keep those ticks on the traffic plot and heatmap. Use
`matches.filter(rows -> !rows.isEmpty())` before plotting percentiles. The time window stays
fixed and a tick without a latency estimate breaks the line. The [portable consumer](../examples/static/example/Checkouts.java)
shows the complete aggregation. Try `tessera api "cross filtering"` followed by
`tessera examples check checkouts`.

The [live filters](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/ServiceFilters.java) compute matching reports and facet counts once per snapshot or filter change. The [checkout list](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/ServiceCheckouts.java) flattens filtered rows for pagination only when it opens. Opening a page of results pauses the feed. The cursor can then move without scanning every checkout. The [simulator](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/ServiceFeed.java) caps each batch below 240 checkouts. A pin retains one selected report independently of the rolling minute.

### Count the requests inside a range

Use one unit per measurement. Here each tick is a second and each observation is a request
duration in integer milliseconds. Feed a batch at a time. A late batch at the same tick
adds its observations. When the source revises an entire report, replace the old distribution
with the new one instead.

```java
var latency = new RollingSeries<Distribution>(60, 1, Distribution::merge);
latency.add(8, Distribution.of(23, 38, 110, 150, 190));
latency.add(10, Distribution.of(230));
latency.add(11, Distribution.of());
var view = latency.snapshot(11).view();
view.navigate(view.viewport().brush(8, 11));

var bands = Bands.splitAt(100, 200);
var heat = new TimeHeatmap(view.visible(), 800, 120, bands);
var p95 = heat.total().percentile(95);         // 230 ms, the sixth of six requests
var buckets = heat.histogram();                // <100, 100–199, ≥200 ms
var frame = heat.frame(heat.window().ticks(2, t -> t + " s"), heat.ticks());
var cells = heat.cells(n -> n == 0 ? gray : n < 3 ? teal : gold);
var chart = frame.layout(frame.svg("Requests by latency in ms", grid).child(cells));
```

The three bucket counts are 2, 3 and 1. A split is the first integer in the higher band.
`bucket.band().first()` and `last()` are inclusive. Both tails are retained, even for extreme values.
Reuse `bands` with `distribution.histogram(bands)` and `CrossFilter.by((Checkout c) -> bands.bandOf(c.millis()))`. The band stays the same as its count changes. For reports with multiple
fields, `view.visible().series().map(Report::latency)` projects the distribution without changing the window.

**Exact percentiles.** `percentile(95)` takes the observed value at rank ⌈95 × N / 100⌉, counting
from one. Use `quantile(999, 1000)` for p99.9. The endpoints give the minimum and maximum.
An empty population returns an empty optional. Pool the original frequencies across ticks
before taking the percentile so a busy second contributes every request. Integer ranks avoid
floating-point rounding, including for counts above 2⁵³.

**Storage.** `Distribution.counted` takes exact frequencies by individual value. Space grows
with distinct values, so choose a useful resolution and bound retention. Frequencies must be
nonnegative. Exceeding `Long.MAX_VALUE` observations throws `ArithmeticException`. The results
are exact at the supplied resolution. If the source only provides coarse buckets, expose its
resolution and label any percentile estimate as approximate.

**Reading the heatmap.** The column at 9 is missing. At 11 the source reported zero requests.
`heat.pick(x, y)` in local SVG units returns empty in a gap and a bucket with a count of zero
in an observed empty cell. Each column is centered on its time tick and clipped at the ends
to align with a line chart. The vertical bands have equal height regardless of the range of
values they cover. Use a small palette to batch cells by color and render
`heat.series().samples()` as a table for exact readings. Cache the prepared surface with the
visible slice. Both series charts and heatmaps implement `SamplePlot`, so a
`TimeCursor` can link them.
The [monitor consumer](../examples/live/example/Monitor.java) shows this pattern.

### Choose the clock and the aggregation

Run `tessera api "live dashboard"` for the [complete consumer](../examples/live/example/Monitor.java). Run `tessera examples check monitor` to verify it on the classpath and module path.

```java
var latency = new RollingSeries<Integer>(60, 1, Math::max);
latency.add(8, 120);
latency.add(8, 240);
latency.add(10, 0);
var view = latency.snapshot(10).view();
var plot = new SeriesPlot<>(view.visible(), new LinearScale(0, 500), 800, 180);
var svg = plot.svg("Slowest request per second")
    .child(plot.line(ms -> ms).stroke(CssColor.srgb(0x066e68)));
```

Set the reporting interval once when creating the rolling history. Use `new RollingSeries<Integer>(60, 1000, Math::max)` for 60 one-second buckets in milliseconds. The first timestamp anchors the grid. Align observations and clock readings to that grid before calling `add` or `snapshot`. The example uses seconds. Here 8 has a maximum of 240, 9 has no observation and 10 has a measured zero. A 60-tick snapshot ending at 10 spans −49 through 10 inclusive. A late observation can update a retained bucket. Older observations return false. Advancing the clock with `snapshot(now)` expires data even when the source is silent.

Use `history.at(t)` to inspect a retained bucket without advancing the clock or allocating a snapshot. On `snapshot.series()`, `at(t)` requires an exact sample and `latest()` handles empty series. A visible slice keeps its identity until the data or navigation changes. This lets an application reuse prepared paths and tables while moving a crosshair. Cache the portable base, copy before adding dynamic layers and keep event handlers on the live wrapper.

The reducer combines values from the same tick. Choose immutable payloads and a pure function. Keep distributions or request samples if you need percentiles across buckets. Averaging p95 values gives a different statistic. If writers run on other threads, synchronize writes and snapshot capture together. Pass snapshots to the view on the UI thread.

### Connect plots and timers

For a browser panel that pulls its data, keep one [LiveSeries](../tessera-browser/src/main/java/dev/nthings/tessera/browser/visualization/LiveSeries.java) for the lifetime of the panel. Its source returns an immutable snapshot on the UI thread. Record observations independently, including while the reader inspects an older interval.

```java
// Set up once. Each timestamp unit in this history is one second.
var live = new LiveSeries<>(() -> history.snapshot(System.currentTimeMillis() / 1000));
var view = live.view();
var cursor = live.cursor();

// During render, use view.visible() and the shared cursor for all the plots and rows.
panel.child(live.watch("feed", panelRef, Duration.ofSeconds(1), brush::dragging));
panel.child(button(view.following() ? "Pause" : "Follow live").onClick(live::toggle));
```

Bind `panelRef` to a stable element. Omit the last argument if there is no brush. The effect reads the source on entry and on each visible tick. Holding the brush skips reads. Moving the plot cursor with the arrows, Home or End pauses the display so the chosen report cannot expire between keys. Focusing a sample row, navigating the viewport or calling `view.pause()` also removes the timer. Hovering or tabbing onto a plot keeps the feed running. Resuming reads the current window immediately, clears the cursor and keeps application pins separate. The step describes timestamps and the period controls how often the display checks for a change. Keep the same key while those dependencies stay the same.

For pushed snapshots, use [SeriesView](../tessera/src/main/java/dev/nthings/tessera/visualization/SeriesView.java) directly.

- For regular reports, create the view with `data.regular(1000).view()` when each second spans 1000 timestamp units. Brush, zoom, pan and native range inputs then snap to the same reporting grid as the heatmap. Missing reports still occupy their positions. Each new snapshot must follow that cadence. Use `TimeViewport.full(domain)` for an unrestricted integer timeline.
- Share one `SeriesView` across plots and use its `visible()` slice for each axis. Call `view.navigate(view.viewport().zoom(2, .5))` to freeze and zoom. `update` continues to accept new history while paused. `follow` switches to the latest full snapshot.
- Use `view.viewport().centered(t)` to move the visible range to an event, or `centeredBuckets(t, 15)` to also set its length. The window slides inside the domain without losing positions at the edges.
- `SeriesPlot.line`, `step`, `area` and `band` use separate SVG subpaths for each continuous run. Supply the lower and upper bounds for a band, for instance a precomputed confidence interval. Use `nonScalingStroke()` on custom guides. A round cap makes an isolated point visible on a line. Pass the regular snapshot directly to keep the reporting interval across `map`, `filter` and `slice`. A missing report breaks the path. For an irregular `TimeSeries` in milliseconds, specify the gap explicitly. For example, `new SeriesPlot<>(data, scale, 800, 180, 1000)` connects neighbors up to one second apart. The limit affects drawing and leaves lookup and pinning exact.
- Link both plots with one `new TimeCursor(view)` with distinct stable element references. For fixed data, create the view with `data.regular(step).view()`. Draw the crosshair from `cursor.preview(data)`. Pointer picking on a line snaps to an observed time. A heatmap only accepts a reported column. The preview resolves that exact timestamp in each linked series. For a readout that should default to the most recent sample, use `cursor.current(data)`. Leaving a chart restores the keyboard position. Tab carries it between plots, arrow keys resume there and Escape clears both sources. The binding exposes keyboard controls and formatted slider values. Supply a readable table for the complete data.
- Use `services.element(ref).pollVisible` in a keyed effect on a stable panel. Return `view.update(snapshot)` to request a render only when the displayed snapshot changes. The timer polls immediately when the panel enters the viewport of a visible page. It stops offscreen, when the page is hidden and on disposal. Read elapsed time from the source clock on return. Omit the effect while paused and refresh on resume. Keep collecting observations independently of this display timer.

### Link a table and an anchored reading

Use a shared `TimeCursor` across a chart and a native table. Create
one group per table and register buttons in reading order. Each button uses a distinct time.

```java
var rows = cursor.rows(root);
var body = tbody();
for (var sample : data.samples().reversed()) {
  var open = button(clock(sample.time())).ariaLabel("Inspect " + describe(sample));
  var control = rows.button(sample.time(), open, () -> inspect(sample));
  body.child(tr(th(control).attr("scope", "row"), td(rate.reading(sample.value()))));
}
return table(caption("Reports, newest first"), body);
```

Tab enters at the current time or the newest visible report. Up and Down follow the displayed
order, Home and End reach the first and last buttons, and Enter or Space activates a button.
The application chooses when to pause the feed. Reuse the table while the snapshot
and row actions are unchanged. Rebuild the group when filtering or sorting changes its rows.

For independent controls use `cursor.seek(sample.time())` inside a root update. Move focus separately with
`root.services().element(surface).focus()` when the control promises to take the user to a plot. Moving
or clearing the cursor leaves the application’s saved pin alone. Save the observation and active filters together, and call `view.pause()` on selection. Use `cursor.position(series)`
for the tab stop and any actionable controls. It follows the latest report until focus or activation. Click, touch and Enter commit the time before invoking the selector. The slider exposes this navigation target even during hover. A pointer can change `cursor.preview(series)`
without moving that tab stop. Use `cursor.current(series)` when the latest report is a useful default.

Pass the shared report series to `cursor.link`. Plot paths can omit
undefined measurements while keyboard navigation and selection still cover every report.
The binding places a CSS anchor alongside the SVG and keeps hints aligned through scrolling
and resizing.

```java
var plots = cursor.link(root, at, data, this::pin)
    .tooltip((hint, report) -> hint.text(describe(report)).p(px(6)));
return chart.layout(cursor.current(data), plots.plot(surface, chart.plot(), this::describe));
```

Give the slider a meaningful value even when the hint is dismissed. The [monitor example](../examples/live/example/Monitor.java)
includes the empty-series case. Run `tessera api "keyboard cursor"` and `tessera examples check monitor`.

## Draw trajectories on a canvas

Give `canvas().id(field)` an accessible name and an explicit CSS size. In a keyed effect with
the same lifetime as the canvas, prepare the plot and a reusable builder.

```java
var plot = owner.element(field).particles(60);
plot.background(0x081424);
plot.palette(0x27f3ff, 0xffc738);
plot.colorAxis(0, 0, 1);
var camera = new ParticlePlot.Camera(.55, .35, 0, 1);
var path = new ParticleFrame.Builder(2, 2);
var paint = owner.previewFrame();
owner.interval(Duration.ofMillis(50), () -> {
  double angle = System.nanoTime() * 1e-9;
  double cos = Math.cos(angle), sin = Math.sin(angle);
  path.point(cos, 0, sin);
  path.point(0, cos, -sin);
  plot.update(path.build());
  paint.submit(() -> plot.draw(camera, 59));
});
```

Here the color follows world height from −1 to 1. A camera change reprojects the stored
positions and preserves each particle's color. The plot keeps 60 rows including the current
position, so a trail can show up to 59 segments. Use `plot.reset()` to start a new history.
See [Orbital paths](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/OrbitDemo.java)
for manual steps and a temporary preview.

Use `plot.background(rgb, layer -> ...)` to draw static reference marks in CSS pixels.
The orbital example draws two axes with `layer.rectangle`. The layer stays fixed as
the camera moves. Both renderers include it in a PNG. A plain background uses
`plot.background(rgb)` and clears any earlier drawing callback.

The first particles in a frame have trails. Keep particle order stable. When advancing
several steps, supply all intermediate rows of trail positions before the current row of
all particles. Use `path.preview()` to display the last row between samples. The next update
replaces that row.

For worker data, form one `ParticleFrame.view(buffer, particles, trails, preview)` for each
partition. Each buffer contains x, y, z triples in the same row order. Pass all views to
`plot.update(partitions)` before returning from the callback. The plot copies the data it
needs, so a later draw can safely use it after the workers reclaim their buffers.
