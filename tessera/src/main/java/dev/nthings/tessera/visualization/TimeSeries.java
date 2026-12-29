package dev.nthings.tessera.visualization;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

/// An ordered snapshot in integer time units. Choose one tick per bucket for regular data or give
/// [SeriesPlot] a maximum gap in those units for irregular observations. Absent ticks are gaps. A
/// reported zero is a sample. Values should be immutable.
public record TimeSeries<T>(TimeWindow window, List<Sample<T>> samples) {
  public record Sample<T>(long time, T value) {
    public Sample {
      Objects.requireNonNull(value);
    }
  }

  public TimeSeries {
    Objects.requireNonNull(window);
    samples = List.copyOf(samples);
    long previous = window.start();
    for (int i = 0; i < samples.size(); i++) {
      long time = samples.get(i).time();
      if (!window.contains(time) || (i > 0 && time <= previous)) {
        throw new IllegalArgumentException(
            "Expected increasing ticks within the window at " + time);
      }
      previous = time;
    }
  }

  private int lowerBound(long time) {
    int low = 0;
    int high = samples.size();
    while (low < high) {
      int mid = (low + high) >>> 1;
      if (samples.get(mid).time() < time) {
        low = mid + 1;
      } else {
        high = mid;
      }
    }
    return low;
  }

  /// Exact lookup for linked views. Never substitute a neighbor for a missing observation.
  public Optional<Sample<T>> at(long time) {
    int i = lowerBound(time);
    return i < samples.size() && samples.get(i).time() == time
        ? Optional.of(samples.get(i))
        : Optional.empty();
  }

  public Optional<Sample<T>> latest() {
    return samples.isEmpty() ? Optional.empty() : Optional.of(samples.getLast());
  }

  /// Nearest observed tick in logarithmic time. An exact tie goes to the earlier observation.
  public Optional<Sample<T>> nearest(long time) {
    if (samples.isEmpty()) {
      return Optional.empty();
    }
    int i = lowerBound(time);
    if (i == samples.size()
        || (i > 0 && time - samples.get(i - 1).time() <= samples.get(i).time() - time)) {
      i--;
    }
    return Optional.of(samples.get(i));
  }

  /// Move to the next observation in the indicated direction, skipping gaps.
  public Optional<Sample<T>> step(long time, int direction) {
    if (direction != 1 && direction != -1) {
      throw new IllegalArgumentException("Step by -1 or 1");
    }
    int i = lowerBound(time);
    if (direction < 0) {
      i--;
    } else if (i < samples.size() && samples.get(i).time() == time) {
      i++;
    }
    return i >= 0 && i < samples.size() ? Optional.of(samples.get(i)) : Optional.empty();
  }

  /// Project reported values onto another measurement without filling gaps or moving the axes.
  public <R> TimeSeries<R> map(Function<T, R> projection) {
    return new TimeSeries<>(
        window,
        samples.stream().map(s -> new Sample<>(s.time(), projection.apply(s.value()))).toList());
  }

  /// Retain matching ticks on the original axis. For example, omit ticks with undefined percentiles
  /// from a latency plot while keeping their zero counts in the traffic series.
  public TimeSeries<T> filter(Predicate<? super T> keep) {
    var retained = samples.stream().filter(s -> keep.test(s.value())).toList();
    return retained.size() == samples.size() ? this : new TimeSeries<>(window, retained);
  }

  /// Keep the requested axis limits, including gaps at either end.
  public TimeSeries<T> slice(TimeWindow range) {
    if (window.equals(range)) {
      return this;
    }
    checkRange(range);
    int end = lowerBound(range.end());
    if (end < samples.size() && samples.get(end).time() == range.end()) {
      end++;
    }
    return new TimeSeries<>(range, samples.subList(lowerBound(range.start()), end));
  }

  /// The equally long period immediately before a selection of integer buckets. For example,
  /// seconds 37 through 39 follow seconds 34 through 36. Returns empty if the earlier window
  /// extends beyond retention. A retained window may itself have gaps or no reports at all. As with
  /// [#slice], the selection must be within this snapshot.
  public Optional<TimeSeries<T>> previous(TimeWindow selection) {
    checkRange(selection);
    // Compare offsets before subtracting so even the first representable tick is safe.
    if (selection.start() - window.start() <= selection.duration()) {
      return Optional.empty();
    }
    long end = selection.start() - 1;
    return Optional.of(slice(new TimeWindow(end - selection.duration(), end)));
  }

  private void checkRange(TimeWindow range) {
    if (range.start() < window.start() || range.end() > window.end()) {
      throw new IllegalArgumentException("Choose a range inside the snapshot");
    }
  }

  /// Translate timestamps by their exact offsets from the start of this window. The target must
  /// have the same duration. Use [#at] on the result to compare a tick without bridging gaps. Keep
  /// the original series for labels and links back to the earlier period.
  public TimeSeries<T> alignTo(TimeWindow target) {
    if (window.equals(target)) {
      return this;
    }
    if (target.duration() != window.duration()) {
      throw new IllegalArgumentException("Compare windows of equal duration");
    }
    return new TimeSeries<>(
        target,
        samples.stream()
            .map(s -> new Sample<>(target.start() + (s.time() - window.start()), s.value()))
            .toList());
  }
}
