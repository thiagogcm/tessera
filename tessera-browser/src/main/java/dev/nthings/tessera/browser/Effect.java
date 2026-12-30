package dev.nthings.tessera.browser;

/// Work bound to a position in a live tree, placed with [Live#effect(String, Effect)]: a timer, a
/// subscription, a request. Only a browser root runs effects; document content cannot contain them.
@FunctionalInterface
public interface Effect {

  /// Starts the work after the tree containing the effect is committed. `host` holds the browser
  /// services of this effect: when the effect is removed, its key changes or its root closes, the
  /// timers and requests started through it are cancelled and its
  /// [BrowserServices#onDispose(Runnable)] cleanups run. If startup throws, the same cleanup runs
  /// immediately. Change the key or place the effect again to retry.
  void start(BrowserServices services);
}
