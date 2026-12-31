package dev.nthings.tessera.visualization;

import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.TagElement;
import java.util.List;
import java.util.Optional;
import java.util.function.LongFunction;

/// An increasing time domain in integer units. Subtracts the origin before converting to floating
/// point, so short intervals survive large epoch timestamps. For empty data or a single instant
/// choose an explicit nonempty window in the application's units.
public record TimeWindow(long start, long end) {
  public TimeWindow {
    if (end <= start || end - start <= 0) {
      throw new IllegalArgumentException(
          "Invalid time window ["
              + start
              + ", "
              + end
              + "], expected a positive duration that fits in a long");
    }
  }

  public long duration() {
    return end - start;
  }

  public boolean contains(long time) {
    return time >= start && time <= end;
  }

  boolean contains(TimeWindow range) {
    return start <= range.start && range.end <= end;
  }

  /// Divides the window in integer units. Includes the endpoints and at most one tick per instant.
  /// Even near a long limit the intermediate product and the absolute time fit.
  public List<Tick<Long>> ticks(int divisions, LongFunction<String> label) {
    return Tick.divide(
        divisions,
        i ->
            start
                + duration() / divisions * i
                + (duration() % divisions * i + divisions / 2) / divisions,
        this::fraction,
        label::apply);
  }

  /// Clamped position between 0 and 1.
  public double fraction(long time) {
    if (time <= start) {
      return 0;
    }
    if (time >= end) {
      return 1;
    }
    return (double) (time - start) / (end - start);
  }

  /// Nearest integer time at a normalized position. Out-of-bounds drags stop at either end.
  /// Interior positions have double precision relative to the window.
  public long timeAt(double fraction) {
    if (!Double.isFinite(fraction)) {
      throw new IllegalArgumentException("Expected a finite position");
    }
    if (fraction <= 0) {
      return start;
    }
    if (fraction >= 1) {
      return end;
    }
    return start + Math.min(end - start, Math.round(fraction * (end - start)));
  }

  /// Normalized visible geometry. A point has zero length. Give it a separate minimum paint size
  /// and keep the original interval for accessible labels and inspection.
  public record Mark(double offset, double length) {
    /// A horizontal HTML bar. Keep at least one pixel visible for points, even at the right edge.
    public TagElement bar() {
      // SVG coordinates increase to the right even in an RTL document. Give the trailing
      // margin the remaining space so the containing block cannot reverse the offset.
      return Elements.span()
          .attr("dir", "ltr")
          .block()
          .me(auto())
          .minInlineSize(px(1))
          .live(s ->
              s.ms(min(pct(100 * offset), pct(100).minus(px(1)))).inlineSize(pct(100 * length)));
    }
  }

  /// Positive intervals must overlap the window. Points at either endpoint are visible.
  public Optional<Mark> clip(Interval<?> row) {
    return clip(row.start(), row.end());
  }

  /// Project a detail window on its overview, even for a nonzero origin.
  public Optional<Mark> clip(TimeWindow range) {
    return clip(range.start(), range.end());
  }

  private Optional<Mark> clip(long from, long to) {
    long left = Math.max(start, from);
    long right = Math.min(end, to);
    if (left > right || (left == right && from != to)) {
      return Optional.empty();
    }
    return Optional.of(new Mark(fraction(left), (double) (right - left) / (end - start)));
  }
}
