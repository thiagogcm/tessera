package dev.nthings.tessera.browser.visualization;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveComponent;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.visualization.RegularSeries;
import dev.nthings.tessera.visualization.SeriesChart;
import dev.nthings.tessera.visualization.SeriesView;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.LongFunction;
import org.jspecify.annotations.Nullable;

/// A full-domain chart linked to a detail window. Keep one instance per host and place it as a
/// child. Drag to select a range. Tap to open a preset from the full domain, then tap again to
/// recenter without changing the selected duration.
///
/// ```java
/// var overview = new SeriesOverview<>(live.view(), 15, accent, this::clock, this::chart);
/// // During rendering
/// panel.child(overview).child(live.watch("feed", host, period, overview::dragging));
/// ```
public final class SeriesOverview<T> implements LiveComponent {
  private final SeriesView<T> view;
  private final long tapBuckets;
  private final CssColor accent;
  private final LongFunction<String> format;
  private final Function<RegularSeries<T>, SeriesChart<T>> prepare;
  private @Nullable RegularSeries<T> prepared;
  private @Nullable SeriesChart<T> chart;
  private @Nullable TimeBrush brush;

  /// Prepare the chart once per displayed overview snapshot. Use the supplied series and a stable
  /// SVG width in user units. CSS can resize the plot freely. The preset counts both endpoints,
  /// including missing reports. Use the same time labels for the selection and [#controls]. For
  /// custom layers bind a [TimeBrush] to your own chart.
  public SeriesOverview(
      SeriesView<T> view,
      long tapBuckets,
      CssColor accent,
      LongFunction<String> format,
      Function<RegularSeries<T>, SeriesChart<T>> prepare) {
    if (tapBuckets < 2) {
      throw new IllegalArgumentException("Choose at least two buckets for a time range");
    }
    this.view = view;
    this.tapBuckets = tapBuckets;
    this.accent = accent;
    this.format = format;
    this.prepare = prepare;
  }

  /// Native endpoints and range actions sharing this view and its time formatter.
  public TimeControls controls(BrowserRoot root) {
    return new TimeControls(root, view, format);
  }

  /// Pass this to [LiveSeries#watch] to hold the displayed domain during a drag.
  public boolean dragging() {
    return brush != null && brush.dragging();
  }

  @Override
  public LiveContent expand(LiveContext context) {
    var series = view.overview();
    if (chart == null || prepared != series) {
      var next = prepare.apply(series);
      var plot = next.plot();
      if (!plot.window().equals(series.window())
          || (chart != null && plot.width() != chart.plot().width())) {
        throw new IllegalArgumentException("Use the full time domain and a stable SVG width");
      }
      chart = next;
      prepared = series;
    }
    if (brush == null) {
      brush = TimeBrush.svg(chart.plot().width(), (_, point) -> center(point.x()));
    }
    return overview(context.root(), chart, brush);
  }

  private void center(double x) {
    var current = view.viewport();
    long time = Objects.requireNonNull(chart).plot().timeAt(x);
    view.navigate(
        current.window().equals(current.domain())
            ? current.centeredBuckets(time, tapBuckets)
            : current.centered(time));
  }

  /// The full series with the current interval outlined and a translucent drag preview.
  private LiveContent overview(BrowserRoot root, SeriesChart<T> chart, TimeBrush brush) {
    var window = view.viewport().window();
    var selection =
        chart
            .plot()
            .range(window)
            .orElseThrow()
            .fill(accent)
            .attr("fill-opacity", ".18")
            .stroke(accent)
            .strokeWidth(CssLength.px(2))
            .nonScalingStroke();
    var range = ElementRef.anonymous();
    var summary = "Selected " + format.apply(window.start()) + " to " + format.apply(window.end());
    // Keep the polite region mounted before the first key press. A moving live window updates
    // only the ordinary text, so every refresh need not interrupt a reader.
    var label =
        Elements.div(
                Elements.span(view.following() ? summary : ""),
                Elements.span(view.following() ? "" : summary).role(Role.STATUS))
            .id(range)
            .tabularNums();
    return Live.compose(at ->
        Elements.div(
            label,
            chart.layout(
                Optional.empty(),
                svg -> {
                  var keys = ElementRef.anonymous();
                  svg.ariaDescribedBy(range, keys)
                      .cursor(Cursor.GRAB)
                      .on(
                          State.FOCUS_VISIBLE,
                          s -> s.outline(Border.solid(CssLength.px(2), accent)))
                      .child(selection);
                  return Elements.div(
                          Elements.span(
                                  "Use arrows to pan, plus and minus to zoom, Home to reset and Escape to cancel a drag.")
                              .id(keys)
                              .visuallyHidden(),
                          at.place(brush.bind(root, svg, view)),
                          brush.overlay().bg(accent).opacity(.3))
                      .relative();
                })));
  }
}
