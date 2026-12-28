package dev.nthings.tessera.internal.graal;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import org.jspecify.annotations.Nullable;

/// Suspends stacks instead of operating system threads. Every lock, queue, future and executor of
/// `java.util.concurrent` waits through these methods.
@TargetClass(LockSupport.class)
final class LockSupportTarget {
  @Substitute
  public static void unpark(@Nullable Thread thread) {
    Fiber.unpark(thread);
  }

  @Substitute
  public static void park() {
    Fiber.park();
  }

  @Substitute
  public static void park(@Nullable Object blocker) {
    Fiber.park();
  }

  @Substitute
  public static void parkNanos(long nanos) {
    Fiber.parkNanos(nanos);
  }

  @Substitute
  public static void parkNanos(@Nullable Object blocker, long nanos) {
    Fiber.parkNanos(nanos);
  }

  @Substitute
  public static void parkUntil(long deadline) {
    Fiber.parkNanos(TimeUnit.MILLISECONDS.toNanos(deadline - System.currentTimeMillis()));
  }

  @Substitute
  public static void parkUntil(@Nullable Object blocker, long deadline) {
    parkUntil(deadline);
  }
}
