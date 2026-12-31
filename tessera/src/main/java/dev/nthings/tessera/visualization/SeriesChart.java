package dev.nthings.tessera.visualization;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.internal.authoring.AuthoringAccess;
import dev.nthings.tessera.internal.diagnostic.SourceCapture;
import dev.nthings.tessera.internal.diagnostic.SourceProvenance;
import dev.nthings.tessera.visualization.SeriesMetric.Trace;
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
  private final List<Layer<T>> traces = new ArrayList<>();

  private record Layer<T>(SeriesPlot<T> geometry, Trace<T> trace) {
    Optional<Sample<T>> reading(Optional<? extends Sample<?>> active) {
      return active.flatMap(sample ->
          trace.reference().isPresent()
              ? trace.reference().orElseThrow().at(sample.time())
              : geometry.series().at(sample.time()));
    }
  }

  SeriesChart(SeriesPlot<T> plot, PlotFrame frame, String title, CssColor grid) {
    this.plot = plot;
    this.frame = frame;
    this.title = title;
    surface = frame.svg(title, grid);
    if (SourceProvenance.current() instanceof SourceCapture.Tracking tracking) {
      var data = AuthoringAccess.get().tag(surface);
      var dimensions = tracking.dimensions(plot);
      if (data.source != null && dimensions != null) {
        data.source = SourceProvenance.withDimensions(data.source, dimensions);
      }
    }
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
  public SeriesChart<T> line(Trace<T> trace) {
    return line(trace, _ -> {});
  }

  public SeriesChart<T> line(Trace<T> trace, Consumer<TagElement> refine) {
    return draw(trace, false, refine);
  }

  /// Hold the previous observation until the next, respecting the plot's gap limit.
  public SeriesChart<T> step(Trace<T> trace) {
    return step(trace, _ -> {});
  }

  public SeriesChart<T> step(Trace<T> trace, Consumer<TagElement> refine) {
    return draw(trace, true, refine);
  }

  private SeriesChart<T> draw(Trace<T> trace, boolean step, Consumer<TagElement> refine) {
    var geometry =
        trace
            .reference()
            .map(period -> {
              if (!period.window().equals(plot.window())) {
                throw new IllegalArgumentException(
                    "Project the reference onto this chart's window");
              }
              // Equal durations project identically. Draw directly in source time without copying
              // samples.
              return new SeriesPlot<>(
                  period.source(), plot.scale(), plot.width(), plot.height(), plot.maxGap());
            })
            .orElse(plot);
    var path = step ? geometry.step(trace.metric()) : geometry.line(trace.metric());
    path.stroke(trace.color())
        .strokeWidth(px(2))
        .on(Media.FORCED_COLORS, s -> s.stroke(CssColor.currentColor()));
    if (trace.reference().isPresent()) {
      path.strokeDashes(2, 5);
    }
    refine.accept(path);
    traces.add(new Layer<>(geometry, trace));
    return layer(path);
  }

  /// Only the position of the active sample is used. It can come from [TimeSeries#align]. The
  /// legend can be placed in a heading, beside the plot or outside the card. With no active
  /// observation it still identifies the measurements.
  public TagElement legend(Optional<? extends Sample<?>> active) {
    var legend = div().flex().itemsCenter().flexWrap().gap(em(.9)).tabularNums();
    for (var layer : traces) {
      var appearance = layer.trace();
      var item = span(appearance.label()).textColor(appearance.color());
      layer
          .reading(active)
          .ifPresent(sample -> item.text("  " + appearance.metric().reading(sample.value())));
      legend.child(item);
    }
    return legend;
  }

  /// A static chart with axes and no cursor. Place [#legend] separately.
  public TagElement layout() {
    return layout(Optional.empty());
  }

  /// Mark an observation on a static chart, including in the HTML fallback of a live view.
  public TagElement layout(Optional<? extends Sample<?>> active) {
    return layout(active, svg -> svg);
  }

  /// Overlay an HTML marker for each measurement. The callback receives a fresh SVG host, so adding
  /// a guide or binding a cursor to it leaves the prepared surface untouched.
  public TagElement layout(
      Optional<? extends Sample<?>> active, Function<TagElement, IntoElement> bind) {
    var svg = bind.apply(surface.copy());
    if (active.isEmpty()) {
      return frame.layout(svg);
    }
    var markers = new ArrayList<IntoElement>(traces.size());
    for (var layer : traces) {
      var appearance = layer.trace();
      layer
          .reading(active)
          .ifPresent(sample ->
              markers.add(
                  layer
                      .geometry()
                      .marker(sample, appearance.metric())
                      .inlineSize(px(10))
                      .blockSize(px(10))
                      .rounded(appearance.reference().isPresent() ? zero() : pct(50))
                      .bg(appearance.color())
                      .border(Border.solid(px(2), CssColor.currentColor()))));
    }
    return frame.layout(svg, markers.toArray(IntoElement[]::new));
  }
}
