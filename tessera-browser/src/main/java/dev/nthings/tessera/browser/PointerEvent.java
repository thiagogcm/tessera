package dev.nthings.tessera.browser;

/// A pointer event. Copy any samples needed after dispatch before returning from the handler.
public sealed interface PointerEvent extends MouseEvent permits NativeEvent {
  /// Identifies one pointer for the lifetime of its gesture.
  int pointerId();

  /// Native device kind, typically mouse, pen or touch. Empty when unknown.
  String pointerType();

  boolean isPrimary();

  /// Normalized pressure from zero to one.
  double pressure();

  double tiltX();

  double tiltY();

  /// Contact width in CSS pixels.
  double width();

  /// Contact height in CSS pixels.
  double height();
}
