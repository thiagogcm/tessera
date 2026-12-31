package dev.nthings.tessera.internal.graal;

import com.oracle.svm.core.annotate.Alias;
import com.oracle.svm.core.annotate.Inject;
import com.oracle.svm.core.annotate.RecomputeFieldValue;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;

/// Replaces what `Thread` leaves to the operating system, in images only. Web Image replaces some
/// of its methods itself, and those cannot be replaced again: `sleep(long)` returns at once, and
/// `isAlive()` is true for the current thread alone.
@TargetClass(Thread.class)
final class ThreadTarget {
  @Inject
  @RecomputeFieldValue(kind = RecomputeFieldValue.Kind.Reset)
  @Nullable Fiber fiber;

  @Alias
  native void setThreadContainer(ThreadContainerTarget container);

  @Alias
  native void inheritScopedValueBindings(ThreadContainerTarget container);

  @Substitute
  public void start() {
    Fiber.start((Thread) (Object) this, () -> {});
  }

  @Substitute
  void start(ThreadContainerTarget container) {
    var self = (Thread) (Object) this;
    setThreadContainer(container);
    container.add(self);
    inheritScopedValueBindings(container);
    Fiber.start(self, () -> container.remove(self));
  }

  @Substitute
  static void sleepNanos(long nanos) throws InterruptedException {
    Fiber.sleep(nanos);
  }

  @Substitute
  public static boolean interrupted() {
    return BrowserThread.clearInterrupt();
  }

  @Substitute
  public void join(long millis) throws InterruptedException {
    if (millis < 0) {
      throw new IllegalArgumentException("timeout value is negative");
    }
    Fiber.join(
        (Thread) (Object) this,
        millis == 0 ? Long.MAX_VALUE : TimeUnit.MILLISECONDS.toNanos(millis));
  }

  @Substitute
  public boolean join(Duration duration) throws InterruptedException {
    if (fiber == null) {
      throw new IllegalThreadStateException("Thread not started");
    }
    return Fiber.join((Thread) (Object) this, TimeUnit.NANOSECONDS.convert(duration));
  }
}
