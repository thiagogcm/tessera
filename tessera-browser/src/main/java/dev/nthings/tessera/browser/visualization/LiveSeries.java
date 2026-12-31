package dev.nthings.tessera.browser.visualization;

import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.visualization.RegularSeries;
import dev.nthings.tessera.visualization.SeriesView;
import java.time.Duration;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/// A rolling display shared by linked plots and a table. Keep one instance for the life of the
/// panel. The source supplies immutable snapshots on the UI thread. Keep recording observations
/// independently of this display, including while it is paused or offscreen.
public final class LiveSeries<T> {
  private final Supplier<RegularSeries<T>> source;
  private final SeriesView<T> view;
  private final TimeCursor cursor;

  /// Read the initial snapshot now. Its reporting interval is independent of the refresh period.
  public LiveSeries(Supplier<RegularSeries<T>> source) {
    this.source = source;
    view = source.get().view();
    cursor = new TimeCursor(view);
  }

  /// Use the same view for navigation, projections and pausing on selection.
  public SeriesView<T> view() {
    return view;
  }

  /// Share this cursor between plots and rows. Navigating a plot with the keyboard or focusing a
  /// row pauses the window before an incoming report can displace the reading. Application pins
  /// outlive the cursor.
  public TimeCursor cursor() {
    return cursor;
  }

  /// Read once while following. Returns whether the display changed.
  public boolean refresh() {
    return view.following() && view.update(source.get());
  }

  /// Pause here or resume at the latest full window, even after a long absence. Call inside a root
  /// update. A failed read leaves the paused view and cursor untouched.
  public void toggle() {
    if (view.following()) {
      view.pause();
    } else {
      view.update(source.get());
      view.follow();
    }
    cursor.clear();
  }

  /// Place in the rendered tree beside a stable panel. Like [Live#effect], change the key if
  /// replacing the source, panel or period. Pausing removes the timer and visibility observer.
  public Content watch(String key, ElementRef panel, Duration period) {
    return watch(key, panel, period, () -> false);
  }

  /// Hold the displayed domain during a gesture, for example with `brush::dragging`.
  public Content watch(String key, ElementRef panel, Duration period, BooleanSupplier hold) {
    return view.following()
        ? Live.effect(
            key,
            owner ->
                owner.element(panel).pollVisible(period, () -> !hold.getAsBoolean() && refresh()))
        : Elements.empty();
  }
}
