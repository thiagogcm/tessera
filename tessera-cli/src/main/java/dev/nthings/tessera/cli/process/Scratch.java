package dev.nthings.tessera.cli.process;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;

/// A private temporary directory and the child processes that use it. Their output goes to a log in
/// the directory, off the response stream. Return only bounded failure details to the user. A
/// signal that ends the CLI also ends the running child and removes the directory.
public final class Scratch implements AutoCloseable {
  private final Path folder;
  private final Thread cleanup = new Thread(this::abandon, "tessera-cleanup");
  private @Nullable Process child;
  private boolean abandoned;

  private Scratch(Path folder) {
    this.folder = folder;
  }

  private static Scratch open(Path folder) {
    var scratch = new Scratch(folder);
    Runtime.getRuntime().addShutdownHook(scratch.cleanup);
    return scratch;
  }

  public static Scratch create(String prefix) throws IOException {
    return open(Files.createTempDirectory(prefix));
  }

  /// A directory on the same file system as its parent, so its contents can be moved into place.
  public static Scratch in(Path parent, String prefix) throws IOException {
    return open(Files.createTempDirectory(parent, prefix));
  }

  public Path folder() {
    return folder;
  }

  public Path resolve(String name) {
    return folder.resolve(name);
  }

  public static String javaTool(String tool) {
    return Path.of(System.getProperty("java.home"), "bin", tool).toString();
  }

  public String run(List<String> args, Path directory, int timeoutSeconds)
      throws IOException, InterruptedException {
    return run(args, directory, timeoutSeconds, Map.of());
  }

  /// Returns the failure, or an empty string when the command succeeds.
  public String run(
      List<String> args, Path directory, int timeoutSeconds, Map<String, String> environment)
      throws IOException, InterruptedException {
    var log = folder.resolve("output.log");
    var builder =
        new ProcessBuilder(args)
            .directory(directory.toFile())
            .redirectErrorStream(true)
            .redirectOutput(log.toFile());
    builder.environment().putAll(environment);
    var process = start(builder);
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
      stop(process);
    }
  }

  private synchronized Process start(ProcessBuilder builder)
      throws IOException, InterruptedException {
    if (abandoned) {
      throw new InterruptedException("The CLI is stopping");
    }
    var process = builder.start();
    child = process;
    return process;
  }

  private static void stop(Process process) throws InterruptedException {
    if (process.isAlive()) {
      process.descendants().forEach(ProcessHandle::destroyForcibly);
      process.destroyForcibly().waitFor();
    }
  }

  // The project lock lasts until the JVM exits, after this hook. The child must not outlive it.
  private void abandon() {
    Process running;
    synchronized (this) {
      abandoned = true;
      running = child;
    }
    try {
      if (running != null) {
        stop(running);
      }
      delete();
    } catch (IOException | UncheckedIOException | InterruptedException stopping) {
      // The JVM is about to exit. Leave what cannot be removed to the system's temporary files.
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
    try {
      Runtime.getRuntime().removeShutdownHook(cleanup);
    } catch (IllegalStateException stopping) {
      // The hook is already removing the directory.
      return;
    }
    delete();
  }

  private void delete() throws IOException {
    try (var files = Files.walk(folder)) {
      for (var file : files.sorted(Comparator.reverseOrder()).toList()) {
        Files.deleteIfExists(file);
      }
    }
  }
}
