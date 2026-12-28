package dev.nthings.tessera.internal.graal;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import java.util.concurrent.locks.AbstractQueuedSynchronizer;

/// The place of a thread among those that wait for a condition, such as for an item in a queue.
///
/// A wait creates it first, and then releases the lock. A thread that cannot wait therefore has to
/// fail here: later, its `finally` block would unlock a lock that it no longer holds, which hides
/// the failure, and the place it leaves behind would take a signal meant for another thread.
@TargetClass(value = AbstractQueuedSynchronizer.class, innerClass = "ConditionNode")
final class ConditionNodeTarget {
  @Substitute
  ConditionNodeTarget() {
    Fiber.requireWait();
  }
}
