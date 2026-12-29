package dev.nthings.tessera.visualization;

import dev.nthings.tessera.components.Icon;
import dev.nthings.tessera.core.TagElement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/// One row per interval, in series order. Projection and hit testing share SVG user units. Clipping
/// never removes a lane. A point or sub-unit interval occupies one unit, including at the right
/// edge. Keep the plot with the snapshot while only the selection changes.
public final class IntervalPlot<T> implements TimePlot {
  /// Painted rectangle with the original interval and its unmodified duration.
  public record Bar<T>(Interval<T> row, double x, double y, double width, double height) {
    public TagElement rect() {
      return Icon.rect(x, y, width, height, 0);
    }
  }

  private final TimeWindow window;
  private final int width;
  private final int pitch;
  private final int height;
  private final List<Bar<T>> bars;
  private final List<@Nullable Bar<T>> lanes;

  public IntervalPlot(IntervalSeries<T> series, TimeWindow window, int width, int rowHeight) {
    if (width < 1 || rowHeight < 2) {
      throw new IllegalArgumentException(
          "Use a positive plot width and at least two units per row");
    }
    this.window = window;
    this.width = width;
    pitch = rowHeight;
    height = Math.multiplyExact(Math.max(1, series.rows().size()), pitch);
    lanes = new ArrayList<>(series.rows().size());
    var visible = new ArrayList<Bar<T>>();
    for (var row : series.rows()) {
      var clipped = window.clip(row);
      if (clipped.isEmpty()) {
        lanes.add(null);
        continue;
      }
      var mark = clipped.orElseThrow();
      double length = Math.clamp(width * mark.length(), 1, width);
      double x = Math.min(width - length, width * mark.offset());
      var bar = new Bar<>(row, x, (lanes.size() + .125) * pitch, length, pitch * .75);
      lanes.add(bar);
      visible.add(bar);
    }
    bars = List.copyOf(visible);
  }

  public List<Bar<T>> bars() {
    return bars;
  }

  @Override
  public TimeWindow window() {
    return window;
  }

  @Override
  public int width() {
    return width;
  }

  @Override
  public int height() {
    return height;
  }

  /// Pick in constant time. The vertical gap belongs to the nearest lane.
  public Optional<Interval<T>> pick(double x, double y) {
    if (!(x >= 0 && x <= width && y >= 0 && y < height) || lanes.isEmpty()) {
      return Optional.empty();
    }
    var bar = lanes.get((int) (y / pitch));
    return bar != null && x >= bar.x() && x <= bar.x() + bar.width()
        ? Optional.of(bar.row())
        : Optional.empty();
  }
}
