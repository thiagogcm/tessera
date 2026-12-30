package dev.nthings.tessera.visualization;

import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

/// A time series on an explicit grid. The window endpoints and all reports must lie on that grid.
/// For one-second reports timestamped in milliseconds use `data.regular(1000)`. Times always retain
/// their original units, including across gaps.
public record RegularSeries<T>(TimeSeries<T> series, long step) {
  public RegularSeries {
    var window = series.window();
    if (step <= 0 || window.duration() % step != 0) {
      throw new IllegalArgumentException("Choose a positive step dividing the window");
    }
    if (step > 1) {
      for (var sample : series.samples()) {
        if ((sample.time() - window.start()) % step != 0) {
          throw new IllegalArgumentException("Off-grid report at " + sample.time());
        }
      }
    }
  }

  public TimeWindow window() {
    return series.window();
  }

  /// Change the measurement without losing the reporting grid.
  public <R> RegularSeries<R> map(Function<T, R> projection) {
    return series.map(projection).regular(step);
  }

  /// Keep the original buckets, leaving gaps where reports are removed.
  public RegularSeries<T> filter(Predicate<? super T> keep) {
    var retained = series.filter(keep);
    return retained == series ? this : retained.regular(step);
  }

  /// Keep an aligned interval including its two endpoints.
  public RegularSeries<T> slice(TimeWindow selected) {
    checkGrid(selected);
    return selected.equals(window()) ? this : series.slice(selected).regular(step);
  }

  /// Link a live series to a brush and native range inputs. Incoming snapshots keep this step.
  public SeriesView<T> view() {
    return new SeriesView<>(this);
  }

  TimeViewport viewport() {
    return new TimeViewport(series.window(), series.window(), step);
  }

  /// Count both endpoints and any missing reports.
  public long bucketCount() {
    return Math.incrementExact(series.window().duration() / step);
  }

  private void checkGrid(TimeWindow selected) {
    var window = series.window();
    if (!window.contains(selected.start())
        || !window.contains(selected.end())
        || (selected.start() - window.start()) % step != 0
        || selected.duration() % step != 0) {
      throw new IllegalArgumentException("Select whole buckets inside the series");
    }
  }

  /// The preceding equal number of buckets. An unavailable period differs from an empty one.
  public Optional<SeriesReference<T>> previous(TimeWindow selected) {
    checkGrid(selected);
    if (selected.start() - window().start() <= selected.duration()) {
      return Optional.empty();
    }
    long end = selected.start() - step;
    var source = series.slice(new TimeWindow(end - selected.duration(), end));
    return Optional.of(new SeriesReference<>(source, selected));
  }
}
