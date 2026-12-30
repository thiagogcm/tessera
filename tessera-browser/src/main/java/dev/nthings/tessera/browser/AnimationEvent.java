package dev.nthings.tessera.browser;

import dev.nthings.tessera.css.Keyframes;

/// A CSS `animationend` or `animationcancel` event.
public sealed interface AnimationEvent extends MotionEvent permits NativeEvent {
  /// The native animation name.
  String animationName();

  /// Whether these keyframes played on the listening element itself, excluding children and
  /// pseudo-elements. The browser identifies keyframes by name.
  default boolean matches(Keyframes frames) {
    return directTarget() && pseudoElement().isEmpty() && animationName().equals(frames.name());
  }
}
