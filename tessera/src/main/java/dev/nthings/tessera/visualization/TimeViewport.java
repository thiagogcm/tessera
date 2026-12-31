package dev.nthings.tessera.visualization;

import java.util.Optional;

/// A fixed overview and its visible detail. Navigation never changes the source data. Pan by bucket
/// count or elapsed time, zoom around a position on the visible axis, brush in overview time. A
/// step greater than one keeps the endpoints on the reporting grid, including across gaps.
public record TimeViewport(TimeWindow domain, TimeWindow window, long step) {
  public TimeViewport {
    if (window.start() < domain.start() || window.end() > domain.end()) {
      throw new IllegalArgumentException("Keep the visible window inside the overview domain");
    }
    if (step <= 0
        || domain.duration() % step != 0
        || window.duration() % step != 0
        || (window.start() - domain.start()) % step != 0) {
      throw new IllegalArgumentException("Keep the window on the reporting grid");
    }
  }

  public static TimeViewport full(TimeWindow domain) {
    return new TimeViewport(domain, domain, 1);
  }

  public TimeViewport reset() {
    return new TimeViewport(domain, domain, step);
  }

  /// The range a drag between two times selects on the reporting grid. Reverse drags work too. A
  /// click or a drag entirely outside the overview selects nothing.
  public Optional<TimeWindow> selection(long first, long last) {
    long a = snap(Math.min(first, last));
    long b = snap(Math.max(first, last));
    return a < b ? Optional.of(new TimeWindow(a, b)) : Optional.empty();
  }

  /// Show the [#selection] of a drag. An empty one leaves the range unchanged.
  public TimeViewport brush(long first, long last) {
    return selection(first, last)
        .map(selected -> new TimeViewport(domain, selected, step))
        .orElse(this);
  }

  // Work relative to the origin, in integers. Even half a step can overflow an epoch value.
  private long snap(long time) {
    long bounded = Math.clamp(time, domain.start(), domain.end());
    long remainder = (bounded - domain.start()) % step;
    return bounded - remainder + (remainder >= step - remainder ? step : 0);
  }

  /// Slide by a whole number of reporting buckets without shrinking the range at either end.
  public TimeViewport panBuckets(long buckets) {
    long shift =
        Math.clamp(
                buckets,
                (domain.start() - window.start()) / step,
                (domain.end() - window.end()) / step)
            * step;
    return shift == 0
        ? this
        : new TimeViewport(
            domain, new TimeWindow(window.start() + shift, window.end() + shift), step);
  }

  /// Slide by a signed duration in timestamp units. Round half steps away from zero so opposite
  /// movements cancel away from the boundaries. Bound first so even Long.MIN_VALUE has a magnitude.
  public TimeViewport panTime(long delta) {
    long distance = Math.clamp(delta, -domain.duration(), domain.duration());
    long magnitude = Math.abs(distance);
    long remainder = magnitude % step;
    long buckets = magnitude / step + (remainder >= step - remainder ? 1 : 0);
    return panBuckets(distance < 0 ? -buckets : buckets);
  }

  /// Center a preset on a report time. Count both endpoints and any gaps on the grid. A preset
  /// larger than the overview shows the full domain, even when the requested duration would
  /// overflow in the source units.
  public TimeViewport centeredBuckets(long time, long buckets) {
    if (buckets < 2) {
      throw new IllegalArgumentException("Choose at least two buckets for a time range");
    }
    return centeredOnGrid(time, Math.min(buckets - 1, domain.duration() / step));
  }

  /// Show a duration around an absolute time. Clamp the window as a whole, preserving its length at
  /// the edges. A duration of 14 spans 15 integer sample positions.
  public TimeViewport centered(long time, long duration) {
    if (duration < 1) {
      throw new IllegalArgumentException("Choose a positive visible duration");
    }
    long end = snap(domain.start() + Math.min(duration, domain.duration()));
    return centeredOnGrid(time, Math.max(1, (end - domain.start()) / step));
  }

  private TimeViewport centeredOnGrid(long time, long intervals) {
    // On a half-step tie snap picks the later report. Put the extra interval before it
    // so centering on the same midpoint cannot advance the range by a report.
    return place(intervals * step, snap(time), Math.ceilDiv(intervals, 2) * step);
  }

  /// A factor of two halves the visible duration. The anchor stays put up to rounding and boundary
  /// clamping. Use 0.5 for the center, or the normalized cursor position.
  public TimeViewport zoom(double factor, double anchor) {
    if (!(factor > 0 && Double.isFinite(factor) && anchor >= 0 && anchor <= 1)) {
      throw new IllegalArgumentException(
          "Zoom needs a positive finite factor and an anchor in [0, 1]");
    }
    if (factor == 1) {
      return this;
    }
    long intervals = window.duration() / step;
    long length = step * Math.clamp(Math.round(intervals / factor), 1, domain.duration() / step);
    return length == window.duration()
        ? this
        : place(length, window.timeAt(anchor), Math.min(length, Math.round(length * anchor)));
  }

  private TimeViewport place(long length, long time, long before) {
    long pivot = time - domain.start();
    long offset = Math.clamp(pivot - before, 0, domain.duration() - length);
    long start = snap(domain.start() + offset);
    return new TimeViewport(domain, new TimeWindow(start, start + length), step);
  }
}
