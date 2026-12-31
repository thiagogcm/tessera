package dev.nthings.tessera.browser.event;

/// Wheel motion in the units supplied by the browser.
public interface WheelEvent extends MouseEvent {
  enum Unit {
    PIXEL,
    LINE,
    PAGE
  }

  Unit deltaMode();

  double deltaX();

  double deltaY();

  double deltaZ();

  /// True for inertial input on browsers that report it. False also covers unknown.
  boolean momentum();
}
