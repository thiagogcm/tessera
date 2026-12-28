package dev.nthings.tessera.inspect;

import dev.nthings.tessera.diagnostic.SourceLocation;
import dev.nthings.tessera.internal.diagnostic.SourceCapture;
import dev.nthings.tessera.internal.diagnostic.SourceProvenance;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/// Opt-in capture of the Java call site that builds each element.
///
/// While active, each element and component wrapper records the first calling frame that is neither
/// in a Tessera package nor the platform's. Compilation carries it into diagnostics and, as
/// `data-src="File.java:42"`, into the emitted HTML. Tracking costs a stack walk per element; leave
/// it off in production.
///
/// Wrap tracked authoring and compilation in [#run(boolean, Supplier)]. Component-generated
/// elements point to the line that placed the component.
public final class SourceTracking {

  private static final StackWalker WALKER =
      StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);

  /// The packages that drive expansion.
  private static final Set<String> COMPILER_PACKAGES =
      Set.of(
          "dev.nthings.tessera.compiler",
          "dev.nthings.tessera.inspect",
          "dev.nthings.tessera.internal.engine",
          "dev.nthings.tessera.internal.live",
          "dev.nthings.tessera.internal.page",
          "dev.nthings.tessera.internal.resource",
          "dev.nthings.tessera.internal.site",
          "dev.nthings.tessera.page",
          "dev.nthings.tessera.site");

  /// The packages authoring code calls into. Named one by one, since an application or a component
  /// library may live in another package under `dev.nthings.tessera`.
  private static final Set<String> LIBRARY_PACKAGES =
      Set.of(
          "dev.nthings.tessera.components",
          "dev.nthings.tessera.core",
          "dev.nthings.tessera.css",
          "dev.nthings.tessera.document",
          "dev.nthings.tessera.document.components",
          "dev.nthings.tessera.foundation",
          "dev.nthings.tessera.internal.authoring",
          "dev.nthings.tessera.internal.components",
          "dev.nthings.tessera.internal.css",
          "dev.nthings.tessera.internal.diagnostic",
          "dev.nthings.tessera.internal.document",
          "dev.nthings.tessera.internal.foundation");

  private SourceTracking() {}

  /// Runs `work` with tracking on when `enabled` holds, such as from a command-line flag, and off
  /// otherwise. With tracking on, elements `work` builds or compiles carry their call sites.
  public static <R> R run(boolean enabled, Supplier<R> work) {
    return SourceProvenance.with(enabled ? SourceTracking::capture : SourceCapture.NONE, work);
  }

  private static @Nullable SourceLocation capture() {
    return WALKER.walk(SourceTracking::authoringFrame).orElse(null);
  }

  private static Optional<SourceLocation> authoringFrame(
      java.util.stream.Stream<StackWalker.StackFrame> frames) {
    var iterator = frames.iterator();
    while (iterator.hasNext()) {
      var frame = iterator.next();
      var type = frame.getDeclaringClass();
      if (type == SourceTracking.class) {
        continue;
      }
      if (COMPILER_PACKAGES.contains(type.getPackageName())) {
        // Reached before any authoring code: a library component is expanding.
        return Optional.empty();
      }
      if (LIBRARY_PACKAGES.contains(type.getPackageName())) {
        // A shared preset such as Typography.LABEL belongs to the library. The first caller
        // that happened to trigger its initialization did not author those declarations.
        if (frame.getMethodName().equals("<clinit>")) {
          return Optional.empty();
        }
        continue;
      }
      if (isPlatform(type)) {
        continue;
      }
      var file = frame.getFileName();
      return file == null
          ? Optional.empty()
          : Optional.of(SourceLocation.tracked(file, frame.getLineNumber()));
    }
    return Optional.empty();
  }

  private static boolean isPlatform(Class<?> type) {
    var loader = type.getClassLoader();
    return loader == null || loader == ClassLoader.getPlatformClassLoader();
  }
}
