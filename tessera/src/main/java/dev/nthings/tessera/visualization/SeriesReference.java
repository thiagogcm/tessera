package dev.nthings.tessera.visualization;

import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.Optional;
import java.util.function.Predicate;

/// Project an equal-duration period onto a displayed window. Readings and links retain their
/// original timestamps. The translation uses offsets so distant epochs cannot overflow.
public record SeriesReference<T>(TimeSeries<T> source, TimeWindow window) {
  public SeriesReference {
    if (source.window().duration() != window.duration()) {
      throw new IllegalArgumentException("Compare windows of equal duration");
    }
  }

  /// The source time even when the report itself is missing.
  public long sourceTime(long time) {
    if (!window.contains(time)) {
      throw new IllegalArgumentException("Time outside the displayed window");
    }
    return source.window().start() + (time - window.start());
  }

  public Optional<Sample<T>> at(long time) {
    return window.contains(time) ? source.at(sourceTime(time)) : Optional.empty();
  }

  public SeriesReference<T> filter(Predicate<? super T> keep) {
    return new SeriesReference<>(source.filter(keep), window);
  }
}
