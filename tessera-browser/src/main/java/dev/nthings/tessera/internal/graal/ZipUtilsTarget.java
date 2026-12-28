package dev.nthings.tessera.internal.graal;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;

/// Skips the native zip library, which the browser does not have. The classes of `java.util.zip`
/// load it when they are initialized, so without this an image fails as soon as a library mentions
/// one of them.
@TargetClass(className = "java.util.zip.ZipUtils")
final class ZipUtilsTarget {
  @Substitute
  static void loadLibrary() {}
}
