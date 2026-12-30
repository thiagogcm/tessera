package dev.nthings.tessera.browser;

/// A CSS animation or transition ending or being cancelled. These events bubble. A pseudo-element
/// reports its host as the target, so check [#pseudoElement()] as well as [#directTarget()].
public sealed interface MotionEvent extends BrowserEvent permits AnimationEvent, TransitionEvent {
  /// Whether the native event target is the element on which the listener is registered.
  boolean directTarget();

  /// The pseudo-element name including its prefix, such as `::after`, or empty for the element.
  String pseudoElement();

  /// Native elapsed time in seconds, excluding the initial wait and time spent paused.
  double elapsedSeconds();
}
