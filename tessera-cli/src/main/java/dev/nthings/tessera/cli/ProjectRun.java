package dev.nthings.tessera.cli;

import com.google.gson.Gson;
import dev.nthings.tessera.cli.protocol.Packaged;
import dev.nthings.tessera.cli.protocol.Reply;
import dev.nthings.tessera.cli.protocol.Request;
import dev.nthings.tessera.cli.publication.ProjectInputs;
import dev.nthings.tessera.cli.publication.Publications;
import dev.nthings.tessera.cli.worker.ProjectWorker;
import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;

/// Project commands explicitly opt into compilation and application code. The child processes never
/// write to the CLI's result stream.
record ProjectRun(
    Path root,
    Path module,
    String site,
    String target,
    String profile,
    boolean javac,
    boolean resolve,
    boolean reuse) {
  private static boolean validName(String name) {
    return name.isEmpty() || name.matches("[A-Za-z0-9][A-Za-z0-9_-]*");
  }

  private String classpathFile(boolean sources) {
    return (sources ? "target/inspection/" : "target/")
        + "tessera-runtime"
        + (target.isEmpty() ? "" : "-" + target)
        + ".path";
  }

  @FunctionalInterface
  interface Operation {
    Reply execute(ProjectRun project) throws InterruptedException;
  }

  static Reply open(Path selected, String target, boolean resolve, boolean reuse, Operation command)
      throws InterruptedException {
    if (!validName(target)) {
      return Reply.usage("Use a target name such as web.");
    }
    if (!Files.isRegularFile(selected.resolve("tessera.properties"))) {
      return Reply.fail(
          3,
          "project.missing",
          "Choose a project root containing tessera.properties with --project.",
          List.of(Reply.command("schema")));
    }
    try {
      Path root = selected.toRealPath();
      var config = new Properties();
      try (var reader = Files.newBufferedReader(root.resolve("tessera.properties"))) {
        config.load(reader);
      }
      String prefix = target.isEmpty() ? "" : target + ".";
      if (!target.isEmpty() && !config.containsKey(prefix + "site")) {
        return Reply.fail(
            3,
            "project.target",
            "No " + prefix + "site in tessera.properties.",
            config.stringPropertyNames().stream()
                .filter(k -> k.equals("site") || k.endsWith(".site"))
                .sorted()
                .map(
                    k -> Reply.routes(root, k.equals("site") ? "" : k.substring(0, k.length() - 5)))
                .toList());
      }
      var site = config.getProperty(prefix + "site", "").strip();
      var module = config.getProperty(prefix + "module", ".").strip();
      var profile = config.getProperty(prefix + "profile", "").strip();
      if (!validName(profile)) {
        return Reply.fail(
            4, "project.config", "Set " + prefix + "profile to a single Maven profile.", List.of());
      }
      var folder = root.resolve(module).normalize();
      var build = config.getProperty(prefix + "build", "maven").strip();
      if (!build.equals("maven") && !build.equals("javac")) {
        return Reply.usage("Choose build=maven or build=javac in tessera.properties.");
      }
      boolean javac = build.equals("javac");
      if (javac && (resolve || reuse || !folder.equals(root) || !profile.isEmpty())) {
        return Reply.usage(
            "A javac project uses the CLI libraries. Omit module, profile, --resolve and --reuse.");
      }
      if (!javax.lang.model.SourceVersion.isName(site)) {
        return Reply.fail(
            4, "project.config", "Set " + prefix + "site to a SiteProject class.", List.of());
      }
      if (!javac
          && (!folder.startsWith(root)
              || !Files.isRegularFile(root.resolve("pom.xml"))
              || !Files.isRegularFile(folder.resolve("pom.xml")))) {
        return Reply.fail(
            4,
            "project.config",
            "Choose a Maven root with a pom.xml and set "
                + prefix
                + "module to a Maven directory within that root.",
            List.of());
      }
      return command.execute(
          new ProjectRun(root, folder, site, target, profile, javac, resolve, reuse));
    } catch (IOException failure) {
      return Reply.fail(4, "project.io", failure.toString(), List.of(Reply.command("doctor")));
    }
  }

  Reply invoke(Request request) throws InterruptedException {
    if (request.replay()) {
      return execute(request);
    }
    var reply = exclusive(request);
    if (reply.exit() != 0 && request instanceof Request.Publish publish) {
      return Publications.lastGood(root, target, publish.sources())
          .map(id -> reply.explainFailure("Keeping snapshot " + id + ". "))
          .orElse(reply);
    }
    return reply;
  }

  private Reply exclusive(Request request) throws InterruptedException {
    try {
      var lock = Files.createDirectories(root.resolve("target")).resolve("tessera-project.lock");
      try (var channel =
              FileChannel.open(lock, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
          var lease = channel.tryLock()) {
        if (lease != null) {
          return execute(request);
        }
      }
    } catch (java.nio.channels.OverlappingFileLockException busy) {
      // Another command in this JVM holds the same project lease.
    } catch (IOException failure) {
      return Reply.fail(4, "project.io", failure.toString(), List.of(Reply.command("doctor")));
    }
    return Reply.fail(
        4,
        "project.busy",
        "A Tessera command is building this project. Retry the same command after it finishes.",
        List.of());
  }

  private Reply execute(Request request) throws InterruptedException {
    try {
      var browser = Catalog.libraries().resolveSibling("browser");
      boolean inspect = request instanceof Request.Measure || request.replay();
      if (inspect && !Files.isDirectory(browser)) {
        return Browsers.unavailable();
      }
      var work = Files.createTempDirectory("tessera-project-");
      try {
        var log = work.resolve("build.log");
        var images = Files.createFile(work.resolve("images.log"));
        String path;
        boolean sources = request.preview();
        if (request.replay()) {
          // Only the packaged libraries can participate in replay, even during a project clean.
          var examples = browser.resolveSibling("examples");
          path =
              String.join(
                  File.pathSeparator,
                  ChildProcess.jarsIn(Catalog.libraries()),
                  ChildProcess.jarsIn(examples.resolve("common")),
                  ChildProcess.jarsIn(examples.resolve("static")),
                  ChildProcess.jarsIn(browser));
        } else {
          var classes = javac ? work.resolve("classes") : module.resolve("target/classes");
          // A release can still be inspected, with live origins unavailable. Never select a
          // development image for a release, even when it was built more recently.
          if (reuse && sources && !Files.isRegularFile(module.resolve(classpathFile(true)))) {
            sources = false;
          }
          var classpath =
              javac ? work.resolve("runtime.path") : module.resolve(classpathFile(sources));
          if (!reuse) {
            Files.deleteIfExists(classpath);
            var failure =
                javac
                    ? JavaProject.compile(root, classes, classpath, sources, log, images)
                    : ChildProcess.run(
                        maven(sources),
                        root,
                        log,
                        1200,
                        java.util.Map.of("TESSERA_IMAGE_REPORT", images.toString()));
            if (!failure.isEmpty()) {
              return Reply.fail(4, "project.build", failure, List.of())
                  .withImages(Files.readAllLines(images));
            }
          }
          if (!Files.isDirectory(classes) || !Files.isRegularFile(classpath)) {
            return Reply.fail(
                4,
                "project.unbuilt",
                "Run the project command without --reuse to prepare its classes and dependencies.",
                List.of(Reply.routes(root, target)));
          }
          String runtime;
          if (request instanceof Request.Publish publish) {
            try {
              runtime = ProjectInputs.freeze(root, classes, classpath, sources, work);
            } catch (IOException | java.io.UncheckedIOException unstable) {
              return ProjectInputs.changed(root, target, publish)
                  .withImages(Files.readAllLines(images));
            }
          } else {
            runtime = classes + File.pathSeparator + Files.readString(classpath).strip();
          }
          // The worker shares its classpath with the project, so it brings no command library.
          path =
              Catalog.library(ProjectWorker.class)
                  + File.pathSeparator
                  + Catalog.library(Gson.class)
                  + File.pathSeparator
                  + (inspect ? ChildProcess.jarsIn(browser) + File.pathSeparator : "")
                  + runtime;
        }
        var result = work.resolve("reply.json");
        var cmd =
            List.of(
                ChildProcess.javaTool("java"),
                "-Dtessera.sources=" + sources,
                "-cp",
                path,
                ProjectWorker.class.getName(),
                site,
                request.getClass().getSimpleName(),
                Packaged.JSON.toJson(request),
                result.toString(),
                target);
        var failure = ChildProcess.run(cmd, root, log, 300);
        var reply =
            !failure.isEmpty() || !Files.isRegularFile(result)
                ? Reply.fail(
                    4,
                    "project.worker",
                    failure.isEmpty() ? "Site exited without a result." : failure,
                    List.of())
                : Packaged.JSON.fromJson(Files.readString(result), Reply.class);
        var problem = reply.error();
        if (problem != null
            && !problem.code().equals("project.inputsChanged")
            && request instanceof Request.Publish publish
            && !ProjectInputs.read(work).unchanged(root)) {
          reply = ProjectInputs.changed(root, target, publish);
        }
        return reply.withImages(Files.readAllLines(images));
      } finally {
        try (var files = Files.walk(work)) {
          for (var file : files.sorted(Comparator.reverseOrder()).toList()) {
            Files.deleteIfExists(file);
          }
        }
      }
    } catch (IOException | URISyntaxException failure) {
      return Reply.fail(4, "project.io", failure.toString(), List.of(Reply.command("doctor")));
    }
  }

  private List<String> maven(boolean sources) {
    boolean windows = System.getProperty("os.name").startsWith("Windows");
    var wrapper = root.resolve(windows ? "mvnw.cmd" : "mvnw");
    var command = new ArrayList<String>();
    command.add(Files.exists(wrapper) ? wrapper.toString() : windows ? "mvn.cmd" : "mvn");
    command.addAll(List.of("-B", "-ntp", "-q", "-Dmaven.test.skip=true"));
    if (sources) {
      command.add("-Dtessera.sources=true");
    }
    if (!resolve) {
      command.add("--offline");
    }
    if (!profile.isEmpty()) {
      command.add("-P" + profile);
    }
    if (!root.equals(module)) {
      command.addAll(List.of("-pl", "./" + root.relativize(module), "-am"));
    }
    command.addAll(
        List.of(
            "package",
            "org.apache.maven.plugins:maven-dependency-plugin:3.9.0:build-classpath",
            "-DincludeScope=runtime",
            "-Dmdep.outputFile=" + classpathFile(sources)));
    return command;
  }
}
