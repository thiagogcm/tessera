package dev.nthings.tessera.internal.graal;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import java.util.concurrent.locks.AbstractQueuedLongSynchronizer;

/// The [ConditionNodeTarget] of a `ReentrantReadWriteLock`.
@TargetClass(value = AbstractQueuedLongSynchronizer.class, innerClass = "ConditionNode")
final class LongConditionNodeTarget {
  @Substitute
  LongConditionNodeTarget() {
    Fiber.requireWait();
  }
}
