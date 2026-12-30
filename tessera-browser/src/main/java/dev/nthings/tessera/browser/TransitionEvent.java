package dev.nthings.tessera.browser;

import dev.nthings.tessera.css.Animatable;

/// A CSS `transitionend` or `transitioncancel` event.
public sealed interface TransitionEvent extends MotionEvent permits NativeEvent {
  /// The native CSS property name. Shorthands produce separate events for their longhands.
  String propertyName();

  /// Whether this exact property transitioned on the listening element itself, excluding children
  /// and pseudo-elements. Use the longhand the browser reports.
  default boolean matches(Animatable property) {
    return directTarget() && pseudoElement().isEmpty() && propertyName().equals(property.toCss());
  }
}
