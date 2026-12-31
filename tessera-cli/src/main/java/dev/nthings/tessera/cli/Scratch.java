package dev.nthings.tessera.cli;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/// A private temporary directory and the child processes that use it. Their output goes to a log in
/// the directory, off the response stream. Return only bounded failure details to the user.
final class Scratch implements AutoCloseable {
  private final Path folder;

  private Scratch(Path folder) {
    this.folder = folder;
  }

  static Scratch create(String prefix) throws IOException {
    return new Scratch(Files.createTempDirectory(prefix));
  }

  /// A directory on the same file system as its parent, so its contents can be moved into place.
  static Scratch in(Path parent, String prefix) throws IOException {
    return new Scratch(Files.createTempDirectory(parent, prefix));
  }

  Path folder() {
    return folder;
  }

  Path resolve(String name) {
    return folder.resolve(name);
  }

  static String javaTool(String tool) {
    return Path.of(System.getProperty("java.home"), "bin", tool).toString();
  }

  String run(List<String> args, Path directory, int timeoutSeconds)
      throws IOException, InterruptedException {
    return run(args, directory, timeoutSeconds, Map.of());
  }

  /// Returns the failure, or an empty string when the command succeeds.
  String run(List<String> args, Path directory, int timeoutSeconds, Map<String, String> environment)
      throws IOException, InterruptedException {
    var log = folder.resolve("output.log");
    var builder =
        new ProcessBuilder(args)
            .directory(directory.toFile())
            .redirectErrorStream(true)
            .redirectOutput(log.toFile());
    builder.environment().putAll(environment);
    var process = builder.start();
    try {
      process.getOutputStream().close();
      if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
        return args.getFirst() + " timed out";
      }
      if (process.exitValue() == 0) {
        return "";
      }
      try (var reader = Files.newBufferedReader(log)) {
        var details = new char[6000];
        var length = reader.read(details);
        return args.getFirst()
            + " exited "
            + process.exitValue()
            + "\n"
            + new String(details, 0, Math.max(length, 0));
      }
    } finally {
      if (process.isAlive()) {
        process.descendants().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly().waitFor();
      }
    }
  }

  @Override
  public void close() throws IOException {
    if (!Files.exists(folder)) {
      return;
    }
    try (var files = Files.walk(folder)) {
      for (var file : files.sorted(Comparator.reverseOrder()).toList()) {
        Files.deleteIfExists(file);
      }
    }
  }
}
