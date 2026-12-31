package dev.nthings.tessera.cli.process;

import dev.nthings.tessera.cli.protocol.Project;
import dev.nthings.tessera.webimage.WebImageBuild;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/// Compile a single source tree against the installed CLI. Keep classes private to this run so
/// deleting a type never leaves it on the runtime path. Web Image archives retain their own cache.
final class JavaProject {
  private JavaProject() {}

  static String compile(
      Path root,
      Scratch work,
      Path classes,
      Path runtime,
      boolean sources,
      Map<String, String> environment)
      throws IOException, InterruptedException {
    String[] libraries = {"examples/common", "examples/static", "examples/live"};
    var path = Installation.jars(libraries);
    var javac =
        new ArrayList<>(
            List.of(
                Scratch.javaTool("javac"),
                "-proc:none",
                "-encoding",
                "UTF-8",
                "-cp",
                path,
                "--module-path",
                Installation.modules(libraries),
                "--add-modules",
                "dev.nthings.tessera.compiler,dev.nthings.tessera.browser",
                "-d",
                Files.createDirectory(classes).toString()));
    var source = root.resolve("src/main/java");
    if (!Files.isDirectory(source)) {
      return "Place the application sources in src/main/java.";
    }
    try (var files = Files.walk(source)) {
      files
          .filter(p -> p.toString().endsWith(".java") && Files.isRegularFile(p))
          .sorted()
          .map(Path::toString)
          .forEach(javac::add);
    }
    var error = work.run(javac, root, 120);
    if (!error.isEmpty()) {
      return error;
    }
    Files.writeString(runtime, path);
    var entries = root.resolve("web-images.properties");
    if (!Files.isRegularFile(entries)) {
      return "";
    }
    return work.run(
        List.of(
            Scratch.javaTool("java"),
            "-Dtessera.sources=" + sources,
            "-cp",
            classes + File.pathSeparator + path,
            WebImageBuild.class.getName(),
            entries.toString(),
            classes.toString(),
            root.resolve(Project.outputs(sources)).toString()),
        root,
        1200,
        environment);
  }
}
