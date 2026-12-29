package dev.nthings.tessera.visualization;

import java.util.Objects;
import java.util.TreeMap;
import java.util.function.BinaryOperator;

/// Retains the last N ticks, including gaps. Supply a pure function to fold observations from the
/// same tick into one immutable value. Capture a snapshot under the same lock as writes when
/// sharing a series across threads. No timers or wall-clock units are implied.
public final class RollingSeries<T> {
  private final int capacity;
  private final BinaryOperator<T> combine;
  private final TreeMap<Long, T> buckets = new TreeMap<>();
  private long latest = Long.MIN_VALUE;

  public RollingSeries(int capacity, BinaryOperator<T> combine) {
    if (capacity < 2) {
      throw new IllegalArgumentException("Keep at least two ticks for a time axis");
    }
    this.capacity = capacity;
    this.combine = Objects.requireNonNull(combine);
  }

  /// Accept late observations still inside the horizon. Returns false for expired data.
  public boolean add(long time, T value) {
    Objects.requireNonNull(value);
    if (time < advance(time)) {
      return false;
    }
    buckets.merge(time, value, (a, b) -> Objects.requireNonNull(combine.apply(a, b)));
    return true;
  }

  /// Advance even during silence. A clock reading behind the newest observation cannot rewind the
  /// stream. The returned snapshot stays valid after subsequent writes and eviction.
  public TimeSeries<T> snapshot(long now) {
    long first = advance(now);
    var samples =
        buckets.entrySet().stream()
            .map(e -> new TimeSeries.Sample<>(e.getKey(), e.getValue()))
            .toList();
    return new TimeSeries<>(new TimeWindow(first, latest), samples);
  }

  private long advance(long time) {
    long next = Math.max(latest, time);
    if (next < Long.MIN_VALUE + (capacity - 1L)) {
      throw new IllegalArgumentException("The start of this history would precede Long.MIN_VALUE");
    }
    long first = next - (capacity - 1L);
    if (next > latest) {
      latest = next;
      buckets.headMap(first).clear();
    }
    return first;
  }
}
