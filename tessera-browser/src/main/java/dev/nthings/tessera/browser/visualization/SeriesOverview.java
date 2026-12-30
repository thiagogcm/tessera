package dev.nthings.tessera.browser.visualization;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.LiveComponent;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.visualization.RegularSeries;
import dev.nthings.tessera.visualization.SeriesChart;
import dev.nthings.tessera.visualization.SeriesView;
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
  /// including missing reports. Use the same time labels for the selection and [#controls].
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
      chart = prepare.apply(series);
      prepared = series;
    }
    if (brush == null) {
      int width = chart.plot().width();
      brush = TimeBrush.svg(width, (_, point) -> center(point.x() / width));
    }
    return brush.overview(context.root(), chart, view, accent, format);
  }

  private void center(double fraction) {
    var current = view.viewport();
    long time = current.domain().timeAt(fraction);
    view.navigate(
        current.window().equals(current.domain())
            ? current.centeredBuckets(time, tapBuckets)
            : current.centered(time, current.window().duration()));
  }
}
