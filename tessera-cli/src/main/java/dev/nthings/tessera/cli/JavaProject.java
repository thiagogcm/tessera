package dev.nthings.tessera.cli;

import dev.nthings.tessera.webimage.WebImageBuild;
import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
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
      Path root, Path classes, Path runtime, boolean sources, Path log, Path images)
      throws IOException, InterruptedException, URISyntaxException {
    var libraries = Catalog.libraries().resolveSibling("examples");
    var path =
        String.join(
            File.pathSeparator,
            ChildProcess.jarsIn(libraries.resolve("common")),
            ChildProcess.jarsIn(libraries.resolve("static")),
            ChildProcess.jarsIn(libraries.resolve("live")));
    var javac =
        new ArrayList<>(
            List.of(
                ChildProcess.javaTool("javac"),
                "-proc:none",
                "-encoding",
                "UTF-8",
                "-cp",
                path,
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
    var error = ChildProcess.run(javac, root, log, 120);
    if (!error.isEmpty()) {
      return error;
    }
    Files.writeString(runtime, path);
    var entries = root.resolve("web-images.properties");
    if (!Files.isRegularFile(entries)) {
      return "";
    }
    var output = root.resolve(sources ? "target/inspection" : "target");
    return ChildProcess.run(
        List.of(
            ChildProcess.javaTool("java"),
            "-Dtessera.sources=" + sources,
            "-cp",
            classes + File.pathSeparator + path,
            WebImageBuild.class.getName(),
            entries.toString(),
            classes.toString(),
            output.toString()),
        root,
        log,
        1200,
        Map.of("TESSERA_IMAGE_REPORT", images.toString()));
  }
}
