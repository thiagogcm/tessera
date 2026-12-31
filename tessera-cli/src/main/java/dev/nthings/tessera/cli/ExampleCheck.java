package dev.nthings.tessera.cli;

import dev.nthings.tessera.cli.protocol.Packaged;
import dev.nthings.tessera.cli.protocol.Reply;
import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/// Run only the installed sources, independent of the caller's project, classpath and working tree.
final class ExampleCheck {
  private ExampleCheck() {}

  private record Checks(
      List<String> examples, List<String> paths, String output, String execution) {}

  static Reply run(String name, String output) throws InterruptedException {
    if (!output.isEmpty() && !name.equals("inspect")) {
      return Reply.usage("--output applies to the inspect example");
    }
    var examples =
        Example.TASKS.stream()
            .filter(t -> t.name().equals(name) || t.group().equals(name))
            .toList();
    if (examples.isEmpty()) {
      return Example.unknown(name);
    }
    return temporary((jars, work) -> check(jars, work, examples, output));
  }

  static Reply guide(String output) throws InterruptedException {
    return temporary((jars, work) -> {
      var target = Path.of(output).toAbsolutePath().normalize();
      var guide = Example.named("guide").orElseThrow();
      var source = Files.createDirectory(work.resolve("example")).resolve("Guide.java");
      Files.writeString(source, Packaged.source(guide.path()));
      String failure =
          execute(
              work,
              "java",
              List.of(
                  "--class-path",
                  libraries(jars, guide.group()),
                  source.toString(),
                  target.toString()));
      if (!failure.isEmpty()) {
        return Reply.fail(
            4, "guide.publish", failure, List.of(Reply.command("examples", "show", "guide")));
      }
      return Reply.ok(java.util.Map.of("output", target.toString()), "Published guide to " + target)
          .then(Reply.command("examples", "show", "guide"));
    });
  }

  private interface Task {
    Reply run(Path jars, Path work) throws IOException, InterruptedException;
  }

  private static Reply temporary(Task task) throws InterruptedException {
    try {
      var jars = Catalog.libraries().resolveSibling("examples");
      var work = Files.createTempDirectory("tessera-examples-");
      try {
        return task.run(jars, work);
      } finally {
        try (var files = Files.walk(work)) {
          for (var file : files.sorted(Comparator.reverseOrder()).toList()) {
            Files.delete(file);
          }
        }
      }
    } catch (FileAlreadyExistsException error) {
      return Reply.fail(
          4,
          "output.exists",
          "Choose a new file. " + error.getFile() + " already exists.",
          List.of());
    } catch (InvalidPathException error) {
      return Reply.usage(error.getMessage());
    } catch (IOException | URISyntaxException error) {
      return Reply.fail(4, "example.io", error.toString(), List.of(Reply.command("doctor")));
    }
  }

  private static Reply check(Path jars, Path work, List<Example> examples, String output)
      throws IOException, InterruptedException {
    var group = examples.getFirst().group();
    String module = group.equals("static") ? "example.pages" : "example.live";
    String libraries = libraries(jars, group);
    var descriptor = "examples/" + group + "/module-info.java";
    Files.writeString(work.resolve("module-info.java"), Packaged.source(descriptor));
    var sources = new ArrayList<String>();
    for (var task : examples) {
      String filename = task.example() + ".java";
      Files.writeString(work.resolve(filename), Packaged.source(task.path()));
      sources.add(filename);
    }
    var modes = List.of("class-path", "module-path");
    for (var mode : modes) {
      boolean modular = mode.equals("module-path");
      var compile =
          new ArrayList<>(
              List.of("-proc:none", "-encoding", "UTF-8", "-d", mode, "--" + mode, libraries));
      if (modular) {
        compile.addAll(List.of("--class-path", "empty", "module-info.java"));
      }
      compile.addAll(sources);
      var failure = execute(work, "javac", compile);
      if (!failure.isEmpty()) {
        return Reply.fail(
            4, "example.compile", mode + "\n" + failure, List.of(Reply.command("doctor")));
      }
      for (var task : examples) {
        var run =
            new ArrayList<>(List.of("-ea", "--" + mode, mode + File.pathSeparator + libraries));
        String main = "example." + task.example();
        if (modular) {
          run.addAll(List.of("--class-path", "empty", "--module", module + "/" + main));
        } else {
          run.add(main);
        }
        failure = execute(work, "java", run);
        if (!failure.isEmpty()) {
          return Reply.fail(
              4,
              "example.run",
              task.name() + " on " + mode + "\n" + failure,
              List.of(Reply.command("examples", "show", task.name())));
        }
      }
    }
    var names = examples.stream().map(Example::name).toList();
    String text = "Passed on the JVM using classpath and module path\n" + String.join(", ", names);
    if (!output.isEmpty()) {
      Files.copy(work.resolve("target/inspect-example.html"), Path.of(output));
      text += "\nSaved " + output;
    }
    return Reply.ok(new Checks(names, modes, output, "jvm"), text);
  }

  private static String libraries(Path jars, String group) throws IOException {
    return path(jars.resolve("common")) + File.pathSeparator + path(jars.resolve(group));
  }

  private static String path(Path directory) throws IOException {
    try (var files = Files.list(directory)) {
      return files
          .filter(path -> path.toString().endsWith(".jar"))
          .sorted()
          .map(Path::toString)
          .collect(Collectors.joining(File.pathSeparator));
    }
  }

  private static String execute(Path work, String tool, List<String> args)
      throws IOException, InterruptedException {
    var command = new ArrayList<String>();
    command.add(ChildProcess.javaTool(tool));
    command.addAll(args);
    return ChildProcess.run(command, work, work.resolve("log"), 90);
  }
}
