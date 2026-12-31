package dev.nthings.tessera.browser;

import java.util.Objects;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/// Work bound to a position in a live tree, placed with [Live#effect(String, Effect)]: a timer, a
/// subscription, a request. Only a browser root runs effects; document content cannot contain them.
@FunctionalInterface
public interface Effect {

  /// Starts the work after the tree containing the effect is committed. `services` are the browser
  /// services of this effect: when the effect is removed, its key changes or its root closes, the
  /// timers and requests started through it are cancelled and its
  /// [BrowserServices#onDispose(Runnable)] cleanups run. If startup throws, the same cleanup runs
  /// immediately. Change the key or place the effect again to retry.
  void start(BrowserServices services);

  /// Create one handle per view instance. Place it as an effect and read the result from event
  /// handlers. The factory runs after commit. Register cleanup through the supplied services.
  static <T> Resource<T> resource(Function<BrowserServices, T> open) {
    return new Resource<>(open);
  }

  /// A value owned by one active effect. Keep this handle across renders and mount it once.
  final class Resource<T> implements Effect {
    private final Function<BrowserServices, T> open;
    private @Nullable T value;

    private Resource(Function<BrowserServices, T> open) {
      this.open = open;
    }

    @Override
    public void start(BrowserServices services) {
      if (value != null) {
        throw new IllegalStateException("Resource already mounted");
      }
      value = Objects.requireNonNull(open.apply(services));
      services.onDispose(() -> value = null);
    }

    /// Returns the current value synchronously in the original event. Throws when setup has not
    /// committed, failed or has been disposed.
    public T get() {
      var current = value;
      if (current == null) {
        throw new IllegalStateException("Resource is not mounted");
      }
      return current;
    }
  }
}
