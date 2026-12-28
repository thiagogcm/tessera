package dev.nthings.tessera.browser;

/// Coordinates, buttons and modifiers shared by mouse, pointer and wheel events.
public sealed interface MouseEvent extends BrowserEvent permits PointerEvent, WheelEvent {

  /// The button that changed state: 0 primary, 1 auxiliary, 2 secondary.
  int button();

  /// Bit mask of currently pressed buttons (primary 1, secondary 2, auxiliary 4).
  int buttons();

  /// Horizontal viewport coordinate in CSS pixels.
  double clientX();

  /// Vertical viewport coordinate in CSS pixels.
  double clientY();

  /// Click count for click events; 0 for other pointer events.
  int detail();

  boolean altKey();

  boolean ctrlKey();

  boolean metaKey();

  boolean shiftKey();
}
