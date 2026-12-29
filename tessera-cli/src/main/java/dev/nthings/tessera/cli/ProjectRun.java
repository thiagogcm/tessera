package dev.nthings.tessera.cli;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/// Project commands explicitly opt into Maven and application code. The child processes never write
/// to the CLI's result stream.
record ProjectRun(Path root, Path module, String site, boolean resolve) {
  private static final String CLASSPATH = "target/tessera-runtime.path";

  static Reply open(Path selected, boolean resolve, ProjectCommands command)
      throws InterruptedException {
    if (!Files.isRegularFile(selected.resolve("tessera.properties"))) {
      return Reply.fail(
          3,
          "project.missing",
          "Choose a Maven root containing tessera.properties with --project.",
          List.of(Reply.command("schema")));
    }
    try {
      Path root = selected.toRealPath();
      var config = new Properties();
      try (var reader = Files.newBufferedReader(root.resolve("tessera.properties"))) {
        config.load(reader);
      }
      var site = config.getProperty("site", "").strip();
      var module = config.getProperty("module", ".").strip();
      var folder = root.resolve(module).normalize();
      if (!javax.lang.model.SourceVersion.isName(site)
          || !Files.isRegularFile(root.resolve("pom.xml"))
          || !folder.startsWith(root)
          || !Files.isRegularFile(folder.resolve("pom.xml"))) {
        return Reply.fail(
            4,
            "project.config",
            "Set site to a SiteProject class and module to its Maven directory.",
            List.of());
      }
      return command.execute(new ProjectRun(root, folder, site, resolve));
    } catch (IOException failure) {
      return Reply.fail(4, "project.io", failure.toString(), List.of(Reply.command("doctor")));
    }
  }

  Reply invoke(ProjectCommands.Request request) throws InterruptedException {
    try {
      var lib = Catalog.libraries();
      var browser = lib.resolveSibling("browser");
      boolean inspect = request instanceof ProjectCommands.Measure;
      if (inspect && !Files.isDirectory(browser)) {
        return Browsers.unavailable();
      }
      var work = Files.createTempDirectory("tessera-project-");
      try {
        var log = work.resolve("build.log");
        var failure = ChildProcess.run(maven(), root, log, 300);
        if (!failure.isEmpty()) {
          return Reply.fail(4, "project.build", failure, List.of());
        }
        var classes = module.resolve("target/classes");
        var dependencies = Files.readString(module.resolve(CLASSPATH)).strip();
        String path =
            lib.resolve("*")
                + File.pathSeparator
                + (inspect ? browser.resolve("*") + File.pathSeparator : "")
                + classes
                + File.pathSeparator
                + dependencies;
        var result = work.resolve("reply.json");
        var cmd =
            List.of(
                ChildProcess.javaTool("java"),
                "-cp",
                path,
                ProjectWorker.class.getName(),
                site,
                request.getClass().getSimpleName(),
                Catalog.JSON.toJson(request),
                result.toString());
        failure = ChildProcess.run(cmd, root, log, 300);
        if (!failure.isEmpty()) {
          return Reply.fail(4, "project.worker", failure, List.of());
        }
        if (!Files.isRegularFile(result)) {
          return Reply.fail(4, "project.worker", "Site exited without a result.", List.of());
        }
        return Catalog.JSON.fromJson(Files.readString(result), Reply.class);
      } finally {
        Files.deleteIfExists(work.resolve("build.log"));
        Files.deleteIfExists(work.resolve("reply.json"));
        Files.delete(work);
      }
    } catch (IOException | URISyntaxException failure) {
      return Reply.fail(4, "project.io", failure.toString(), List.of(Reply.command("doctor")));
    }
  }

  private List<String> maven() {
    boolean windows = System.getProperty("os.name").startsWith("Windows");
    var wrapper = root.resolve(windows ? "mvnw.cmd" : "mvnw");
    var command = new ArrayList<String>();
    command.add(Files.exists(wrapper) ? wrapper.toString() : windows ? "mvn.cmd" : "mvn");
    command.addAll(List.of("-B", "-ntp", "-q", "-Dmaven.test.skip=true"));
    if (!resolve) {
      command.add("--offline");
    }
    if (!root.equals(module)) {
      command.addAll(List.of("-pl", "./" + root.relativize(module), "-am"));
    }
    command.addAll(
        List.of(
            "package",
            "org.apache.maven.plugins:maven-dependency-plugin:3.9.0:build-classpath",
            "-DincludeScope=runtime",
            "-Dmdep.outputFile=" + CLASSPATH));
    return command;
  }
}
