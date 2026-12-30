package dev.nthings.tessera.visualization;

import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.BinaryOperator;
import org.jspecify.annotations.Nullable;

/// Retains the last N reporting buckets, including gaps. Supply a pure function to fold
/// observations from the same tick into one immutable value. Capture a snapshot under the same lock
/// as writes when sharing a series across threads. No timers or wall-clock units are implied.
public final class RollingSeries<T> {
  private final long horizon;
  private final long step;
  private final BinaryOperator<T> combine;
  private final TreeMap<Long, Sample<T>> buckets = new TreeMap<>();
  private @Nullable RegularSeries<T> snapshot;
  private long latest = Long.MIN_VALUE;

  /// Set the distance between adjacent reports once, in timestamp units. The first observation or
  /// snapshot anchors the grid. Use aligned times for both writes and clock advances.
  public RollingSeries(int capacity, long step, BinaryOperator<T> combine) {
    if (capacity < 2 || step <= 0 || step > Long.MAX_VALUE / (capacity - 1L)) {
      throw new IllegalArgumentException(
          "Choose at least two buckets and a positive step that fits the horizon");
    }
    this.step = step;
    horizon = (capacity - 1L) * step;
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
  public RegularSeries<T> snapshot(long now) {
    long first = advance(now);
    if (snapshot == null) {
      snapshot =
          new TimeSeries<>(new TimeWindow(first, latest), List.copyOf(buckets.values()))
              .regular(step);
    }
    return snapshot;
  }

  private long advance(long time) {
    if (latest != Long.MIN_VALUE && Math.floorMod(time, step) != Math.floorMod(latest, step)) {
      throw new IllegalArgumentException("Off-grid time " + time);
    }
    long next = Math.max(latest, time);
    if (next < Long.MIN_VALUE + horizon) {
      throw new IllegalArgumentException("The start of this history would precede Long.MIN_VALUE");
    }
    long first = next - horizon;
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
