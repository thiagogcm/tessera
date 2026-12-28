package dev.nthings.tessera.internal.graal;

import org.jspecify.annotations.Nullable;

/// The thread every builder and default factory creates in the browser.
///
/// Web Image compiles the state and the interruption of a plain `Thread` to constants, so this one
/// answers them from its [Fiber].
final class BrowserThread extends Thread {
  /// The value of `Thread.NO_INHERIT_THREAD_LOCALS`.
  static final int NO_INHERIT_THREAD_LOCALS = 1 << 2;

  private volatile boolean interrupted;

  BrowserThread(@Nullable String name, Runnable task, boolean inheritsThreadLocals) {
    super(null, task, name == null ? "" : name, 0, inheritsThreadLocals);
  }

  @Override
  public State getState() {
    var fiber = Fiber.of(this);
    return fiber == null ? State.NEW : fiber.state();
  }

  @Override
  public void interrupt() {
    interrupted = true;
    var fiber = Fiber.of(this);
    if (fiber != null) {
      fiber.wake();
    }
  }

  @Override
  public boolean isInterrupted() {
    return interrupted;
  }

  /// Whether the current thread was interrupted, which this clears.
  static boolean clearInterrupt() {
    if (Thread.currentThread() instanceof BrowserThread current && current.interrupted) {
      current.interrupted = false;
      return true;
    }
    return false;
  }
}
