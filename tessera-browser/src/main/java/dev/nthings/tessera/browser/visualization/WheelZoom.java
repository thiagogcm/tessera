package dev.nthings.tessera.browser.visualization;

import dev.nthings.tessera.visualization.TimeViewport;
import org.jspecify.annotations.Nullable;

/// Zooms a grid by wheel events that can each be too small to add or remove a bucket. The turn adds
/// up from where the gesture began, so rounding to the grid neither loses nor repeats it.
final class WheelZoom {
  private @Nullable TimeViewport from;
  private @Nullable TimeViewport shown;
  private double turned;

  /// One unit of `turn` doubles the visible duration, or halves it when negative. The time stays
  /// under the pointer. Any other navigation or a change of direction begins a new gesture.
  TimeViewport turn(TimeViewport view, double turn, long time) {
    if (from == null || !view.equals(shown) || turn * turned < 0) {
      from = view;
      turned = 0;
    }
    // Far past the largest zoom of a long domain, and still a finite factor.
    turned = Math.clamp(turned + turn, -64, 64);
    shown = from.zoom(Math.pow(2, -turned), from.window().fraction(time));
    return shown;
  }
}
