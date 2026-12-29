package dev.nthings.tessera.visualization;

import java.util.Objects;

/// The latest and displayed snapshots of a time series. Navigation freezes the displayed snapshot
/// while producers keep replacing the latest one. [#follow] resumes live updates. Keep application
/// selections separately with the filters or metadata that identify them.
public final class SeriesView<T> implements TimeNavigation {
  private TimeSeries<T> latest;
  private TimeSeries<T> displayed;
  private TimeViewport viewport;
  private TimeSeries<T> visible;
  private boolean following = true;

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

  /// Return to the current full horizon.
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
}
