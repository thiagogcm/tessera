package dev.nthings.tessera.browser;

/// Scheduled work, a subscription or a request owned by a [BrowserServices].
@FunctionalInterface
public interface Cancellable {

  /// Stops the work; its callback never runs afterwards. Idempotent.
  void cancel();
}
