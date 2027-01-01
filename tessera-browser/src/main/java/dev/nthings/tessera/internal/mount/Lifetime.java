package dev.nthings.tessera.internal.mount;

import dev.nthings.tessera.internal.dom.Dom;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import org.graalvm.webimage.api.JSObject;

/// The browser work of one owner, a mounted root or one of its effects, and the cleanup that ends
/// it. Work starts only while the owner is active, and a callback runs only while its work is
/// pending.
public final class Lifetime {
  /// The cancellation of work that has nothing to release.
  public static final Runnable NO_CLEANUP = () -> {};

  private final MountedRoot root;

  /// The cleanups in registration order; each adds its failures to the list it receives.
  private final List<Consumer<List<RuntimeException>>> cleanups = new ArrayList<>();

  /// The pending callbacks and requests.
  private final Set<Task> active = new LinkedHashSet<>();

  private boolean disposed;

  public Lifetime(MountedRoot root) {
    this.root = root;
  }

  /// The root this work belongs to.
  public MountedRoot root() {
    return root;
  }

  /// Whether the owner is gone, so it starts nothing more.
  public boolean ended() {
    return disposed || root.closed();
  }

  /// Registers `cleanup` to run once on disposal, newest first, or runs it now when the owner is
  /// already disposed.
  public void onDispose(Runnable cleanup) {
    root.requireOutsideExpansion();
    if (disposed) {
      cleanup.run();
    } else {
      adopt(failures -> Failures.attempt(failures, cleanup));
    }
  }

  /// Registers a cleanup that collects its own failures. A disposed owner drops it.
  public void adopt(Consumer<List<RuntimeException>> cleanup) {
    if (!disposed) {
      cleanups.add(cleanup);
    }
  }

  /// Starts `work` for this owner. A failed start is collected in `failures` and disposes the
  /// owner.
  public void begin(Consumer<Lifetime> work, List<RuntimeException> failures) {
    try {
      work.accept(this);
    } catch (RuntimeException failure) {
      failures.add(failure);
      dispose(failures);
    }
  }

  /// Runs every cleanup, even when an earlier one fails, then cancels the pending work. Disposing
  /// again does nothing.
  public void dispose(List<RuntimeException> failures) {
    disposed = true;
    cleanups.reversed().forEach(cleanup -> cleanup.accept(failures));
    cleanups.clear();
    List.copyOf(active).forEach(task -> Failures.attempt(failures, task::cancel));
  }

  /// Starts work only while the owner is active; `work` begins the native operation and returns its
  /// cancellation.
  public Task start(Function<Task, Runnable> work) {
    root.requireOutsideExpansion();
    var task = new Task();
    if (!ended()) {
      task.cleanup = work.apply(task);
      active.add(task);
    }
    return task;
  }

  /// The cancellation of native work that ends when `cleanup` is released.
  public static Runnable releasing(JSObject cleanup) {
    return () -> Dom.release(cleanup);
  }

  /// One scheduled callback or request, pending while its owner holds it.
  public final class Task {
    // Dropped once the task ends, so a retained handle does not keep the native work alive.
    private Runnable cleanup = NO_CLEANUP;

    private Task() {}

    /// Runs a repeating callback and renders what it changed.
    public void update(Runnable callback) {
      run(() -> root.update(callback));
    }

    /// Runs the final callback of one-shot work and renders what it changed.
    public void completeUpdate(Runnable callback) {
      complete(() -> root.update(callback));
    }

    /// Runs a repeating callback that requests its own renders.
    public void run(Runnable callback) {
      if (active.contains(this)) {
        root.run("Scheduled task", callback);
      }
    }

    /// Runs the final callback of one-shot work that requests its own renders.
    public void complete(Runnable callback) {
      if (end()) {
        root.run("Scheduled task", callback);
      }
    }

    /// Marks the work as done.
    ///
    /// @return whether it was still pending
    public boolean end() {
      cleanup = NO_CLEANUP;
      return active.remove(this);
    }

    /// Stops the work if it is still pending.
    public void cancel() {
      var ending = cleanup;
      if (end()) {
        ending.run();
      }
    }
  }
}
