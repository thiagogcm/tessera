package dev.nthings.tessera.visualization;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

/// An ordered snapshot in integer time units. Use [#regular] for a fixed reporting interval or give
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

  /// The reports at a common offset, each with its original timestamp. At least one is present.
  public record Aligned<T>(Optional<Sample<T>> current, Optional<Sample<T>> reference) {
    public Aligned {
      if (current.isEmpty() && reference.isEmpty()) {
        throw new IllegalArgumentException("A comparison needs at least one report");
      }
    }
  }

  /// One row per observed offset in either period, for a linked cursor or table. Use the returned
  /// sample's time for navigation and the nested reports for readings or drill-down. A reference
  /// outside retention contributes no observations. Summarize the periods separately.
  public TimeSeries<Aligned<T>> align(Optional<SeriesReference<T>> reference) {
    if (reference.isPresent() && !reference.orElseThrow().window().equals(window)) {
      throw new IllegalArgumentException("Align the reference with the displayed window");
    }
    var earlier = reference.map(SeriesReference::source);
    var baseline = earlier.map(TimeSeries::samples).orElse(List.of());
    long origin = earlier.map(s -> s.window().start()).orElse(0L);
    var rows = new ArrayList<Sample<Aligned<T>>>(Math.max(samples.size(), baseline.size()));
    int i = 0;
    int j = 0;
    // Compare offsets, never the distance between epochs. Even Long.MAX_VALUE can be a tick.
    while (i < samples.size() || j < baseline.size()) {
      long current = i < samples.size() ? samples.get(i).time() - window.start() : Long.MAX_VALUE;
      long previous = j < baseline.size() ? baseline.get(j).time() - origin : Long.MAX_VALUE;
      var at = Math.min(current, previous);
      var pair =
          new Aligned<T>(
              i < samples.size() && current == at
                  ? Optional.of(samples.get(i++))
                  : Optional.empty(),
              j < baseline.size() && previous == at
                  ? Optional.of(baseline.get(j++))
                  : Optional.empty());
      rows.add(new Sample<>(window.start() + at, pair));
    }
    return new TimeSeries<>(window, rows);
  }

  /// Declare the spacing of regular reports. Absent samples remain gaps.
  public RegularSeries<T> regular(long step) {
    return new RegularSeries<>(this, step);
  }

  private void checkRange(TimeWindow range) {
    if (range.start() < window.start() || range.end() > window.end()) {
      throw new IllegalArgumentException("Choose a range inside the snapshot");
    }
  }
}
