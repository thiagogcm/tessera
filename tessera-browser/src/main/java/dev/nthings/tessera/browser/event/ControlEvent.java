package dev.nthings.tessera.browser.event;

/// A form-control browser event (`input` or `change`) carrying the current [ControlState] of the
/// control the handler is bound to.
public interface ControlEvent extends BrowserEvent {

  /// Copies the current state of the `<input>`, `<textarea>`, or `<select>` the handler is bound
  /// to. Throws IllegalStateException if bound to another element.
  ControlState control();
}
