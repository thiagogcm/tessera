package dev.nthings.tessera.cli;

import static dev.nthings.tessera.cli.JsonReply.list;
import static dev.nthings.tessera.cli.JsonReply.strings;
import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.nthings.tessera.cli.protocol.Project;
import dev.nthings.tessera.cli.publication.Publications;
import dev.nthings.tessera.compiler.SiteProject;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.io.TempDir;

/// Runs the packaged `tessera` command in a fresh directory.
abstract class CommandLineSuite {
  @TempDir Path directory;

  /// The unpacked CLI whose command this test runs.
  Path installation = Path.of("target/tessera").toAbsolutePath();

  /// Variables the commands of this test run with.
  final Map<String, String> environment = new HashMap<>();

  /// Makes the directory a built project that publishes `site`, and returns its target directory.
  final Path project(Class<? extends SiteProject> site) throws IOException {
    Files.writeString(directory.resolve("pom.xml"), "<project/>");
    Files.writeString(directory.resolve("tessera.properties"), "site=" + site.getName());
    var target = Files.createDirectories(directory.resolve("target"));
    Files.createDirectories(target.resolve("classes"));
    var packaged = Path.of("target/tessera/examples").toAbsolutePath();
    Files.writeString(
        target.resolve("tessera-runtime.path"),
        String.join(
            File.pathSeparator,
            Path.of("target/test-classes").toAbsolutePath().toString(),
            packaged.resolve("common") + "/*",
            packaged.resolve("static") + "/*"));
    return target;
  }

  /// Makes the directory a project that compiles without Maven, and returns its only source file.
  final Path sources() throws IOException {
    Files.writeString(directory.resolve("tessera.properties"), "build=javac\nsite=example.Site");
    var folder = Files.createDirectories(directory.resolve("src/main/java/example"));
    return Files.writeString(
        folder.resolve("Site.java"),
        """
        package example;
        import dev.nthings.tessera.compiler.SiteProject;
        import dev.nthings.tessera.core.Elements;
        import dev.nthings.tessera.page.PageDocument;
        import dev.nthings.tessera.site.SiteDefinition;
        import dev.nthings.tessera.site.SiteRoute;

        public class Site implements SiteProject {
          public SiteDefinition definition() {
            var page = PageDocument.of("Services", Elements.h1("Billing"));
            return SiteDefinition.of(SiteRoute.of("/", page));
          }
        }
        """);
  }

  /// The published snapshot `id` of the project.
  final Publications.Publication snapshot(String id) throws IOException {
    return Publications.load(new Project(directory, "", true), id, "");
  }

  /// Runs the command a reply suggests.
  final JsonObject follow(JsonArray argv) throws Exception {
    return invoke(0, strings(argv));
  }

  /// Runs the command the first suggestion of `reply` names.
  final JsonObject followNext(JsonObject reply) throws Exception {
    return follow(list(reply, "next.0"));
  }

  final JsonObject run(int exit, String... args) throws Exception {
    var argv = new ArrayList<>(List.of("tessera", "--json"));
    argv.addAll(List.of(args));
    return invoke(exit, argv);
  }

  final JsonObject invoke(int exit, List<String> argv) throws IOException, InterruptedException {
    return JsonParser.parseString(execute(exit, argv)).getAsJsonObject();
  }

  /// Starts a command that a test stops or reads while it runs.
  final Process start(String... args) throws IOException {
    var argv = new ArrayList<>(List.of("tessera", "--json"));
    argv.addAll(List.of(args));
    return process(argv).redirectError(ProcessBuilder.Redirect.DISCARD).start();
  }

  private ProcessBuilder process(List<String> argv) {
    assertThat(argv.getFirst()).isEqualTo("tessera");
    var command = new ArrayList<>(argv);
    var name = System.getProperty("os.name").startsWith("Windows") ? "tessera.cmd" : "tessera";
    command.set(0, installation.resolve("bin").resolve(name).toString());
    var builder = new ProcessBuilder(command).directory(directory.toFile());
    builder.environment().put("JAVA_HOME", System.getProperty("java.home"));
    builder.environment().putAll(environment);
    return builder;
  }

  final String execute(int exit, List<String> argv) throws IOException, InterruptedException {
    var stdout = Files.createTempFile(directory, "stdout", ".log");
    var stderr = Files.createTempFile(directory, "stderr", ".log");
    var builder = process(argv).redirectOutput(stdout.toFile()).redirectError(stderr.toFile());
    builder.environment().put("PATH", directory.toString());
    var process = builder.start();
    process.getOutputStream().close();
    if (!process.waitFor(60, TimeUnit.SECONDS)) {
      process.destroyForcibly();
      throw new AssertionError("CLI did not finish " + argv);
    }
    var output = Files.readString(stdout);
    assertThat(process.exitValue()).as("%s %s", output, Files.readString(stderr)).isEqualTo(exit);
    return output;
  }
}
