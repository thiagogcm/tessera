package dev.nthings.tessera.browser.visualization;

import dev.nthings.tessera.visualization.TimeViewport;
import org.jspecify.annotations.Nullable;

/// Zooms a grid by wheel events that can each be too small to add or remove a bucket. The turn adds
/// up from where the gesture began, so rounding to the grid neither loses nor repeats it.
final class WheelZoom {
  private @Nullable TimeViewport from;
  private @Nullable TimeViewport shown;
  private long anchor;
  private double turned;

  /// One unit of `turn` doubles the visible duration, or halves it when negative. `time` keeps its
  /// place in the visible range. Any other navigation, a change of direction or a pointer that
  /// moved to another time begins a new gesture.
  TimeViewport turn(TimeViewport view, double turn, long time) {
    if (from == null || !view.equals(shown) || turn * turned < 0 || time != anchor) {
      from = view;
      anchor = time;
      turned = 0;
    }
    // Far past the largest zoom of a long domain, and still a finite factor.
    turned = Math.clamp(turned + turn, -64, 64);
    shown = from.zoom(Math.pow(2, -turned), from.window().fraction(time));
    return shown;
  }
}
