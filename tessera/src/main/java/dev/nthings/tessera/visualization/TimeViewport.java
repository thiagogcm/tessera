package dev.nthings.tessera.visualization;

/// A fixed overview and its visible detail. Navigation never changes the source data. Pan in
/// integer units, zoom around a position on the visible axis, brush in overview time.
public record TimeViewport(TimeWindow domain, TimeWindow window) {
  public TimeViewport {
    if (window.start() < domain.start() || window.end() > domain.end()) {
      throw new IllegalArgumentException("Keep the visible window inside the overview domain");
    }
  }

  public static TimeViewport full(TimeWindow domain) {
    return new TimeViewport(domain, domain);
  }

  public TimeViewport reset() {
    return full(domain);
  }

  /// Reverse drags work too. A click or a drag entirely outside the overview leaves it unchanged.
  public TimeViewport brush(long first, long last) {
    long a = Math.max(domain.start(), Math.min(first, last));
    long b = Math.min(domain.end(), Math.max(first, last));
    return a < b ? new TimeViewport(domain, new TimeWindow(a, b)) : this;
  }

  /// Slide the window up to either boundary without shrinking it.
  public TimeViewport pan(long delta) {
    long shift = Math.clamp(delta, domain.start() - window.start(), domain.end() - window.end());
    return shift == 0
        ? this
        : new TimeViewport(domain, new TimeWindow(window.start() + shift, window.end() + shift));
  }

  /// Show a duration around an absolute time. Clamp the window as a whole, preserving its length at
  /// the edges. A duration of 14 spans 15 integer sample positions.
  public TimeViewport centered(long time, long duration) {
    if (duration < 1) {
      throw new IllegalArgumentException("Choose a positive visible duration");
    }
    return place(
        Math.min(duration, domain.duration()), Math.clamp(time, domain.start(), domain.end()), .5);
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
    long length = Math.clamp(Math.round(window.duration() / factor), 1, domain.duration());
    return length == window.duration() ? this : place(length, window.timeAt(anchor), anchor);
  }

  private TimeViewport place(long length, long time, double anchor) {
    long pivot = time - domain.start();
    long offset =
        Math.clamp(
            pivot - Math.min(length, Math.round(length * anchor)), 0, domain.duration() - length);
    long start = domain.start() + offset;
    return new TimeViewport(domain, new TimeWindow(start, start + length));
  }
}
