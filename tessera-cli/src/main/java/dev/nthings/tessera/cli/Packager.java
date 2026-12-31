package dev.nthings.tessera.cli;

import com.google.gson.Gson;
import dev.nthings.tessera.cli.catalog.IndexBuilder;
import dev.nthings.tessera.cli.protocol.Packaged;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/// Runs once when Maven packages the CLI. Write what the commands read back: the API index, the
/// build they came from, shell completions and the command reference.
public final class Packager {
  private Packager() {}

  /// Take the folder of the packaged resources, the release version and the folder of the tools.
  public static void main(String... args) throws IOException, InterruptedException {
    var output = Path.of(args[0]);
    IndexBuilder.write(output);
    Reference.writeTools(Path.of(args[2]));
    var build = new Packaged.Build(args[1], revision());
    Files.writeString(output.resolve("build.json"), new Gson().toJson(build));
  }

  private static String revision() throws InterruptedException {
    try {
      var git =
          new ProcessBuilder("git", "rev-parse", "HEAD")
              .redirectError(ProcessBuilder.Redirect.DISCARD)
              .start();
      try (var input = git.getInputStream()) {
        var hash = new String(input.readAllBytes(), StandardCharsets.UTF_8).strip();
        if (git.waitFor() == 0 && hash.matches("[a-f0-9]{40,64}")) {
          return hash;
        }
      }
    } catch (IOException ignored) {
      // A source archive may be built without Git.
    }
    return "main";
  }
}
