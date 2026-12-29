package dev.nthings.tessera.visualization;

import dev.nthings.tessera.components.Icon;
import dev.nthings.tessera.core.TagElement;
import java.util.List;
import java.util.Optional;

/// Shared coordinates for time-based drawings and picking. All SVG layers use the same zero-based
/// viewBox. Compose ordinary SVG children in paint order, or add axes with [PlotFrame].
public interface TimePlot {
  TimeWindow window();

  int width();

  int height();

  default TagElement svg(String label) {
    return PlotFrame.surface(width(), height(), label);
  }

  /// Add axes with the same dimensions as this projection.
  default PlotFrame frame(List<? extends Tick<?>> horizontal, List<? extends Tick<?>> vertical) {
    return new PlotFrame(width(), height(), horizontal, vertical);
  }

  default double x(long time) {
    return width() * window().fraction(time);
  }

  /// Clamped inverse of [#x] in local SVG units.
  default long timeAt(double x) {
    return window().timeAt(x / width());
  }

  /// A vertical guide. Check [TimeWindow#contains] before marking an independent pin.
  default TagElement rule(long time) {
    double at = x(time);
    return Icon.line(at, 0, at, height()).nonScalingStroke();
  }

  /// Visible part of a selection or annotation. A disjoint range paints nothing.
  default Optional<TagElement> range(TimeWindow range) {
    return window()
        .clip(range)
        .map(mark -> Icon.rect(mark.offset() * width(), 0, mark.length() * width(), height(), 0));
  }
}
