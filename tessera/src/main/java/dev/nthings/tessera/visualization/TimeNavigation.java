package dev.nthings.tessera.visualization;

/// The shared range for a set of controls. Read [#viewport] at input time, even when the screen has
/// not painted a previous edit yet. Use [#full] for a fixed domain or [SeriesView] for live data.
public interface TimeNavigation {
  TimeViewport viewport();

  /// Commit synchronously. A replacement must belong to the current domain. Repeating the current
  /// viewport changes nothing.
  void navigate(TimeViewport next);

  static TimeNavigation full(TimeWindow domain) {
    return new TimeNavigation() {
      private TimeViewport current = TimeViewport.full(domain);

      @Override
      public TimeViewport viewport() {
        return current;
      }

      @Override
      public void navigate(TimeViewport next) {
        if (!domain.equals(next.domain()) || next.step() != current.step()) {
          throw new IllegalArgumentException("Navigate within the fixed domain");
        }
        current = next;
      }
    };
  }
}
