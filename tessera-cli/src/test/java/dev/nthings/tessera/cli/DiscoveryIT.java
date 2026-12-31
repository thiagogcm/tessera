package dev.nthings.tessera.cli;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.cli.protocol.Project;
import dev.nthings.tessera.cli.publication.Publications;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.SiteProject;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.diagnostic.ContentOrigin;
import dev.nthings.tessera.diagnostic.EditorialRule;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.WasmActivation;
import dev.nthings.tessera.document.WasmBundle;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.publish.SiteWriter;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DiscoveryIT {
  @TempDir Path directory;
  private final Map<String, String> environment = new HashMap<>();

  @Test
  void findsJavaBeforeCheckoutAndAfterCompilationBreaks() throws Exception {
    assertThat(example("live dashboard").get("name").getAsString()).isEqualTo("monitor");
    Files.writeString(directory.resolve("pom.xml"), "<project>");
    Files.writeString(directory.resolve("Broken.java"), "class Broken {");
    var fix =
        run(0, "diagnose", "[image-dimensions] page \"Gallery\" > <img>").getAsJsonObject("data");
    assertThat(fix.getAsJsonObject("rule").get("fix").getAsString())
        .contains(".dimensions(width, height)");
    assertThat(example("wrong part owner").get("name").getAsString()).isEqualTo("tabs");
  }

  /// A project that compiles without Maven, and its only source file.
  private Path sources() throws IOException {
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

  @Test
  void compilesAnEditedSourceTreeWithoutMavenAndRetainsTheLastSnapshotWhenItBreaks()
      throws Exception {
    var source = sources();
    var code = Files.readString(source);
    var id = snapshot(run(0, "build"));
    Files.writeString(source, code.replace("Billing", "Checkout"));
    run(0, "build");
    assertThat(Files.readString(directory.resolve("target/site/index.html"))).contains("Checkout");
    Files.writeString(source, "class Site {");
    assertThat(run(4, "build").getAsJsonObject("error").get("code").getAsString())
        .isEqualTo("project.build");
    assertThat(Publications.load(new Project(directory, "", true), id, "").site().page("/").html())
        .contains("Billing");
    assertThat(Files.readString(directory.resolve("target/site/index.html"))).contains("Checkout");
  }

  @Test
  void followsAnInspectionOfAProjectWithoutMaven() throws Exception {
    sources();
    var inspected = run(0, "inspect", "/", "--accessibility");
    var layout = follow(inspected.getAsJsonArray("next").get(0).getAsJsonArray());
    assertThat(layout.getAsJsonObject("data").get("viewports").toString()).contains("\"body\"");
  }

  @Test
  void createsAProjectOthersCanReadLikeAnyNewDirectory() throws Exception {
    assumeTrue(Files.getFileStore(directory).supportsFileAttributeView("posix"));
    var project = directory.resolve("shared");
    run(0, "examples", "create", project.toString());
    var plain = Files.createDirectory(directory.resolve("plain"));
    assertThat(Files.getPosixFilePermissions(project))
        .isEqualTo(Files.getPosixFilePermissions(plain));
    try (var files = Files.list(directory)) {
      assertThat(files.map(file -> file.getFileName().toString()))
          .noneMatch(name -> name.startsWith(".investigation"));
    }
  }

  public static final class Background implements SiteProject {
    @Override
    public SiteDefinition definition() {
      Thread.ofPlatform().start(() -> LockSupport.parkNanos(TimeUnit.MINUTES.toNanos(10)));
      return SiteDefinition.of(SiteRoute.of("/", PageDocument.of("Home", Elements.h1("Home"))));
    }
  }

  @Test
  void answersWhenTheProjectLeavesAThreadRunning() throws Exception {
    project(Background.class);
    assertThat(run(0, "routes", "--reuse").get("data").toString()).contains("Home");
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
  void reportsTheStartAndEndOfALongLogWithUnreadableBytes() throws Exception {
    project(Verbose.class);
    var error = run(4, "routes", "--reuse").getAsJsonObject("error");
    assertThat(error.get("code").getAsString()).isEqualTo("project.worker");
    assertThat(error.get("message").getAsString())
        .contains("First step", "The cause")
        .hasSizeLessThan(8000);
  }

  @Test
  void namesTheFileItCannotCopyInsteadOfAskingForARetry() throws Exception {
    assumeTrue(Files.getFileStore(directory).supportsFileAttributeView("posix"));
    var file = project(Handbook.class).resolve("classes/private.txt");
    Files.setPosixFilePermissions(Files.createFile(file), Set.of());
    assumeTrue(!Files.isReadable(file));
    var error = run(4, "prepare", "--reuse").getAsJsonObject("error");
    assertThat(error.get("code").getAsString()).isEqualTo("project.io");
    assertThat(error.get("message").getAsString()).contains("private.txt");
  }

  @Test
  void rebuildsAnEditMadeWhileAnotherCommandHoldsTheProject() throws Exception {
    var source = sources();
    var server = start(List.of("tessera", "--json", "serve", "--port", "0"), Map.of());
    try (var events = server.inputReader()) {
      var ready = event(events);
      assertThat(ready.getAsJsonObject("data").get("event").getAsString()).isEqualTo("ready");
      CompletableFuture<JsonObject> next;
      try (var channel =
              FileChannel.open(
                  directory.resolve("target/tessera-project.lock"), StandardOpenOption.WRITE);
          var lease = channel.lock()) {
        assertThat(lease.isValid()).isTrue();
        Files.writeString(source, Files.readString(source).replace("Billing", "Checkout"));
        next = CompletableFuture.supplyAsync(() -> event(events));
        // The edit takes effect after a short quiet period. Nothing may be reported meanwhile.
        assertThat(next.completeOnTimeout(new JsonObject(), 3, TimeUnit.SECONDS).get().size())
            .as("event while the project is busy")
            .isZero();
      }
      var url = ready.getAsJsonObject("data").get("url").getAsString();
      await(() -> URI.create(url).toURL().openStream(), "Checkout");
    } finally {
      server.destroy();
    }
  }

  @Test
  void stopsTheProjectAndRemovesItsCopyWhenTerminated() throws Exception {
    project(Bulletin.class);
    Files.createFile(directory.resolve("hold"));
    var temporary = Files.createDirectory(directory.resolve("temporary"));
    var build =
        start(
            List.of("tessera", "--json", "build", "--reuse"),
            Map.of("JAVA_TOOL_OPTIONS", "-Djava.io.tmpdir=" + temporary));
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
    assertThat(output).startsWith("Tessera ");
  }

  @Test
  void createsAnEditableInvestigationWithoutOverwritingTheDevelopersChanges() throws Exception {
    var project = directory.resolve("Checkout chart");
    run(0, "examples", "create", project.toString());
    var source = project.resolve("src/main/java/example/Checkout.java");
    var edit = Files.readString(source).replace("chart.line(", "chart.step(");
    Files.writeString(source, edit);
    var error = run(4, "examples", "create", project.toString()).getAsJsonObject("error");
    assertThat(error.get("code").getAsString()).isEqualTo("examples.exists");
    assertThat(Files.readString(source)).isEqualTo(edit);
    assertThat(project.resolve("target")).doesNotExist();
  }

  public static final class Handbook implements SiteProject {
    private static final ContentOrigin MANUAL = ContentOrigin.named("Imported manual");

    @Override
    public Compiler compiler() {
      return Compiler.forSite().withWarning(MANUAL, EditorialRule.HEADING_LEVEL_SKIP);
    }

    @Override
    public SiteDefinition definition() {
      var input = Path.of("guide.txt");
      try {
        var lines = Files.readAllLines(input);
        var content =
            Elements.at(
                MANUAL.at(input.toString(), 2, 1),
                () -> Elements.h3(Elements.a(lines.get(1), "Install")));
        var page = PageDocument.of("Guide", Elements.main(Elements.h1(lines.getFirst()), content));
        return SiteDefinition.of(SiteRoute.of("/", page));
      } catch (IOException failure) {
        throw new UncheckedIOException(failure);
      }
    }
  }

  public static final class Edition implements SiteProject {
    @Override
    public SiteDefinition definition() {
      var edition = java.util.UUID.randomUUID().toString();
      try {
        Files.writeString(
            Path.of("editions"),
            edition + "\n",
            StandardOpenOption.CREATE,
            StandardOpenOption.APPEND);
      } catch (IOException failure) {
        throw new UncheckedIOException(failure);
      }
      return SiteDefinition.of(
              SiteRoute.of("/", PageDocument.of("Home", Elements.main(Elements.h1("Home")))),
              SiteRoute.of(
                  "/issue",
                  PageDocument.of(
                      "Issue", Elements.main(Elements.h1(edition).fontSize(CssLength.px(37))))))
          .withAssets(Asset.text("/edition.txt", edition));
    }
  }

  private Path project(Class<? extends SiteProject> site) throws IOException {
    Files.writeString(directory.resolve("pom.xml"), "<project/>");
    Files.writeString(directory.resolve("tessera.properties"), "site=" + site.getName());
    var target = Files.createDirectories(directory.resolve("target"));
    Files.createDirectories(target.resolve("classes"));
    var packaged = Path.of("target/tessera/examples").toAbsolutePath();
    Files.writeString(
        target.resolve("tessera-runtime.path"),
        String.join(
            java.io.File.pathSeparator,
            Path.of("target/test-classes").toAbsolutePath().toString(),
            packaged.resolve("common") + "/*",
            packaged.resolve("static") + "/*"));
    Files.writeString(directory.resolve("guide.txt"), "Guide\nhttps://example.org/install");
    return target;
  }

  public static final class JourneyPage implements SiteProject {
    @Override
    public SiteDefinition definition() {
      DocumentComponent controls =
          context -> {
            context.contributeScript(
                PageScript.of(
                    "controls",
                    """
                    fetch("/lookup?terms=a|b");
                    const main = document.querySelector("main");
                    main.innerHTML = `
                      <div style="height:45px;overflow:auto">
                        <div style="height:100px"></div>
                        <button id="inside" popovertarget="menu" aria-label="Private action">Open</button>
                      </div>
                      <div id="menu" popover>Private menu</div>
                      <input id="query" type="search">
                      <input id="start" type="range" value="20">
                      <input id="end" type="range" value="80">
                      <div style="height:500px"></div>
                      <img alt="Private image" src="data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg'
                         width='40' height='20'/%3E">
                      <a href="https://example.org/private" aria-current="Private state">Private text</a>
                    `;
                    """));
            return Elements.main(Elements.h1("Loading"));
          };
      return SiteDefinition.of(SiteRoute.of("/", PageDocument.of("Journey", controls)));
    }
  }

  private String journeyPage() throws Exception {
    project(JourneyPage.class);
    return snapshot(run(0, "prepare", "--reuse"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void distinguishesAncestorClipsFromTargetsBelowTheViewportAndRevealsOnlyOnRequest(String engine)
      throws Exception {
    var id = journeyPage();
    var path =
        Files.writeString(
            directory.resolve("tour.json"),
            """
            {"width":568,"height":260,"density":2,"steps":[
              {"action":"measure","selector":"#inside"},
              {"action":"measure","selector":"img"},
              {"action":"reveal","selector":"#inside"},
              {"action":"waitState","selector":"#inside","state":"inViewport","value":"true"},
              {"action":"measure","selector":"#inside"},
              {"action":"focus","selector":"#inside"},
              {"action":"press","key":"Enter"},
              {"action":"waitState","selector":"#menu","state":"open","value":"true"},
              {"action":"press","key":"Escape"},
              {"action":"waitState","selector":"#menu","state":"open","value":"false"},
              {"action":"preferences","scheme":"dark"},
              {"action":"waitAccessible","selector":"#inside","role":"button","name":"Private action"},
              {"action":"waitState","selector":"#inside","state":"focused","value":"true"},
              {"action":"reveal","selector":"img"},
              {"action":"waitDecoded","selector":"img"},
              {"action":"measure","selector":"a"},
              {"action":"waitState","selector":"main > div:first-child","state":"scrolled","value":"true"}
            ]}
            """);
    var shots = directory.resolve("screenshots");
    var response =
        run(
            0,
            "journey",
            "/",
            "--plan",
            path.toString(),
            "--snapshot",
            id,
            "--engine",
            engine,
            "--run",
            "--screenshots",
            shots.toString());
    assertThat(response.toString()).doesNotContain("Private", "example.org", "data:image", "iVBOR");
    var data = response.getAsJsonObject("data");
    var steps = data.getAsJsonArray("steps");
    var clipped = measurement(steps, 1);
    assertThat(clipped.get("intersectsViewport").getAsBoolean()).isTrue();
    assertThat(clipped.get("clipped").getAsBoolean()).isTrue();
    assertThat(clipped.get("inViewport").getAsBoolean()).isFalse();
    assertThat(containerY(clipped)).isZero();
    var below = measurement(steps, 2);
    assertThat(below.get("intersectsViewport").getAsBoolean()).isFalse();
    assertThat(below.getAsJsonObject("bounds").get("height").getAsDouble()).isPositive();
    assertThat(below.getAsJsonObject("scroll").getAsJsonObject("page").get("y").getAsDouble())
        .isZero();
    var shown = measurement(steps, 5);
    assertThat(shown.get("inViewport").getAsBoolean()).isTrue();
    assertThat(shown.get("clipped").getAsBoolean()).isFalse();
    assertThat(containerY(shown)).isPositive();
    assertThat(measurement(steps, 12).get("accessible").getAsBoolean()).isTrue();
    assertThat(measurement(steps, 15).get("decoded").getAsBoolean()).isTrue();
    var last = measurement(steps, 16);
    assertThat(last.get("inViewport").getAsBoolean()).isTrue();
    assertThat(last.getAsJsonObject("scroll").getAsJsonObject("page").get("y").getAsDouble())
        .isPositive();
    var capture = last.getAsJsonObject("capture");
    assertThat(capture.get("engine").getAsString()).isEqualTo(engine);
    assertThat(capture.get("engineVersion").getAsString()).isNotBlank();
    assertThat(capture.get("publication").getAsString()).isEqualTo(id);
    assertThat(capture.get("step").getAsInt()).isEqualTo(16);
    assertThat(capture.get("width").getAsInt()).isEqualTo(568);
    assertThat(capture.get("height").getAsInt()).isEqualTo(260);
    assertThat(capture.get("density").getAsDouble()).isEqualTo(2);
    assertThat(capture.getAsJsonObject("preferences").get("scheme").getAsString())
        .isEqualTo("dark");
    assertThat(shots.resolve(last.get("screenshot").getAsString())).isNotEmptyFile();
  }

  @Test
  void rejectsAnAccessibleNameBelongingToADescendant() throws Exception {
    var id = journeyPage();
    var path =
        Files.writeString(
            directory.resolve("tour.json"),
            """
            {"timeoutMs":1000,"steps":[
              {"action":"waitAccessible","selector":"main > div:first-child","role":"button","name":"Private action"}
            ]}
            """);
    var response = run(4, "journey", "/", "--plan", path.toString(), "--snapshot", id, "--run");
    assertThat(response.toString()).doesNotContain("Private", "example.org", "data:image");
    assertThat(response.getAsJsonObject("error").get("message").getAsString())
        .contains("waitAccessible");
  }

  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void comparesRangeEndpointsAndFindsALostSelectionEvenWhenTheQueryAndFocusMatch(String engine)
      throws Exception {
    var id = journeyPage();
    var path =
        Files.writeString(
            directory.resolve("tour.json"),
            """
            {"steps":[
              {"action":"fill","selector":"#query","value":"Private query"},
              {"action":"press","key":"Home"},
              {"action":"press","key":"Shift+End"},
              {"action":"checkpoint","name":"privateName","selector":"#query",
                  "properties":["focused","value","selection"]},
              {"action":"checkpoint","name":"left","selector":"#start","properties":["value"]},
              {"action":"checkpoint","name":"right","selector":"#end","properties":["value"]},
              {"action":"preferences","scheme":"dark"},
              {"action":"compare","name":"left"},
              {"action":"compare","name":"right"},
              {"action":"compare","name":"privateName"},
              {"action":"press","key":"ArrowRight"},
              {"action":"compare","name":"privateName"},
              {"action":"reload"}
            ]}
            """);
    var response =
        run(
            4,
            "journey",
            "/",
            "--snapshot",
            id,
            "--engine",
            engine,
            "--plan",
            path.toString(),
            "--run");
    assertThat(response.toString())
        .doesNotContain("Private", "privateName", "#query", "example.org");
    var steps = response.getAsJsonObject("data").getAsJsonArray("steps");
    assertThat(steps.size()).isEqualTo(12);
    assertThat(measurement(steps, 8).getAsJsonObject("equal").get("value").getAsBoolean()).isTrue();
    assertThat(measurement(steps, 9).getAsJsonObject("equal").get("value").getAsBoolean()).isTrue();
    assertThat(measurement(steps, 10).getAsJsonObject("equal").get("selection").getAsBoolean())
        .isTrue();
    var lost = measurement(steps, 12);
    assertThat(lost.get("checkpointStep").getAsInt()).isEqualTo(4);
    var equal = lost.getAsJsonObject("equal");
    assertThat(equal.get("focused").getAsBoolean()).isTrue();
    assertThat(equal.get("value").getAsBoolean()).isTrue();
    assertThat(equal.get("selection").getAsBoolean()).isFalse();
    var error = response.getAsJsonObject("error");
    assertThat(error.get("message").getAsString())
        .contains("step 12", "checkpoint step 4", "selection");
    var next = error.getAsJsonArray("next").get(0).getAsJsonArray();
    assertThat(next.toString()).doesNotContain("--run", "--screenshots");
    var reviewed = follow(next).getAsJsonObject("data");
    assertThat(reviewed.getAsJsonArray("steps").size()).isZero();
    assertThat(reviewed.getAsJsonObject("snapshot").get("id").getAsString()).isEqualTo(id);
  }

  @Test
  void detectsAnIndependentPanelScrollAndAnUnchangedPage() throws Exception {
    var id = journeyPage();
    var path =
        Files.writeString(
            directory.resolve("tour.json"),
            """
            {"steps":[
              {"action":"checkpoint","name":"place","selector":"main > div:first-child",
                  "properties":["scroll","pageScroll"]},
              {"action":"reveal","selector":"#inside"},
              {"action":"compare","name":"place"}
            ]}
            """);
    var result = run(4, "journey", "/", "--snapshot", id, "--plan", path.toString(), "--run");
    var steps = result.getAsJsonObject("data").getAsJsonArray("steps");
    var equal = measurement(steps, 3).getAsJsonObject("equal");
    assertThat(equal.get("scroll").getAsBoolean()).isFalse();
    assertThat(equal.get("pageScroll").getAsBoolean()).isTrue();
  }

  @Test
  void detectsChangedValuesAndFocusAcrossRemounts() throws Exception {
    var id = journeyPage();
    var path =
        Files.writeString(
            directory.resolve("tour.json"),
            """
            {"steps":[
              {"action":"focus","selector":"#start"},
              {"action":"press","key":"ArrowRight"},
              {"action":"checkpoint","name":"start","selector":"#start","properties":["value","focused"]},
              {"action":"reload"},
              {"action":"focus","selector":"#end"},
              {"action":"compare","name":"start"}
            ]}
            """);
    var result = run(4, "journey", "/", "--snapshot", id, "--plan", path.toString(), "--run");
    var equal =
        measurement(result.getAsJsonObject("data").getAsJsonArray("steps"), 6)
            .getAsJsonObject("equal");
    assertThat(equal.get("value").getAsBoolean()).isFalse();
    assertThat(equal.get("focused").getAsBoolean()).isFalse();
  }

  private static JsonObject measurement(JsonArray steps, int step) {
    return steps.get(step - 1).getAsJsonObject().getAsJsonObject("measurement");
  }

  private static double containerY(JsonObject measurement) {
    return measurement
        .getAsJsonObject("scroll")
        .getAsJsonArray("containers")
        .get(0)
        .getAsJsonObject()
        .get("y")
        .getAsDouble();
  }

  @Test
  void discoversAndCorrectsAJourneyWithoutRepeatingItsActions() throws Exception {
    var reference = run(0, "api", "journey").getAsJsonObject("data");
    var plan = reference.getAsJsonObject("example");
    var path = directory.resolve("tour.json");
    project(Handbook.class);
    var snapshot = run(0, "prepare", "--reuse").getAsJsonObject("data").getAsJsonObject("snapshot");
    var id = snapshot.get("id").getAsString();
    Files.delete(directory.resolve("guide.txt"));
    var target = plan.getAsJsonArray("steps").get(1).getAsJsonObject();
    target.addProperty("selector", "h1, h3");
    Files.writeString(path, plan.toString());
    var failed =
        run(
            4,
            "journey",
            "/",
            "--snapshot",
            id,
            "--plan",
            path.toString(),
            "--engine",
            "firefox",
            "--run");
    var error = failed.getAsJsonObject("error");
    assertThat(error.get("message").getAsString()).contains("step 2", "matched 2");
    var next = error.getAsJsonArray("next").get(0).getAsJsonArray();
    var reviewed = follow(next).getAsJsonObject("data");
    assertThat(reviewed.getAsJsonArray("steps").size()).isZero();
    assertThat(reviewed.getAsJsonObject("snapshot")).isEqualTo(snapshot);
    assertThat(reviewed.get("engine").getAsString()).isEqualTo("firefox");
    target.addProperty("selector", "a");
    Files.writeString(path, plan.toString());
    var command = new ArrayList<>(next.asList().stream().map(JsonElement::getAsString).toList());
    command.add("--run");
    var result = invoke(0, command).getAsJsonObject("data");
    assertThat(
            result
                .getAsJsonArray("steps")
                .get(1)
                .getAsJsonObject()
                .getAsJsonObject("measurement")
                .getAsJsonObject("control")
                .get("tag")
                .getAsString())
        .isEqualTo("a");
    assertThat(result.toString()).doesNotContain("example.org", "Install");
  }

  public static final class Search implements SiteProject {
    @Override
    public SiteDefinition definition() {
      var launcher =
          """
          globalThis.GraalVM = {
            Config: class {},
            async run(args, config) {
              await WebAssembly.instantiate(config.tesseraWasmBytes);
              const index = await fetch("/private/words%20list.txt");
              document.querySelector("output").textContent = await index.text();
            }
          };
          """;
      var bundle =
          new WasmBundle(
                  "search",
                  launcher.getBytes(StandardCharsets.UTF_8),
                  new byte[] {0, 'a', 's', 'm', 1, 0, 0, 0})
              .withDependency("index", Asset.text("/private/words list.txt", "ready"));
      var host =
          Documents.wasmMount(
              "find", "search", bundle, WasmActivation.PRESS, Documents.wasmStart("Search"));
      return SiteDefinition.of(
          SiteRoute.of("/", PageDocument.of("Home", Elements.h1("Home"))),
          SiteRoute.of(
              "/search", PageDocument.of("Search", Documents.fragment(host, Elements.output()))));
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void resolvesFailedAndRetriedResourcesWithinThePinnedRoute(String engine) throws Exception {
    project(Search.class);
    var id = snapshot(run(0, "build", "--reuse"));
    var plan =
        Files.writeString(
            directory.resolve("search.json"),
            """
            {"steps":[
              {"action":"failOnce","resource":"search.image","status":503},
              {"action":"activate","selector":"button"},
              {"action":"waitRequest","resource":"search.image","status":503},
              {"action":"activate","selector":"button:text-is('Retry')"},
              {"action":"waitRequest","resource":"search.image","status":200},
              {"action":"waitRequest","resource":"search.index","status":200},
              {"action":"waitText","selector":"output","text":"ready"}]}
            """);
    var rejected = run(2, "journey", "/", "--snapshot", id, "--plan", plan.toString());
    assertThat(rejected.getAsJsonObject("error").get("message").getAsString()).contains("step 1");
    var report =
        run(
                0,
                "journey",
                "/search/",
                "--snapshot",
                id,
                "--engine",
                engine,
                "--plan",
                plan.toString(),
                "--run")
            .getAsJsonObject("data");
    assertThat(report.toString()).doesNotContain("/private/", "/wasm/", "words", "ready");
    var images =
        report.getAsJsonArray("network").asList().stream()
            .map(JsonElement::getAsJsonObject)
            .filter(event ->
                event.getAsJsonArray("resources").asList().stream()
                    .anyMatch(name -> name.getAsString().equals("search.image")))
            .toList();
    assertThat(images)
        .extracting(event -> event.get("status").getAsInt())
        .containsExactly(503, 200);
    var failure = images.getFirst();
    assertThat(failure.get("simulated").getAsBoolean()).isTrue();
    assertThat(failure.get("publishedBytes").getAsInt()).isEqualTo(8);
    assertThat(failure.get("encodedBodyBytes").isJsonNull()).isTrue();
    assertThat(failure.get("startedStep").getAsInt()).isBetween(2, 3);
    assertThat(failure.get("completedStep").getAsInt())
        .isBetween(failure.get("startedStep").getAsInt(), 3);
    assertThat(images.getLast().get("encodedBodyBytes").getAsInt()).isEqualTo(8);
  }

  @Test
  void keepsTheMeasuredTransfersOfAJourneyThatTimesOut() throws Exception {
    project(Search.class);
    var id = snapshot(run(0, "prepare", "--reuse"));
    var plan =
        Files.writeString(
            directory.resolve("search.json"),
            """
            {"timeoutMs":1000,"steps":[
              {"action":"activate","selector":"button"},
              {"action":"waitRequest","resource":"search.image","status":200},
              {"action":"waitText","selector":"output","text":"never"}]}
            """);
    var report =
        run(4, "journey", "/search/", "--snapshot", id, "--plan", plan.toString(), "--run");
    assertThat(report.getAsJsonObject("error").get("message").getAsString()).contains("waitText");
    assertThat(report.getAsJsonObject("data").getAsJsonArray("network").asList())
        .map(JsonElement::getAsJsonObject)
        .filteredOn(event -> event.get("type").getAsString().equals("wasm"))
        .singleElement()
        .satisfies(image ->
            assertThat(image.get("encodedBodyBytes")).isEqualTo(image.get("publishedBytes")));
  }

  @Test
  void aJourneyWithoutItsBrowserSuggestsTheInstallation() throws Exception {
    var id = journeyPage();
    var plan =
        Files.writeString(
            directory.resolve("tour.json"),
            """
            {"steps":[{"action":"measure","selector":"main"}]}
            """);
    environment.put("PLAYWRIGHT_BROWSERS_PATH", directory.resolve("browsers").toString());
    var error =
        run(4, "journey", "/", "--snapshot", id, "--plan", plan.toString(), "--run")
            .getAsJsonObject("error");
    assertThat(error.get("code").getAsString()).isEqualTo("browser.missing");
    assertThat(error.getAsJsonArray("next").toString()).contains("install", "chromium");
  }

  @Test
  void refusesAnOffSiteFailureBeforeRunningAnEarlierAction() throws Exception {
    project(Handbook.class);
    var id = snapshot(run(0, "prepare", "--reuse"));
    var path =
        Files.writeString(
            directory.resolve("unsafe.json"),
            """
            {"steps":[{"action":"activate","selector":"a"},
              {"action":"failOnce","path":"//example.org/private","status":503}]}
            """);
    var rejected = run(2, "journey", "/", "--snapshot", id, "--plan", path.toString(), "--run");
    assertThat(rejected.getAsJsonObject("error").get("message").getAsString())
        .contains("step 2")
        .doesNotContain("private");
  }

  @Test
  void buildReportsEditorialWarningsAndKeepsTheLastGoodOutputOnErrors() throws Exception {
    var target = project(Handbook.class);
    var file = directory.resolve("guide.txt");
    var reply = run(0, "build", "--reuse");
    assertThat(reply.getAsJsonObject("data").has("sizes")).isFalse();
    var warning = reply.getAsJsonArray("diagnostics").get(0).getAsJsonObject();
    assertThat(warning.get("severity").getAsString()).isEqualTo("WARNING");
    var source = warning.getAsJsonObject("location").getAsJsonObject("source");
    assertThat(source.get("file").getAsString()).isEqualTo("guide.txt");
    assertThat(source.get("line").getAsInt()).isEqualTo(2);
    var advice = run(0, "diagnose", warning.get("rule").getAsString()).getAsJsonObject("data");
    assertThat(advice.get("editorialRule").getAsString()).isEqualTo("HEADING_LEVEL_SKIP");

    Files.writeString(file, "Updated guide\n/missing");
    var rejected = run(4, "build", "--reuse");
    var id = snapshot(reply);
    assertThat(rejected.getAsJsonObject("error").get("message").getAsString()).contains(id);
    assertThat(rejected.getAsJsonArray("diagnostics").asList())
        .extracting(item -> item.getAsJsonObject().get("severity").getAsString())
        .containsExactly("WARNING", "ERROR");
    assertThat(Files.readString(target.resolve("site/index.html")))
        .contains("https://example.org/install")
        .doesNotContain("/missing", "guide.txt");
  }

  @Test
  void replaysTheLastGoodPublicationAfterFailedEditsAndRemovalOfProjectClasses() throws Exception {
    var target = project(Handbook.class);
    var prepared = run(0, "prepare", "--reuse");
    var snapshot = prepared.getAsJsonObject("data").getAsJsonObject("snapshot");
    var id = snapshot.get("id").getAsString();
    Files.writeString(directory.resolve("guide.txt"), "Changed\n/missing");
    var failure = run(4, "prepare", "--reuse").getAsJsonObject("error");
    assertThat(failure.get("message").getAsString()).contains(id, "/missing");
    Files.delete(target.resolve("tessera-runtime.path"));
    Files.delete(target.resolve("classes"));
    var read = follow(prepared.getAsJsonArray("next").get(0).getAsJsonArray());
    assertThat(read.getAsJsonObject("data").getAsJsonObject("snapshot")).isEqualTo(snapshot);
    assertThat(read.getAsJsonObject("data").getAsJsonArray("viewports").toString())
        .contains("Guide", "Install")
        .doesNotContain("Changed");
    var layout = follow(read.getAsJsonArray("next").get(0).getAsJsonArray());
    assertThat(layout.getAsJsonObject("data").getAsJsonObject("snapshot")).isEqualTo(snapshot);
    assertThat(layout.getAsJsonArray("diagnostics").toString()).contains("guide.txt");
  }

  @Test
  void replaysEveryPublishedByteFromOneEditionAndSeparatesSourceInspection() throws Exception {
    var target = project(Edition.class);
    var suggestion =
        run(0, "api", "release snapshot").getAsJsonArray("next").get(0).getAsJsonArray();
    suggestion.add("--reuse");
    var build = follow(suggestion).getAsJsonObject("data");
    var id = build.getAsJsonObject("snapshot").get("id").getAsString();
    var replay = Publications.load(new Project(directory, "", true), id, "");
    var copy = target.resolve("copy");
    SiteWriter.writeToDirectory(replay.site(), copy);
    var edition = Files.readString(target.resolve("site/edition.txt"));
    assertThat(Files.readAllLines(directory.resolve("editions"))).containsExactly(edition);
    assertThat(Files.readString(copy.resolve("issue/index.html"))).contains(edition);
    var paths =
        build.getAsJsonObject("sizes").getAsJsonArray("files").asList().stream()
            .map(file -> file.getAsJsonObject().get("path").getAsString().substring(1))
            .toList();
    assertThat(paths).contains("edition.txt", "index.html", "issue/index.html", "_headers");
    try (var files = Files.walk(copy)) {
      assertThat(
              files
                  .filter(Files::isRegularFile)
                  .map(copy::relativize)
                  .filter(path -> !path.endsWith(".tessera-site"))
                  .map(path -> path.toString().replace(java.io.File.separatorChar, '/')))
          .containsExactlyInAnyOrderElementsOf(paths);
    }
    for (var path : paths) {
      assertThat(Files.mismatch(copy.resolve(path), target.resolve("site").resolve(path)))
          .as(path)
          .isEqualTo(-1);
    }
    var inspection = run(0, "build", "--sources", "--sizes", "--reuse").getAsJsonObject("data");
    var inspected = inspection.getAsJsonObject("snapshot").get("id").getAsString();
    assertThat(Files.readString(target.resolve("inspection/site/edition.txt")))
        .isNotEqualTo(edition);
    assertThat(Files.readString(target.resolve("site/edition.txt"))).isEqualTo(edition);
    var styles =
        run(
                0,
                "inspect",
                "/issue/",
                "--snapshot",
                inspected,
                "--selector",
                "h1",
                "--property",
                "font-size")
            .getAsJsonObject("data");
    assertThat(styles.getAsJsonArray("viewports").toString()).contains("37px", "DiscoveryIT.java");
  }

  public static final class Bulletin implements SiteProject {
    @Override
    public SiteDefinition definition() {
      try {
        if (Files.exists(Path.of("hold"))) {
          Files.createFile(Path.of("loading"));
          while (Files.exists(Path.of("hold"))) {
            Thread.sleep(20);
          }
        }
        try (var stream = Bulletin.class.getResourceAsStream("/headline.txt")) {
          var headline = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
          Files.writeString(Path.of("rendered"), headline);
          return SiteDefinition.of(
              SiteRoute.of("/", PageDocument.of("News", Elements.main(Elements.h1(headline)))));
        }
      } catch (IOException failure) {
        throw new UncheckedIOException(failure);
      } catch (InterruptedException interrupted) {
        Thread.currentThread().interrupt();
        throw new IllegalStateException(interrupted);
      }
    }
  }

  @Test
  void isolatesRuntimeResourcesAndRejectsOverlappingWritersWithoutBlockingReplay()
      throws Exception {
    var target = project(Bulletin.class);
    var headline = Files.writeString(target.resolve("classes/headline.txt"), "Morning");
    var first = run(0, "build", "--reuse").getAsJsonObject("data").getAsJsonObject("snapshot");
    var id = first.get("id").getAsString();
    Files.writeString(headline, "Evening");
    var hold = Files.createFile(directory.resolve("hold"));
    try (var executor = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
      var publication = executor.submit(() -> run(4, "build", "--reuse", "--sizes"));
      try {
        var deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (!Files.exists(directory.resolve("loading"))
            && !publication.isDone()
            && System.nanoTime() < deadline) {
          Thread.sleep(20);
        }
        assertThat(directory.resolve("loading")).exists();
        var busy = run(4, "prepare", "--release", "--reuse").getAsJsonObject("error");
        assertThat(busy.get("code").getAsString()).isEqualTo("project.busy");
        Files.writeString(headline, "Weekend");
        assertThat(
                Publications.load(new Project(directory, "", true), id, "")
                    .site()
                    .pages()
                    .firstEntry()
                    .getValue())
            .contains("Morning");
      } finally {
        Files.delete(hold);
      }
      var error = publication.get().getAsJsonObject("error");
      assertThat(error.get("code").getAsString()).isEqualTo("project.inputsChanged");
      assertThat(error.get("message").getAsString()).contains(id);
      assertThat(
              error.getAsJsonArray("next").get(0).getAsJsonArray().asList().stream()
                  .map(JsonElement::getAsString))
          .contains("build", "--sizes", directory.toString())
          .doesNotContain("--reuse");
    }
    assertThat(Files.readString(directory.resolve("rendered"))).isEqualTo("Evening");
    assertThat(Files.readString(target.resolve("site/index.html"))).contains("Morning");
    var last = run(0, "build", "--reuse").getAsJsonObject("data").getAsJsonObject("snapshot");
    assertThat(Files.readString(target.resolve("site/index.html"))).contains("Weekend");
    assertThat(last.getAsJsonObject("build").get("runtimeSha256"))
        .isNotEqualTo(first.getAsJsonObject("build").get("runtimeSha256"));
  }

  @Test
  void detectsADamagedReleaseAndOffersPreparationInTheSameMode() throws Exception {
    var target = project(Handbook.class);
    var prepared = run(0, "prepare", "--release", "--reuse");
    var snapshot = prepared.getAsJsonObject("data").getAsJsonObject("snapshot");
    var id = snapshot.get("id").getAsString();
    try (var files = Files.walk(target)) {
      var artifact = files.filter(file -> file.endsWith(id)).findFirst().orElseThrow();
      Files.writeString(artifact, "Interrupted copy");
    }
    var error =
        run(3, "inspect", "/", "--snapshot", id, "--accessibility").getAsJsonObject("error");
    var recovery = error.getAsJsonArray("next").get(0).getAsJsonArray();
    assertThat(recovery.asList().stream().map(JsonElement::getAsString))
        .contains("prepare", "--release", directory.toString());
  }

  @Test
  void discoversSizeReportingAndComparesBothFormatsWithThePublishedFiles() throws Exception {
    assertThat(run(0, "build", "--help").get("data").getAsString()).contains("--sizes");
    var commands = run(0, "schema").getAsJsonObject("data").getAsJsonArray("commands");
    var build =
        commands.asList().stream()
            .map(JsonElement::getAsJsonObject)
            .filter(command ->
                command.getAsJsonArray("path").asList().getLast().getAsString().equals("build"))
            .findFirst()
            .orElseThrow();
    assertThat(build.getAsJsonArray("inputs").asList())
        .anySatisfy(option -> {
          var flag = option.getAsJsonObject();
          assertThat(flag.get("name").getAsString()).isEqualTo("--sizes");
          assertThat(flag.get("kind").getAsString()).isEqualTo("flag");
        });

    var root = project(Handbook.class).resolve("site");
    var reply = run(0, "build", "--sizes", "--reuse");
    var data = reply.getAsJsonObject("data");
    var sizes = data.getAsJsonObject("sizes");
    var files = sizes.getAsJsonArray("files").asList();
    var html = Files.size(root.resolve("index.html"));
    long external = 0;
    assertThat(files).hasSize(1 + data.get("assets").getAsInt());
    for (var item : files) {
      var file = item.getAsJsonObject();
      var path = file.get("path").getAsString();
      var bytes = Files.size(root.resolve(path.substring(1)));
      assertThat(file.get("bytes").getAsLong()).isEqualTo(bytes);
      if (!file.get("html").getAsBoolean()) {
        external += bytes;
      }
    }
    assertThat(sizes.get("htmlBytes").getAsLong()).isEqualTo(html);
    assertThat(sizes.get("externalBytes").getAsLong()).isEqualTo(external);
    assertThat(sizes.get("totalBytes").getAsLong()).isEqualTo(html + external);
    var text = execute(0, List.of("tessera", "build", "--sizes", "--reuse"));
    assertThat(text)
        .contains(
            (html + external) + " bytes published",
            html + " HTML",
            external + " external",
            html + "  HTML  /index.html",
            Files.size(root.resolve("_headers")) + "  asset  /_headers");
  }

  @Test
  void followsAnAmbiguityAndResolvesInheritedMembers() throws Exception {
    var choices = run(3, "api", "Item").getAsJsonObject("error").getAsJsonArray("next");
    var dropdown =
        choices.asList().stream()
            .map(JsonElement::getAsJsonArray)
            .filter(a -> a.get(a.size() - 1).getAsString().endsWith(".Dropdown.Item"))
            .findFirst()
            .orElseThrow();
    var info = follow(dropdown);
    assertThat(info.getAsJsonObject("data").get("owner").getAsString()).endsWith(".Dropdown.Item");
    var signatures = run(0, "api", "Button.st*").getAsJsonObject("data").getAsJsonArray("items");
    assertThat(signatures.asList())
        .extracting(JsonElement::getAsString)
        .anyMatch(line -> line.contains("Button styles("));
    var owners = run(0, "api", "*.scopeStyles").getAsJsonObject("data").getAsJsonArray("items");
    assertThat(owners.asList())
        .extracting(JsonElement::getAsString)
        .anyMatch(line -> line.endsWith("ContentTabs.scopeStyles"));
  }

  @Test
  void followsContinuationWithoutRepeatingTheFirstPage() throws Exception {
    var first = run(0, "api", "Button.*");
    var next = follow(first.getAsJsonArray("next").get(0).getAsJsonArray());
    var earlier = first.getAsJsonObject("data").getAsJsonArray("items").asList();
    var later = next.getAsJsonObject("data").getAsJsonArray("items").asList();
    assertThat(later).isNotEmpty().doesNotContainAnyElementsOf(earlier);
  }

  @Test
  void treatsFilesAsDataAndRecoversFromParserFailures() throws Exception {
    // A file that also names an existing task must neither expand nor match that task.
    Files.writeString(directory.resolve("counter"), "Button.styles");
    var missing = run(3, "api", "@counter").getAsJsonObject("error");
    assertThat(missing.get("message").getAsString()).contains("@counter");
    assertThat(example("@media").get("name").getAsString()).isEqualTo("preferences");
    var error = run(2, "api", "Button", "--offset", "0", "--offset", "1").getAsJsonObject("error");
    var schema =
        follow(error.getAsJsonArray("next").get(0).getAsJsonArray()).getAsJsonObject("data");
    var query = schema.getAsJsonArray("examples").get(0).getAsJsonArray();
    assertThat(follow(query).getAsJsonObject("data").get("name").getAsString())
        .isEqualTo("monitor");
  }

  @Test
  void runsTheSuggestedCheckEvenInAnUnbuildableProject() throws Exception {
    Files.writeString(directory.resolve("pom.xml"), "broken project");
    var task = run(0, "api", "linked range");
    var report =
        follow(task.getAsJsonArray("next").get(1).getAsJsonArray()).getAsJsonObject("data");
    assertThat(report.getAsJsonArray("examples").get(0).getAsString()).isEqualTo("monitor");
    assertThat(directory.resolve("target")).doesNotExist();
  }

  @Test
  void savesAnInteractivePageOnlyAtAnUnusedExplicitPath() throws Exception {
    var path = directory.resolve("local report.html");
    run(0, "examples", "check", "inspect", "--output", path.toString());
    assertThat(Files.readString(path)).contains("Java source", "Rendered HTML");
    Files.writeString(path, "keep my changes");
    run(4, "examples", "check", "inspect", "--output", path.toString());
    assertThat(Files.readString(path)).isEqualTo("keep my changes");
  }

  @Test
  void rejectsAnUnknownProjectBeforeRunningItsBuild() throws Exception {
    var root = Files.createDirectory(directory.resolve("Unconfigured site"));
    Files.writeString(root.resolve("pom.xml"), "<project>");
    var missing = run(3, "routes", "--project", root.toString()).getAsJsonObject("error");
    assertThat(missing.get("message").getAsString()).contains("tessera.properties");
    Files.writeString(root.resolve("tessera.properties"), "module=..\nsite=docs.Blog");
    var error = run(4, "explain", "/", "--project", root.toString()).getAsJsonObject("error");
    assertThat(error.get("message").getAsString()).contains("module");
    assertThat(root.resolve("target")).doesNotExist();
  }

  @Test
  void publishesAnOfflineGuideAndProtectsAnUnownedDirectory() throws Exception {
    var output = directory.resolve("guide with spaces");
    run(0, "guide", "--output", output.toString());
    assertThat(Files.readString(output.resolve("index.html")))
        .contains("Read the installation guide");
    assertThat(Files.readString(output.resolve("guide/index.html"))).contains("Installation");
    assertThat(Files.readString(output.resolve("search-index.json"))).contains("Publishing");
    var other = Files.createDirectory(directory.resolve("my site"));
    Files.writeString(other.resolve("index.html"), "my homepage");
    run(4, "guide", "--output", other.toString());
    assertThat(Files.readString(other.resolve("index.html"))).isEqualTo("my homepage");
  }

  private JsonObject example(String query) throws Exception {
    var result = run(0, "api", query);
    return follow(result.getAsJsonArray("next").get(0).getAsJsonArray()).getAsJsonObject("data");
  }

  @Test
  void followsTheRelevantTaskAndFindsTheArgumentsToConstructAPlot() throws Exception {
    assertThat(example("tab navigation").get("name").getAsString()).isEqualTo("tabs");
    var table = run(0, "api", "accessible table");
    var report =
        follow(table.getAsJsonArray("next").get(1).getAsJsonArray()).getAsJsonObject("data");
    assertThat(report.getAsJsonArray("examples").get(0).getAsString()).isEqualTo("samples");
    var plot = run(0, "api", "SeriesPlot").getAsJsonObject("data");
    assertThat(plot.getAsJsonArray("items").get(0).getAsString())
        .contains("SeriesPlot(", "int width", "int height");
    assertThat(example("TimeHeatmap.pick").get("name").getAsString()).isEqualTo("monitor");
  }

  @Test
  void memberSearchLeadsToCodeUsingThatOperation() throws Exception {
    assertThat(example("TimeSeries.align").get("java").getAsString()).contains(".align(");
    assertThat(example("TimeControls.panBuckets").get("java").getAsString())
        .contains(".panBuckets(");
    var inspect = run(0, "api", "inspect keyboard focus");
    var command = inspect.getAsJsonArray("next").get(0).getAsJsonArray();
    var args = command.asList().stream().map(JsonElement::getAsString).toList();
    assertThat(args).containsSequence("--press", "Tab");
    assertThat(invoke(3, args).getAsJsonObject("error").get("code").getAsString())
        .isEqualTo("project.missing");
  }

  @Test
  void imageComponentsAndImageTokensHaveDistinctExamples() throws Exception {
    assertThat(example("components.Image.of").get("name").getAsString()).isEqualTo("crop");
    var token = run(0, "api", "DesignToken.Image").getAsJsonArray("next");
    assertThat(token.asList())
        .noneMatch(args ->
            args.getAsJsonArray().asList().stream()
                .anyMatch(arg -> arg.getAsString().equals("crop")));
  }

  @Test
  void removingAConflictingWatchOptionPreservesTheChosenProject() throws Exception {
    var error =
        run(2, "serve", "--project", "test site", "--reuse", "--watch", "src")
            .getAsJsonObject("error");
    var retry = error.getAsJsonArray("next").get(0).getAsJsonArray();
    var result = invoke(3, retry.asList().stream().map(JsonElement::getAsString).toList());
    assertThat(result.getAsJsonObject("error").get("code").getAsString())
        .isEqualTo("project.missing");
  }

  @Test
  void aRetryKeepsThePinnedSnapshotAndNeverRunsTheProjectInstead() throws Exception {
    var id = "release-" + "0".repeat(64);
    var error =
        run(2, "inspect", "/", "--snapshot", id, "--reuse", "--accessibility")
            .getAsJsonObject("error");
    assertThat(error.getAsJsonArray("next").get(0).getAsJsonArray().asList())
        .extracting(JsonElement::getAsString)
        .containsSequence("--snapshot", id)
        .contains("--accessibility")
        .doesNotContain("--reuse");
  }

  @Test
  void namesTheChoicesOfAnOptionInItsErrorSchemaAndCompletion() throws Exception {
    var error =
        run(2, "inspect", "/", "--accessibility", "--engine", "opera").getAsJsonObject("error");
    assertThat(error.get("message").getAsString()).contains("opera", "chromium", "firefox");
    var shell = run(2, "completion", "cmd").getAsJsonObject("error");
    assertThat(shell.get("message").getAsString()).contains("cmd", "bash", "pwsh");
    assertThat(run(0, "schema").toString()).contains("\"choices\":[\"rest\",\"hover\",\"focus\"]");
    assertThat(execute(0, List.of("tessera", "completion", "bash"))).contains("chromium firefox");
  }

  @Test
  void printsTheSchemaWithoutHtmlEscapes() throws Exception {
    assertThat(execute(0, List.of("tessera", "schema")))
        .contains("the module's src/main")
        .doesNotContain("\\u0027", "\\u003c");
  }

  @Test
  void layoutRetryDoesNotLeaveAPortableCssTokenAsAnExtraRoute() throws Exception {
    var error =
        run(
                2,
                "inspect",
                "/forms/",
                "--selector",
                "main",
                "--layout",
                "--property",
                "--control-font-size")
            .getAsJsonObject("error");
    var retry = error.getAsJsonArray("next").get(0).getAsJsonArray();
    var result = invoke(3, retry.asList().stream().map(JsonElement::getAsString).toList());
    assertThat(result.getAsJsonObject("error").get("code").getAsString())
        .isEqualTo("project.missing");
  }

  private static String snapshot(JsonObject reply) {
    return reply.getAsJsonObject("data").getAsJsonObject("snapshot").get("id").getAsString();
  }

  private JsonObject follow(JsonArray argv) throws Exception {
    return invoke(0, argv.asList().stream().map(JsonElement::getAsString).toList());
  }

  private JsonObject run(int exit, String... args) throws Exception {
    var argv = new ArrayList<>(List.of("tessera", "--json"));
    argv.addAll(List.of(args));
    return invoke(exit, argv);
  }

  private JsonObject invoke(int exit, List<String> argv) throws IOException, InterruptedException {
    return JsonParser.parseString(execute(exit, argv)).getAsJsonObject();
  }

  private Process start(List<String> argv, Map<String, String> environment) throws IOException {
    var builder = new ProcessBuilder(command(argv)).directory(directory.toFile());
    builder.environment().put("JAVA_HOME", System.getProperty("java.home"));
    builder.environment().putAll(environment);
    return builder.redirectError(ProcessBuilder.Redirect.DISCARD).start();
  }

  private static JsonObject event(BufferedReader events) {
    try {
      return JsonParser.parseString(events.readLine()).getAsJsonObject();
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  private static void await(Callable<InputStream> page, String text) throws Exception {
    var deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
    var body = "";
    while (!body.contains(text) && System.nanoTime() < deadline) {
      Thread.sleep(100);
      try (var in = page.call()) {
        body = new String(in.readAllBytes(), StandardCharsets.UTF_8);
      }
    }
    assertThat(body).contains(text);
  }

  private static List<String> command(List<String> argv) {
    assertThat(argv.getFirst()).isEqualTo("tessera");
    var command = new ArrayList<>(argv);
    var name = System.getProperty("os.name").startsWith("Windows") ? "tessera.cmd" : "tessera";
    command.set(0, Path.of("target/tessera/bin", name).toAbsolutePath().toString());
    return command;
  }

  private String execute(int exit, List<String> argv) throws IOException, InterruptedException {
    var stdout = Files.createTempFile(directory, "stdout", ".log");
    var stderr = Files.createTempFile(directory, "stderr", ".log");
    var builder =
        new ProcessBuilder(command(argv))
            .directory(directory.toFile())
            .redirectOutput(stdout.toFile())
            .redirectError(stderr.toFile());
    builder.environment().put("JAVA_HOME", System.getProperty("java.home"));
    builder.environment().put("PATH", directory.toString());
    builder.environment().putAll(environment);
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
