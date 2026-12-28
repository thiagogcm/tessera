package dev.nthings.tessera.visualization;

/// An interval in caller-defined integer units. Use a stable application key across snapshots.
/// Equal endpoints denote a point. Durations must fit in a signed long.
public record Interval<T>(String key, long start, long end, T value) {
  public Interval {
    if (key.isBlank()) {
      throw new IllegalArgumentException("Give each interval a nonblank key");
    }
    if (end < start || end - start < 0) {
      throw new IllegalArgumentException(
          "Invalid interval "
              + key
              + " ["
              + start
              + ", "
              + end
              + "], expected a nonnegative duration that fits in a long");
    }
  }

  public long duration() {
    return end - start;
  }
}
