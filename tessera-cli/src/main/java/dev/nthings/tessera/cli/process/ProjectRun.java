package dev.nthings.tessera.cli.process;

import com.google.gson.Gson;
import dev.nthings.tessera.cli.protocol.Exchange;
import dev.nthings.tessera.cli.protocol.Project;
import dev.nthings.tessera.cli.protocol.Reply;
import dev.nthings.tessera.cli.protocol.Request;
import dev.nthings.tessera.cli.publication.ProjectInputs;
import dev.nthings.tessera.cli.publication.Publications;
import dev.nthings.tessera.cli.worker.ProjectWorker;
import java.io.File;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/// Project commands explicitly opt into compilation and application code. The child processes never
/// write to the CLI's result stream.
public record ProjectRun(
    Project project,
    Path module,
    String site,
    String profile,
    boolean javac,
    boolean resolve,
    boolean reuse) {
  private static boolean validName(String name) {
    return name.isEmpty() || name.matches("[A-Za-z0-9][A-Za-z0-9_-]*");
  }

  private Path root() {
    return project.root();
  }

  /// The class path Maven writes for the module, relative to it.
  private String classpathFile(boolean sources) {
    var target = project.target();
    return Project.outputs(sources)
        + "/tessera-runtime"
        + (target.isEmpty() ? "" : "-" + target)
        + ".path";
  }

  @FunctionalInterface
  public interface Operation {
    Reply execute(ProjectRun project) throws InterruptedException;
  }

  public static Reply open(
      Path selected, String target, boolean resolve, boolean reuse, Operation command)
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
                .map(k -> k.equals("site") ? "" : k.substring(0, k.length() - 5))
                .map(name -> new Project(root, name, false).command("routes"))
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
          new ProjectRun(
              new Project(root, target, !javac), folder, site, profile, javac, resolve, reuse));
    } catch (IOException failure) {
      return Reply.fail(4, "project.io", failure.toString(), List.of(Reply.command("doctor")));
    }
  }

  public Reply invoke(Request request) throws InterruptedException {
    var reply = execute(request);
    if (reply.exit() != 0 && request instanceof Request.Publish publish) {
      return Publications.lastGood(project, publish.sources())
          .map(id -> reply.explainFailure("Keeping snapshot " + id + ". "))
          .orElse(reply);
    }
    return reply;
  }

  private Reply execute(Request request) throws InterruptedException {
    try {
      return switch (request) {
        case Request.Saved saved -> replay(saved);
        case Request.Live live -> exclusive(live);
      };
    } catch (IOException failure) {
      return Reply.fail(4, "project.io", failure.toString(), List.of(Reply.command("doctor")));
    }
  }

  private Reply exclusive(Request.Live request) throws IOException, InterruptedException {
    var lock = Files.createDirectories(root().resolve("target")).resolve("tessera-project.lock");
    try (var channel = FileChannel.open(lock, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        // Nobody retries the build of a live preview, so it waits for its turn.
        var lease = request instanceof Request.Preview ? channel.lock() : channel.tryLock()) {
      if (lease == null) {
        return Reply.fail(
            4,
            "project.busy",
            "A Tessera command is building this project. Retry the same command after it finishes.",
            List.of());
      }
      if (request instanceof Request.Measure && !Installation.browserTools()) {
        return withoutBrowserTools();
      }
      try (var work = Scratch.create("tessera-project-")) {
        var exchange = new Exchange(work.folder());
        return answer(request, work, exchange).withImages(exchange.imageDecisions());
      }
    }
  }

  /// The answer of a command that needs a browser while its tools are missing.
  public static Reply withoutBrowserTools() {
    return Reply.fail(
        4,
        "browser.tools",
        "Extract the matching tessera-browsers archive into browser/ next to bin/.",
        List.of(Reply.command("version")));
  }

  // Only the packaged libraries can participate in replay, even during a project clean.
  private Reply replay(Request.Saved request) throws IOException, InterruptedException {
    if (!Installation.browserTools()) {
      return withoutBrowserTools();
    }
    try (var work = Scratch.create("tessera-project-")) {
      return launch(
          request,
          work,
          new Exchange(work.folder()),
          Installation.jars("lib", "examples/common", "examples/static", "browser"),
          false);
    }
  }

  private Reply answer(Request.Live request, Scratch work, Exchange exchange)
      throws IOException, InterruptedException {
    // A release can still be inspected, with live origins unavailable. Never select a
    // development image for a release, even when it was built more recently.
    boolean sources =
        request.sources() && !(reuse && !Files.isRegularFile(module.resolve(classpathFile(true))));
    var classes = javac ? work.resolve("classes") : module.resolve("target/classes");
    var classpath = javac ? work.resolve("runtime.path") : module.resolve(classpathFile(sources));
    if (!reuse) {
      Files.deleteIfExists(classpath);
      var environment = Map.of("TESSERA_IMAGE_REPORT", exchange.images().toString());
      var failure =
          javac
              ? JavaProject.compile(root(), work, classes, classpath, sources, environment)
              : work.run(maven(sources), root(), 1200, environment);
      if (!failure.isEmpty()) {
        return Reply.fail(4, "project.build", failure, List.of());
      }
    }
    if (!Files.isDirectory(classes) || !Files.isRegularFile(classpath)) {
      return Reply.fail(
          4,
          "project.unbuilt",
          "Run the project command without --reuse to prepare its classes and dependencies.",
          List.of(project.command("routes")));
    }
    // The worker shares its classpath with the project, so it brings no command library.
    var path = new ArrayList<String>();
    path.add(Installation.library(ProjectWorker.class).toString());
    path.add(Installation.library(Gson.class).toString());
    if (request instanceof Request.Measure) {
      path.add(Installation.jars("browser"));
    }
    if (!(request instanceof Request.Publish publish)) {
      path.add(classes.toString());
      path.add(Files.readString(classpath).strip());
      return launch(request, work, exchange, String.join(File.pathSeparator, path), sources);
    }
    try {
      path.add(ProjectInputs.freeze(root(), classes, classpath, sources, work.folder()));
    } catch (NoSuchFileException removed) {
      return ProjectInputs.changed(project, publish);
    }
    var reply = launch(request, work, exchange, String.join(File.pathSeparator, path), sources);
    return reply.exit() == 0 || ProjectInputs.read(work.folder()).unchanged(root())
        ? reply
        : ProjectInputs.changed(project, publish);
  }

  private Reply launch(
      Request request, Scratch work, Exchange exchange, String path, boolean sources)
      throws IOException, InterruptedException {
    exchange.ask(new Exchange.Question(site, project, request));
    var command =
        List.of(
            Scratch.javaTool("java"),
            "-Dtessera.sources=" + sources,
            "-cp",
            path,
            ProjectWorker.class.getName(),
            work.folder().toString());
    var failure = work.run(command, root(), 300);
    var reply = exchange.answer();
    if (failure.isEmpty() && reply != null) {
      return reply;
    }
    return Reply.fail(
        4,
        "project.worker",
        failure.isEmpty() ? "Site exited without a result." : failure,
        List.of());
  }

  private List<String> maven(boolean sources) {
    boolean windows = System.getProperty("os.name").startsWith("Windows");
    var wrapper = root().resolve(windows ? "mvnw.cmd" : "mvnw");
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
    if (!root().equals(module)) {
      command.addAll(List.of("-pl", "./" + root().relativize(module), "-am"));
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
