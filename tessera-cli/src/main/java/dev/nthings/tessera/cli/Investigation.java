package dev.nthings.tessera.cli;

import dev.nthings.tessera.cli.protocol.Packaged;
import dev.nthings.tessera.cli.protocol.Reply;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/// Publish exactly the editable sources and data. Creating an example never executes them.
final class Investigation {
  private Investigation() {}

  private static final List<String> FILES =
      List.of(
          "README.md",
          "tessera.properties",
          "web-images.properties",
          "journey.json",
          "readings.txt",
          "src/main/java/example/Site.java",
          "src/main/java/example/Checkout.java");

  static Reply create(String directory) {
    try {
      var project = Path.of(directory).toAbsolutePath().normalize();
      var parent = project.getParent();
      if (directory.isBlank() || parent == null || !Files.isDirectory(parent)) {
        return Reply.usage("Choose a new project directory under an existing parent.");
      }
      var stage = Files.createTempDirectory(parent, ".investigation-");
      try {
        Files.createDirectories(stage.resolve("src/main/java/example"));
        for (var file : FILES) {
          Files.writeString(stage.resolve(file), Packaged.source("examples/investigation/" + file));
        }
        Files.move(stage, project);
      } finally {
        if (Files.exists(stage)) {
          try (var tree = Files.walk(stage)) {
            for (var path : tree.sorted(Comparator.reverseOrder()).toList()) {
              Files.delete(path);
            }
          }
        }
      }
      return Reply.ok(
              Map.of("directory", project.toString(), "files", FILES),
              "Created "
                  + project
                  + ". Review README.md and the Java sources. Build with Oracle GraalVM and Binaryen.")
          .then(Reply.command("build", "--project", project.toString(), "--sources", "--sizes"));
    } catch (FileAlreadyExistsException exists) {
      return Reply.fail(
          4, "examples.exists", "The destination exists. Choose a new directory.", List.of());
    } catch (InvalidPathException invalid) {
      return Reply.usage("Choose a valid project directory.");
    } catch (IOException failure) {
      return Reply.fail(4, "examples.write", failure.toString(), List.of());
    }
  }
}
