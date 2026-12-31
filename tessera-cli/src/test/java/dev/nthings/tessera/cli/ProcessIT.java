package dev.nthings.tessera.cli;

import static dev.nthings.tessera.cli.JsonReply.list;
import static dev.nthings.tessera.cli.JsonReply.object;
import static dev.nthings.tessera.cli.JsonReply.text;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.nthings.tessera.compiler.SiteProject;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Commands and the project they run")
class ProcessIT extends CommandLineSuite {
  @Test
  @DisplayName("an inspection of a project without Maven leads to the next one")
  void followsAnInspection() throws Exception {
    sources();
    var layout = followNext(run(0, "inspect", "/", "--accessibility"));
    assertThat(list(layout, "data.viewports").toString()).contains("\"body\"");
  }

  public static final class Background implements SiteProject {
    @Override
    public SiteDefinition definition() {
      Thread.ofPlatform().start(() -> LockSupport.parkNanos(TimeUnit.MINUTES.toNanos(10)));
      return SiteDefinition.of(SiteRoute.of("/", PageDocument.of("Home", Elements.h1("Home"))));
    }
  }

  @Test
  @DisplayName("a command answers when the project leaves a thread running")
  void leavesABackgroundThread() throws Exception {
    project(Background.class);
    assertThat(list(run(0, "routes", "--reuse"), "data").toString()).contains("Home");
  }

  public static final class Verbose implements SiteProject {
    @Override
    public SiteDefinition definition() {
      System.out.println("First step");
      for (int i = 0; i < 1000; i++) {
        System.out.println("Progress " + i);
      }
      System.out.write(0xE9);
      System.out.println();
      throw new AssertionError("The cause");
    }
  }

  @Test
  @DisplayName("a failure shows the start and end of a long log with unreadable bytes")
  void shortensALongLog() throws Exception {
    project(Verbose.class);
    var error = object(run(4, "routes", "--reuse"), "error");
    assertThat(text(error, "code")).isEqualTo("project.worker");
    assertThat(text(error, "message")).contains("First step", "The cause").hasSizeLessThan(8000);
  }

  @Test
  @DisplayName("a file that cannot be copied is named")
  void namesAnUnreadableFile() throws Exception {
    assumeTrue(Files.getFileStore(directory).supportsFileAttributeView("posix"));
    var file = project(Background.class).resolve("classes/private.txt");
    Files.setPosixFilePermissions(Files.createFile(file), Set.of());
    assumeTrue(!Files.isReadable(file));
    var error = object(run(4, "prepare", "--reuse"), "error");
    assertThat(text(error, "code")).isEqualTo("project.io");
    assertThat(text(error, "message")).contains("private.txt");
  }

  @Test
  @DisplayName("an edit made while another command holds the project is served afterwards")
  void rebuildsALateEdit() throws Exception {
    var source = sources();
    var server = start("serve", "--port", "0");
    try (var events = server.inputReader()) {
      var ready = event(events);
      assertThat(text(ready, "data.event")).isEqualTo("ready");
      try (var channel =
              FileChannel.open(
                  directory.resolve("target/tessera-project.lock"), StandardOpenOption.WRITE);
          var lease = channel.lock()) {
        assertThat(lease.isValid()).isTrue();
        Files.writeString(source, Files.readString(source).replace("Billing", "Checkout"));
        var next = CompletableFuture.supplyAsync(() -> event(events));
        // The edit takes effect after a short quiet period. Nothing may be reported meanwhile.
        assertThat(next.completeOnTimeout(new JsonObject(), 3, TimeUnit.SECONDS).get().size())
            .as("event while the project is busy")
            .isZero();
      }
      await(URI.create(text(ready, "data.url")), "Checkout");
    } finally {
      server.destroy();
    }
  }

  @Test
  @DisplayName("a terminated command stops the project and removes its copy")
  void cleansUpWhenTerminated() throws Exception {
    project(PublicationIT.Bulletin.class);
    Files.createFile(directory.resolve("hold"));
    var temporary = Files.createDirectory(directory.resolve("temporary"));
    environment.put("JAVA_TOOL_OPTIONS", "-Djava.io.tmpdir=" + temporary);
    var build = start("build", "--reuse");
    try {
      assumeTrue(build.supportsNormalTermination());
      var deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
      while (!Files.exists(directory.resolve("loading")) && System.nanoTime() < deadline) {
        Thread.sleep(20);
      }
      assertThat(directory.resolve("loading")).exists();
      assertThat(temporary).isNotEmptyDirectory();
      var workers = build.descendants().toList();
      assertThat(workers).isNotEmpty();
      build.destroy();
      assertThat(build.waitFor(30, TimeUnit.SECONDS)).isTrue();
      assertThat(workers).noneMatch(ProcessHandle::isAlive);
      assertThat(temporary).isEmptyDirectory();
    } finally {
      build.descendants().forEach(ProcessHandle::destroyForcibly);
      build.destroyForcibly();
      Files.delete(directory.resolve("hold"));
    }
  }

  @Test
  @DisplayName("the command runs through symbolic links")
  void runsThroughSymbolicLinks() throws Exception {
    assumeTrue(Files.getFileStore(directory).supportsFileAttributeView("posix"));
    var bin = Files.createDirectory(directory.resolve("my bin"));
    Files.createSymbolicLink(
        bin.resolve("installed"), Path.of("target/tessera/bin/tessera").toAbsolutePath());
    var link = Files.createSymbolicLink(bin.resolve("tessera"), Path.of("installed"));
    var builder = new ProcessBuilder(link.toString(), "version").redirectErrorStream(true);
    builder.environment().put("JAVA_HOME", System.getProperty("java.home"));
    var process = builder.start();
    var output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    assertThat(process.waitFor()).as(output).isZero();
    assertThat(output.lines()).anyMatch(line -> line.startsWith("Tessera "));
  }

  private static JsonObject event(BufferedReader events) {
    try {
      return JsonParser.parseString(events.readLine()).getAsJsonObject();
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  private static void await(URI page, String text) throws Exception {
    var deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
    var body = "";
    while (!body.contains(text) && System.nanoTime() < deadline) {
      Thread.sleep(100);
      try (var in = page.toURL().openStream()) {
        body = new String(in.readAllBytes(), StandardCharsets.UTF_8);
      }
    }
    assertThat(body).contains(text);
  }
}
