package dev.nthings.tessera.css;

/// Native gestures available over an interactive surface. Keep browser pinch zoom available when
/// claiming a single direction for a drag.
public enum TouchAction implements CssKeyword {
  AUTO,
  NONE,
  MANIPULATION,
  PAN_X,
  PAN_Y,
  PINCH_ZOOM,
  PAN_X_PINCH_ZOOM,
  PAN_Y_PINCH_ZOOM;

  @Override
  public String toCss() {
    return switch (this) {
      case PAN_X_PINCH_ZOOM -> "pan-x pinch-zoom";
      case PAN_Y_PINCH_ZOOM -> "pan-y pinch-zoom";
      default -> CssKeyword.super.toCss();
    };
  }
}
