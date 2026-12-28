package dev.nthings.tessera.internal.graal;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import java.util.Objects;

/// Makes the factories of `Thread.ofPlatform()` create a [BrowserThread]. The browser has no
/// platform threads, groups, priorities or daemons.
@TargetClass(className = "java.lang.ThreadBuilders", innerClass = "PlatformThreadFactory")
final class PlatformThreadFactoryTarget {
  @Substitute
  public Thread newThread(Runnable task) {
    var name = ((ThreadFactoryTarget) (Object) this).nextThreadName();
    return new BrowserThread(name, Objects.requireNonNull(task), true);
  }
}
