package dev.nthings.tessera.internal.diagnostic;

import dev.nthings.tessera.diagnostic.SourceLocation;
import org.jspecify.annotations.Nullable;

/// Compiler-facing: captures the authoring call site of an element. Supplied by
/// `compiler.SourceTracking` on the JVM; absent in live backends.
@FunctionalInterface
public interface SourceCapture {

  /// Captures nothing. Used while source tracking is off.
  SourceCapture NONE = () -> null;

  /// Compiler-facing: the call site of the element being built, or `null` if none is known.
  @Nullable SourceLocation capture();
}
