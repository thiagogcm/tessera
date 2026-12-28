package dev.nthings.tessera.internal.graal;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/// Gives executors without a thread factory of their own a [BrowserThread], because they check the
/// state of a thread before they start it.
@TargetClass(Executors.class)
final class ExecutorsTarget {
  @Substitute
  public static ThreadFactory defaultThreadFactory() {
    return Thread.ofVirtual().name("pool-thread-", 1).factory();
  }
}
