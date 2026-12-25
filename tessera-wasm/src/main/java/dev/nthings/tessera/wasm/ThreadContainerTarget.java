package dev.nthings.tessera.wasm;

import com.oracle.svm.core.annotate.Alias;
import com.oracle.svm.core.annotate.TargetClass;

/// The executor or scope that a thread belongs to, which waits for its threads to end.
@TargetClass(className = "jdk.internal.vm.ThreadContainer")
final class ThreadContainerTarget {
  @Alias
  native void add(Thread thread);

  @Alias
  native void remove(Thread thread);
}
