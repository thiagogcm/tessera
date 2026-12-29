package dev.nthings.tessera.visualization;

import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.Optional;

/// A time plot with one navigable observation per reported tick. The plot owns the horizontal
/// picking policy. A line can snap to a nearby report while a heatmap leaves a missing column
/// unselectable. Keyboard navigation uses the same reported series.
public interface SamplePlot<T> extends TimePlot {
  TimeSeries<T> series();

  @Override
  default TimeWindow window() {
    return series().window();
  }

  /// Pick in local SVG units. Outside the horizontal axis, return empty.
  default Optional<Sample<T>> pick(double x) {
    return pick(x, series());
  }

  /// Apply the plot's picking policy to a shared navigation series on the same time axis.
  <R> Optional<Sample<R>> pick(double x, TimeSeries<R> reports);
}
