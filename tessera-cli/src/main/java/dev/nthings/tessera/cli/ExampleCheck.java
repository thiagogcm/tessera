package dev.nthings.tessera.cli;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/// Run only the installed sources, independent of the caller's project, classpath and working tree.
final class ExampleCheck {
  private ExampleCheck() {}

  private record Checks(List<String> examples, List<String> paths, String output) {}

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
    try {
      var home =
          Path.of(ExampleCheck.class.getProtectionDomain().getCodeSource().getLocation().toURI())
              .getParent()
              .getParent();
      var work = Files.createTempDirectory("tessera-examples-");
      try {
        return check(home.resolve("examples"), work, examples, output);
      } finally {
        try (var files = Files.walk(work)) {
          for (var file : files.sorted(Comparator.reverseOrder()).toList()) {
            Files.delete(file);
          }
        }
      }
    } catch (FileAlreadyExistsException error) {
      return Reply.fail(
          4, "output.exists", "Choose a new file. " + output + " already exists.", List.of());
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
    String libraries =
        path(jars.resolve("common")) + File.pathSeparator + path(jars.resolve(group));
    var descriptor = "examples/" + group + "/module-info.java";
    Files.writeString(work.resolve("module-info.java"), Catalog.source(descriptor));
    var sources = new ArrayList<String>();
    for (var task : examples) {
      String filename = task.example() + ".java";
      Files.writeString(work.resolve(filename), Catalog.source(task.path()));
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
    String text = "Passed on classpath and module path\n" + String.join(", ", names);
    if (!output.isEmpty()) {
      Files.copy(work.resolve("target/inspect-example.html"), Path.of(output));
      text += "\nSaved " + output;
    }
    return Reply.ok(new Checks(names, modes, output), text);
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
    command.add(Path.of(System.getProperty("java.home"), "bin", tool).toString());
    command.addAll(args);
    var log = work.resolve("log");
    var process =
        new ProcessBuilder(command)
            .directory(work.toFile())
            .redirectErrorStream(true)
            .redirectOutput(log.toFile())
            .start();
    try {
      if (!process.waitFor(90, TimeUnit.SECONDS)) {
        return tool + " timed out";
      }
      if (process.exitValue() == 0) {
        return "";
      }
      return tool
          + " exited "
          + process.exitValue()
          + "\n"
          + Files.readString(log, StandardCharsets.UTF_8);
    } finally {
      if (process.isAlive()) {
        process.destroyForcibly().waitFor();
      }
    }
  }
}
