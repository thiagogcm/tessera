package dev.nthings.tessera.visualization;

/// Create with [RegularSeries#view]. Keeps the latest and displayed snapshots of a time series.
/// Navigation freezes the displayed snapshot while producers keep replacing the latest one.
/// [#follow] resumes live updates. Keep application selections separately with the filters or
/// metadata that identify them.
public final class SeriesView<T> implements TimeNavigation {
  private RegularSeries<T> latest;
  private RegularSeries<T> displayed;
  private TimeViewport viewport;
  private RegularSeries<T> visible;
  private boolean following = true;

  SeriesView(RegularSeries<T> initial) {
    latest = initial;
    displayed = initial;
    visible = initial;
    viewport = initial.viewport();
  }

  /// Keep the newest snapshot even while paused. Return true only when the display advances. Reuse
  /// the previous immutable snapshot when nothing changed, as [RollingSeries#snapshot] does. Late
  /// corrections can replace a snapshot without advancing its timestamp.
  public boolean update(TimeSeries<T> next) {
    if (latest.series() == next) {
      return false;
    }
    latest = next.regular(latest.step());
    if (!following) {
      return false;
    }
    follow();
    return true;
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
    viewport = displayed.viewport();
  }

  @Override
  public TimeViewport viewport() {
    return viewport;
  }

  /// Synchronize every detail plot, keeping the overview fixed until [#follow].
  @Override
  public void navigate(TimeViewport next) {
    if (!viewport.domain().equals(next.domain()) || next.step() != viewport.step()) {
      throw new IllegalArgumentException("Navigate within the displayed snapshot");
    }
    pause();
    if (!next.equals(viewport)) {
      visible = displayed.series().slice(next.window()).regular(next.step());
      viewport = next;
    }
  }

  public RegularSeries<T> overview() {
    return displayed;
  }

  public RegularSeries<T> visible() {
    return visible;
  }
}
