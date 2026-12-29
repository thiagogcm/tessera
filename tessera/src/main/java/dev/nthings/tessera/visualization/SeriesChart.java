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
  private final List<Trace<T>> traces = new ArrayList<>();

  private record Trace<T>(TimeSeries<T> data, SeriesMetric<T> metric, boolean comparison) {
    // A pin can outlive its snapshot. Read only the value drawn at this exact time.
    Optional<Sample<T>> reading(Optional<Sample<T>> active) {
      return active.flatMap(sample -> data.at(sample.time()));
    }
  }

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
    return trace(new Trace<>(plot.series(), metric, false), plot.line(metric), refine);
  }

  /// Overlay an equal-duration reference series on the same axes, with the same gap limit. Give the
  /// reference its own legend label and color. A dotted line and square cursor markers distinguish
  /// it from the primary measurements. Each trace reads its own reported ticks.
  public SeriesChart<T> compare(TimeSeries<T> reference, SeriesMetric<T> metric) {
    var aligned = reference.alignTo(plot.window());
    var other = new SeriesPlot<>(aligned, plot.scale(), plot.width(), plot.height(), plot.maxGap());
    return trace(
        new Trace<>(aligned, metric, true), other.line(metric), path -> path.strokeDashes(2, 5));
  }

  /// Hold the previous observation until the next, respecting the plot's gap limit.
  public SeriesChart<T> step(SeriesMetric<T> metric) {
    return step(metric, _ -> {});
  }

  public SeriesChart<T> step(SeriesMetric<T> metric, Consumer<TagElement> refine) {
    return trace(new Trace<>(plot.series(), metric, false), plot.step(metric), refine);
  }

  private SeriesChart<T> trace(Trace<T> trace, TagElement path, Consumer<TagElement> refine) {
    path.stroke(trace.metric().color())
        .strokeWidth(px(2))
        .on(Media.FORCED_COLORS, s -> s.stroke(CssColor.currentColor()));
    refine.accept(path);
    traces.add(trace);
    return layer(path);
  }

  /// The legend can be placed in a heading, beside the plot or outside the card. With no active
  /// observation it still identifies the measurements.
  public TagElement legend(Optional<Sample<T>> active) {
    var legend = div().flex().itemsCenter().flexWrap().gap(em(.9)).tabularNums();
    for (var trace : traces) {
      var metric = trace.metric();
      var item = span(metric.label()).textColor(metric.color());
      trace.reading(active).ifPresent(sample -> item.text("  " + metric.reading(sample.value())));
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
    if (active.isEmpty()) {
      return frame.layout(svg);
    }
    var markers = new ArrayList<IntoElement>(traces.size());
    for (var trace : traces) {
      var metric = trace.metric();
      trace
          .reading(active)
          .ifPresent(sample ->
              markers.add(
                  plot.marker(sample, metric)
                      .inlineSize(px(10))
                      .blockSize(px(10))
                      .rounded(trace.comparison() ? zero() : pct(50))
                      .bg(metric.color())
                      .border(Border.solid(px(2), CssColor.currentColor()))));
    }
    return frame.layout(svg, markers.toArray(IntoElement[]::new));
  }
}
