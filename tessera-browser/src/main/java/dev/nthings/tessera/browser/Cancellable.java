package dev.nthings.tessera.browser;

/// Handle to scheduled work or an in-flight request owned by a [BrowserServices].
@FunctionalInterface
public interface Cancellable {

  /// Stops the work; its callback never runs afterwards. Idempotent.
  void cancel();
}
