package dev.nthings.tessera.visualization;

import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.Optional;

/// A live chart and its inspector. Feed snapshots to [#update] on the UI thread. Navigation and
/// pinning freeze the visible history, while producers continue replacing the latest snapshot. The
/// view retains at most two snapshots and one independently pinned observation.
public final class SeriesView<T> {
  private TimeSeries<T> latest;
  private TimeSeries<T> displayed;
  private TimeViewport viewport;
  private boolean following = true;
  private Optional<Sample<T>> pinned = Optional.empty();

  public SeriesView(TimeSeries<T> initial) {
    latest = initial;
    displayed = initial;
    viewport = TimeViewport.full(initial.window());
  }

  public void update(TimeSeries<T> next) {
    latest = next;
    if (following) {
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
    viewport = TimeViewport.full(displayed.window());
  }

  public TimeViewport viewport() {
    return viewport;
  }

  /// Synchronize every detail plot, keeping the overview fixed until [#follow].
  public void navigate(TimeViewport next) {
    if (!displayed.window().equals(next.domain())) {
      throw new IllegalArgumentException("Navigate within the displayed snapshot");
    }
    pause();
    viewport = next;
  }

  public TimeSeries<T> overview() {
    return displayed;
  }

  public TimeSeries<T> visible() {
    return displayed.slice(viewport.window());
  }

  public void pin(Sample<T> sample) {
    pause();
    pinned = Optional.of(sample);
  }

  public Optional<Sample<T>> pinned() {
    return pinned;
  }

  public void unpin() {
    pinned = Optional.empty();
  }
}
