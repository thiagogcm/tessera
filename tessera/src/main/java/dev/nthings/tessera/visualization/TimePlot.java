package dev.nthings.tessera.visualization;

import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.tessera.components.Icon;
import dev.nthings.tessera.core.Elements;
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

  /// A non-interactive HTML anchor along the guide at a visible time. Place it alongside the SVG in
  /// [PlotFrame#layout], before the content that calls [TagElement#anchoredTo]. The browser keeps
  /// the anchor aligned through scrolling and resizing.
  default TagElement timeAnchor(long time) {
    if (!window().contains(time)) {
      throw new IllegalArgumentException("Choose a time inside the plot");
    }
    return Elements.span()
        .attr("dir", "ltr")
        .ariaHidden(true)
        .absolute()
        .pointerEventsNone()
        .anchor()
        .insetBlockStart(zero())
        .blockSize(pct(100))
        .inlineSize(zero())
        .live(s -> s.insetInlineStart(pct(100 * window().fraction(time))));
  }

  /// Visible part of a selection or annotation. A disjoint range paints nothing.
  default Optional<TagElement> range(TimeWindow range) {
    return window().clip(range).map(this::band);
  }

  /// Project a data annotation onto this plot. Style the returned line for an instant or rectangle
  /// for a span. Offscreen events disappear, including points beyond either edge. Use the original
  /// interval and payload for the timestamp, source and text in an accompanying table.
  default Optional<TagElement> annotation(Interval<?> event) {
    return window()
        .clip(event)
        .map(mark -> event.duration() == 0 ? rule(event.start()) : band(mark));
  }

  private TagElement band(TimeWindow.Mark mark) {
    return Icon.rect(mark.offset() * width(), 0, mark.length() * width(), height(), 0);
  }
}
