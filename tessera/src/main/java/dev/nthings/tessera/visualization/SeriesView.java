package dev.nthings.tessera.visualization;

import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.Objects;
import java.util.Optional;

/// A live chart and its inspector. Feed snapshots to [#update] on the UI thread. Navigation and
/// pinning freeze the visible history, while producers continue replacing the latest snapshot. The
/// view keeps the latest and displayed snapshots, one slice sharing their samples and an
/// independent pin.
public final class SeriesView<T> implements TimeNavigation {
  private TimeSeries<T> latest;
  private TimeSeries<T> displayed;
  private TimeViewport viewport;
  private TimeSeries<T> visible;
  private boolean following = true;
  private Optional<Sample<T>> pinned = Optional.empty();

  public SeriesView(TimeSeries<T> initial) {
    latest = initial;
    displayed = initial;
    visible = initial;
    viewport = TimeViewport.full(initial.window());
  }

  public void update(TimeSeries<T> next) {
    latest = Objects.requireNonNull(next);
    if (following && displayed != next) {
      follow();
    }
  }

  public boolean following() {
    return following;
  }

  public void pause() {
    following = false;
  }

  /// Return to the current full horizon. An older selection remains available to the inspector.
  public void follow() {
    following = true;
    displayed = latest;
    visible = latest;
    viewport = TimeViewport.full(displayed.window());
  }

  @Override
  public TimeViewport viewport() {
    return viewport;
  }

  /// Synchronize every detail plot, keeping the overview fixed until [#follow].
  @Override
  public void navigate(TimeViewport next) {
    if (!displayed.window().equals(next.domain())) {
      throw new IllegalArgumentException("Navigate within the displayed snapshot");
    }
    pause();
    if (!next.equals(viewport)) {
      visible = displayed.slice(next.window());
      viewport = next;
    }
  }

  public TimeSeries<T> overview() {
    return displayed;
  }

  public TimeSeries<T> visible() {
    return visible;
  }

  public void pin(Sample<T> sample) {
    pinned = Optional.of(sample);
    pause();
  }

  public Optional<Sample<T>> pinned() {
    return pinned;
  }

  public void unpin() {
    pinned = Optional.empty();
  }
}
