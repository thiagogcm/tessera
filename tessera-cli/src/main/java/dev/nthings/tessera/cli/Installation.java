package dev.nthings.tessera.cli;

import java.io.File;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Objects;
import java.util.stream.Collectors;

/// The unpacked CLI. Its own libraries are in `lib`, next to the optional `browser` tools and the
/// libraries that the examples compile against.
final class Installation {
  private Installation() {}

  static Path folder(String name) {
    return Objects.requireNonNull(library(Installation.class).getParent()).resolveSibling(name);
  }

  /// A class path with every JAR in the folders. The Java launcher and javac expand the wildcards.
  static String jars(String... folders) {
    return Arrays.stream(folders)
        .map(name -> folder(name) + File.separator + "*")
        .collect(Collectors.joining(File.pathSeparator));
  }

  /// The packaged library that contains the type.
  static Path library(Class<?> type) {
    try {
      return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI());
    } catch (URISyntaxException impossible) {
      throw new IllegalStateException(impossible);
    }
  }
}
