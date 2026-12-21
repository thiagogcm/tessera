package dev.nthings.tessera.compiler;

import dev.nthings.tessera.core.Diagnostic;
import dev.nthings.tessera.core.Location;
import java.util.List;
import java.util.Map;
import java.util.Set;

/// File constraints shared by standalone pages and whole sites.
final class OutputFiles {
  private OutputFiles() {}

  /// Whether `path` has an empty, `.` or `..` segment, a backslash or a NUL character.
  static boolean hasUnsafeSegment(String path) {
    var segments = path + "/";
    return path.contains("//")
        || segments.contains("/./")
        || segments.contains("/../")
        || path.contains("\\")
        || path.indexOf('\0') >= 0;
  }

  static void register(Map<String, Asset> files, Asset file, List<Diagnostic> diagnostics) {
    var previous = files.putIfAbsent(file.path(), file);
    if (previous != null && !previous.equals(file)) {
      diagnostics.add(
          new Diagnostic(
              "file-path-collision",
              "Different generated resources share " + file.path(),
              "Publish each resource at a distinct path.",
              Location.ROOT));
    }
  }

  static void validate(Set<String> paths, List<Diagnostic> diagnostics) {
    for (var path : paths) {
      for (int i = path.indexOf('/', 1); i >= 0; i = path.indexOf('/', i + 1)) {
        var prefix = path.substring(0, i);
        if (paths.contains(prefix)) {
          diagnostics.add(
              new Diagnostic(
                  "file-path-collision",
                  "File " + prefix + " is also a directory for " + path,
                  "Move one of these outputs to another path.",
                  Location.ROOT));
          break;
        }
      }
    }
  }
}
