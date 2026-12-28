package dev.nthings.tessera.internal.graal;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import java.util.concurrent.Executor;
import org.jspecify.annotations.Nullable;

/// Makes `Thread.ofVirtual()`, and the executors that use it, create a [BrowserThread].
@TargetClass(className = "java.lang.ThreadBuilders")
final class ThreadBuildersTarget {
  @Substitute
  static Thread newVirtualThread(
      @Nullable Executor scheduler, @Nullable String name, int characteristics, Runnable task) {
    return new BrowserThread(
        name, task, (characteristics & BrowserThread.NO_INHERIT_THREAD_LOCALS) == 0);
  }
}
