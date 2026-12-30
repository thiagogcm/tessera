package dev.nthings.tessera.cli;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

/// Keep subprocess output off the response stream. Return only bounded failure details to the user.
final class ChildProcess {
  private ChildProcess() {}

  static String javaTool(String tool) {
    return Path.of(System.getProperty("java.home"), "bin", tool).toString();
  }

  /// The Java launcher expands the wildcard. Windows does not allow it in a Path.
  static String jarsIn(Path directory) {
    return directory + File.separator + "*";
  }

  static String run(List<String> args, Path directory, Path log, int timeoutSeconds)
      throws IOException, InterruptedException {
    return run(args, directory, log, timeoutSeconds, java.util.Map.of());
  }

  static String run(
      List<String> args,
      Path directory,
      Path log,
      int timeoutSeconds,
      java.util.Map<String, String> environment)
      throws IOException, InterruptedException {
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
}
