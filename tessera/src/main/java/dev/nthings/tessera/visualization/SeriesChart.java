package dev.nthings.tessera.visualization;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

/// A prepared plot, its axes and the measurements shown together. Start with [SeriesPlot#chart].
/// Add layers in paint order, once per snapshot or change of geometry. During exploration call
/// [#legend] and [#layout] with the same observation from the displayed series. They build fresh
/// labels and overlays, reusing the projected paths.
public final class SeriesChart<T> {
  private final SeriesPlot<T> plot;
  private final PlotFrame frame;
  private final String title;
  private final TagElement surface;
  private final List<SeriesMetric<T>> metrics = new ArrayList<>();

  SeriesChart(SeriesPlot<T> plot, PlotFrame frame, String title, CssColor grid) {
    this.plot = plot;
    this.frame = frame;
    this.title = title;
    surface = frame.svg(title, grid);
  }

  public SeriesPlot<T> plot() {
    return plot;
  }

  public String title() {
    return title;
  }

  /// Add an ordinary SVG layer, for instance a threshold, a shaded band or definitions.
  public SeriesChart<T> layer(IntoElement layer) {
    surface.child(layer);
    return this;
  }

  /// Draw a line and include this measurement in the legend and cursor markers.
  public SeriesChart<T> line(SeriesMetric<T> metric) {
    return line(metric, _ -> {});
  }

  /// Refine the path at preparation time, before adding it to the shared surface.
  public SeriesChart<T> line(SeriesMetric<T> metric, Consumer<TagElement> refine) {
    return trace(metric, plot.line(metric), refine);
  }

  /// Hold the previous observation until the next, respecting the plot's gap limit.
  public SeriesChart<T> step(SeriesMetric<T> metric) {
    return step(metric, _ -> {});
  }

  public SeriesChart<T> step(SeriesMetric<T> metric, Consumer<TagElement> refine) {
    return trace(metric, plot.step(metric), refine);
  }

  private SeriesChart<T> trace(
      SeriesMetric<T> metric, TagElement path, Consumer<TagElement> refine) {
    path.stroke(metric.color())
        .strokeWidth(px(2))
        .on(Media.FORCED_COLORS, s -> s.stroke(CssColor.currentColor()));
    refine.accept(path);
    metrics.add(metric);
    return layer(path);
  }

  // A pin can outlive the rolling snapshot or refer to a report that was later corrected.
  // Only display the value actually drawn at the requested time. Never clamp it to an edge.
  private Optional<Sample<T>> reading(Optional<Sample<T>> active) {
    return active.flatMap(sample -> plot.series().at(sample.time()));
  }

  /// The legend can be placed in a heading, beside the plot or outside the card. With no active
  /// observation it still identifies the measurements.
  public TagElement legend(Optional<Sample<T>> active) {
    var legend = div().flex().itemsCenter().flexWrap().gap(em(.9)).tabularNums();
    var current = reading(active);
    for (var metric : metrics) {
      var item = span(metric.label()).textColor(metric.color());
      current.ifPresent(sample -> item.text("  " + metric.reading(sample.value())));
      legend.child(item);
    }
    return legend;
  }

  /// A static chart with axes and no cursor. Place [#legend] separately.
  public TagElement layout() {
    return layout(Optional.empty());
  }

  /// Mark an observation on a static chart, including in the HTML fallback of a live view.
  public TagElement layout(Optional<Sample<T>> active) {
    return layout(active, svg -> svg);
  }

  /// Overlay an HTML marker for each measurement. The callback receives a fresh SVG host, so adding
  /// a guide or binding a cursor to it leaves the prepared surface untouched.
  public TagElement layout(Optional<Sample<T>> active, Function<TagElement, IntoElement> bind) {
    var svg = bind.apply(surface.copy());
    var current = reading(active);
    if (current.isEmpty()) {
      return frame.layout(svg);
    }
    var sample = current.orElseThrow();
    var markers = new IntoElement[metrics.size()];
    for (int i = 0; i < markers.length; i++) {
      var metric = metrics.get(i);
      markers[i] =
          plot.marker(sample, metric)
              .inlineSize(px(10))
              .blockSize(px(10))
              .rounded(pct(50))
              .bg(metric.color())
              .border(Border.solid(px(2), CssColor.currentColor()));
    }
    return frame.layout(svg, markers);
  }
}
