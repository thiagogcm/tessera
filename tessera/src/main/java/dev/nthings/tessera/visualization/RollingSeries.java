package dev.nthings.tessera.visualization;

import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.BinaryOperator;
import org.jspecify.annotations.Nullable;

/// Retains the last N ticks, including gaps. Supply a pure function to fold observations from the
/// same tick into one immutable value. Capture a snapshot under the same lock as writes when
/// sharing a series across threads. No timers or wall-clock units are implied.
public final class RollingSeries<T> {
  private final int capacity;
  private final BinaryOperator<T> combine;
  private final TreeMap<Long, Sample<T>> buckets = new TreeMap<>();
  private @Nullable TimeSeries<T> snapshot;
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
    buckets.compute(
        time,
        (_, previous) ->
            new Sample<>(time, previous == null ? value : combine.apply(previous.value(), value)));
    snapshot = null;
    return true;
  }

  /// Read one retained bucket without advancing the clock or building a snapshot.
  public Optional<Sample<T>> at(long time) {
    return Optional.ofNullable(buckets.get(time));
  }

  /// Advance even during silence. A clock reading behind the newest observation cannot rewind the
  /// stream. The returned snapshot stays valid after subsequent writes and eviction.
  public TimeSeries<T> snapshot(long now) {
    long first = advance(now);
    if (snapshot == null) {
      snapshot = new TimeSeries<>(new TimeWindow(first, latest), List.copyOf(buckets.values()));
    }
    return snapshot;
  }

  private long advance(long time) {
    long next = Math.max(latest, time);
    if (next < Long.MIN_VALUE + (capacity - 1L)) {
      throw new IllegalArgumentException("The start of this history would precede Long.MIN_VALUE");
    }
    long first = next - (capacity - 1L);
    if (next > latest) {
      latest = next;
      snapshot = null;
      while (!buckets.isEmpty() && buckets.firstKey() < first) {
        buckets.pollFirstEntry();
      }
    }
    return first;
  }
}
