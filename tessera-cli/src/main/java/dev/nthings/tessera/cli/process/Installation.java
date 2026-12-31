package dev.nthings.tessera.cli.process;

import java.io.File;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Objects;
import java.util.stream.Collectors;

/// The unpacked CLI. Its own libraries are in `lib`, next to the optional `browser` tools and the
/// libraries that the examples compile against.
public final class Installation {
  private Installation() {}

  public static Path folder(String name) {
    return Objects.requireNonNull(library(Installation.class).getParent()).resolveSibling(name);
  }

  /// Whether the optional archive with the browser tools is unpacked.
  public static boolean browserTools() {
    return Files.isDirectory(folder("browser"));
  }

  /// A class path with every JAR in the folders. The Java launcher and javac expand the wildcards.
  public static String jars(String... folders) {
    return Arrays.stream(folders)
        .map(name -> folder(name) + File.separator + "*")
        .collect(Collectors.joining(File.pathSeparator));
  }

  /// A module path with every JAR in the folders, for sources that use `import module`.
  public static String modules(String... folders) {
    return Arrays.stream(folders)
        .map(name -> folder(name).toString())
        .collect(Collectors.joining(File.pathSeparator));
  }

  /// The packaged library that contains the type.
  public static Path library(Class<?> type) {
    try {
      return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI());
    } catch (URISyntaxException impossible) {
      throw new IllegalStateException(impossible);
    }
  }
}
