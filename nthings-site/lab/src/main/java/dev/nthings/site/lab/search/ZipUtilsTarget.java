package dev.nthings.site.lab.search;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;

/// Keeps a browser image from asking for the native zip library, which is not there. Classes of
/// Lucene mention [java.util.zip.CRC32], and that alone makes the JDK load it.
@TargetClass(className = "java.util.zip.ZipUtils")
final class ZipUtilsTarget {
  @Substitute
  static void loadLibrary() {}
}
