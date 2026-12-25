package dev.nthings.tessera.wasm;

import com.oracle.svm.core.annotate.Alias;
import com.oracle.svm.core.annotate.TargetClass;
import org.jspecify.annotations.Nullable;

/// What the factories of `Thread.ofPlatform()` and `Thread.ofVirtual()` share.
@TargetClass(className = "java.lang.ThreadBuilders", innerClass = "BaseThreadFactory")
final class ThreadFactoryTarget {
  @Alias
  native @Nullable String nextThreadName();
}
