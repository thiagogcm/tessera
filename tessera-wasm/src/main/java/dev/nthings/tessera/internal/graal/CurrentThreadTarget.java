package dev.nthings.tessera.internal.graal;

import com.oracle.svm.core.annotate.Alias;
import com.oracle.svm.core.annotate.TargetClass;

/// Where an image keeps its current thread. `Thread.setCurrentThread` leads here too, but an image
/// replaces that method itself, so it has no alias.
@TargetClass(className = "com.oracle.svm.core.thread.JavaThreads")
final class CurrentThreadTarget {
  /// Makes `thread` the current one, carried by `carrier`.
  @Alias
  static native void setCurrentThread(Thread carrier, Thread thread);
}
