package dev.nthings.tessera.core;

import java.util.function.Supplier;

/// Typed state for one expansion, created on first use by [ViewContext#state(StateKey)]. An
/// expansion is one compiled page or one attempted browser render, so the state is discarded with a
/// rejected render and never carries over to the next one. Keep application state that must survive
/// renders in the application. Keys compare by identity, so declare them `static final`: a key
/// created inside an expand callback is a new slot on each call. `initial` runs once per expansion.
///
/// ```java
/// private static final StateKey<AtomicInteger> NOTES =
///     StateKey.of("notes", AtomicInteger.class, AtomicInteger::new);
///
/// int number = context.state(NOTES).incrementAndGet();
/// ```
public final class StateKey<T> {

  private final String name;
  final Class<T> type;
  final Supplier<? extends T> initial;

  private StateKey(String name, Class<T> type, Supplier<? extends T> initial) {
    this.name = name;
    this.type = type;
    this.initial = initial;
  }

  /// Creates a key whose state `initial` supplies on first use. `name` labels the key in
  /// `toString()` and does not affect its identity.
  public static <T> StateKey<T> of(String name, Class<T> type, Supplier<? extends T> initial) {
    return new StateKey<>(name, type, initial);
  }

  /// The label given to [#of].
  public String name() {
    return name;
  }

  @Override
  public String toString() {
    return "StateKey(" + name + ")";
  }
}
