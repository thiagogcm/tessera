package dev.nthings.tessera.browser.event;

import dev.nthings.tessera.css.Keyframes;

/// A CSS `animationend` or `animationcancel` event.
public interface AnimationEvent extends MotionEvent {
  /// The native animation name.
  String animationName();

  /// Whether these keyframes played on the listening element itself, excluding children and
  /// pseudo-elements. The browser identifies keyframes by name.
  default boolean matches(Keyframes frames) {
    return directTarget() && pseudoElement().isEmpty() && animationName().equals(frames.name());
  }
}
