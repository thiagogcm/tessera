package dev.nthings.tessera.rebuild.mealie;

import java.nio.file.Files;
import java.nio.file.Path;

/// Locates this rebuild's resource directory from the Maven module or the repository root.
final class MealiePaths {
  private MealiePaths() {}

  static Path resources() {
    var cwd = Path.of("").toAbsolutePath();
    var local = cwd.resolve("src/main/resources");
    if (Files.isDirectory(local.resolve("content"))) {
      return local;
    }
    var nested = cwd.resolve("rebuilds/mealie/src/main/resources");
    if (Files.isDirectory(nested.resolve("content"))) {
      return nested;
    }
    throw new IllegalStateException("Cannot find rebuilds/mealie resources from " + cwd);
  }

  static Path resource(String relative) {
    return resources().resolve(relative);
  }
}
