package dev.nthings.tessera.cli;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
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
        return args.getFirst() + " timed out after " + timeoutSeconds + " seconds\n" + details(log);
      }
      if (process.exitValue() == 0) {
        return "";
      }
      return args.getFirst() + " exited " + process.exitValue() + "\n" + details(log);
    } finally {
      if (process.isAlive()) {
        process.descendants().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly().waitFor();
      }
    }
  }

  // Compilers name the first error early. Other tools print progress and then the cause. The bytes
  // come from any process, so replace the ones that are not UTF-8.
  private static String details(Path log) throws IOException {
    int head = 2000;
    int tail = 4000;
    try (var in = Files.newInputStream(log)) {
      var omitted = Files.size(log) - head - tail;
      if (omitted <= 0) {
        return new String(in.readAllBytes(), StandardCharsets.UTF_8);
      }
      var start = new String(in.readNBytes(head), StandardCharsets.UTF_8);
      in.skipNBytes(omitted);
      var end = new String(in.readNBytes(tail), StandardCharsets.UTF_8);
      return start + "\n[" + omitted + " bytes omitted]\n" + end;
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
