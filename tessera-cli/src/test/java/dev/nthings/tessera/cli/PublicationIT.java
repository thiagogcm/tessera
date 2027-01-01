package dev.nthings.tessera.cli;

import static dev.nthings.tessera.cli.JsonReply.at;
import static dev.nthings.tessera.cli.JsonReply.flag;
import static dev.nthings.tessera.cli.JsonReply.integer;
import static dev.nthings.tessera.cli.JsonReply.list;
import static dev.nthings.tessera.cli.JsonReply.object;
import static dev.nthings.tessera.cli.JsonReply.text;
import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonElement;
import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.SiteProject;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.diagnostic.ContentOrigin;
import dev.nthings.tessera.diagnostic.EditorialRule;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.publish.SiteWriter;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Builds and snapshots")
class PublicationIT extends CommandLineSuite {
  @Test
  @DisplayName("a source tree builds without Maven, and a broken edit keeps the last site")
  void compilesWithoutMaven() throws Exception {
    var source = sources();
    var code = Files.readString(source);
    var id = text(run(0, "build"), "data.snapshot.id");
    Files.writeString(source, code.replace("Billing", "Checkout"));
    run(0, "build");
    assertThat(Files.readString(directory.resolve("target/site/index.html"))).contains("Checkout");
    Files.writeString(source, "class Site {");
    assertThat(text(run(4, "build"), "error.code")).isEqualTo("project.build");
    assertThat(snapshot(id).site().page("/").html()).contains("Billing");
    assertThat(Files.readString(directory.resolve("target/site/index.html"))).contains("Checkout");
  }

  @Test
  @DisplayName("a project without a valid configuration is refused before its build runs")
  void rejectsAnUnknownProject() throws Exception {
    var root = Files.createDirectory(directory.resolve("Unconfigured site"));
    Files.writeString(root.resolve("pom.xml"), "<project>");
    var missing = object(run(3, "routes", "--project", root.toString()), "error");
    assertThat(text(missing, "message")).contains("tessera.properties");
    Files.writeString(root.resolve("tessera.properties"), "module=..\nsite=docs.Blog");
    var error = object(run(4, "explain", "/", "--project", root.toString()), "error");
    assertThat(text(error, "message")).contains("module");
    assertThat(root.resolve("target")).doesNotExist();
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

  private Path handbook() throws IOException {
    var target = project(Handbook.class);
    Files.writeString(directory.resolve("guide.txt"), "Guide\nhttps://example.org/install");
    return target;
  }

  @Test
  @DisplayName("a build reports warnings, and a failed one keeps the published files")
  void keepsTheLastGoodOutput() throws Exception {
    var target = handbook();
    var file = directory.resolve("guide.txt");
    var reply = run(0, "build", "--reuse");
    var warning = object(reply, "diagnostics.0");
    assertThat(text(warning, "severity")).isEqualTo("WARNING");
    var source = object(warning, "location.source");
    assertThat(text(source, "file")).isEqualTo("guide.txt");
    assertThat(integer(source, "line")).isEqualTo(2);
    var advice = object(run(0, "diagnose", text(warning, "rule")), "data");
    assertThat(text(advice, "editorialRule")).isEqualTo("HEADING_LEVEL_SKIP");

    Files.writeString(file, "Updated guide\n/missing");
    var rejected = run(4, "build", "--reuse");
    var id = text(reply, "data.snapshot.id");
    assertThat(text(rejected, "error.message")).contains(id);
    assertThat(list(rejected, "diagnostics").asList())
        .extracting(item -> text(item, "severity"))
        .containsExactly("WARNING", "ERROR");
    assertThat(Files.readString(target.resolve("site/index.html")))
        .contains("https://example.org/install")
        .doesNotContain("/missing", "guide.txt");
  }

  @Test
  @DisplayName("a prepared site is inspected after a failed edit and without the project classes")
  void replaysWithoutTheProject() throws Exception {
    var target = handbook();
    var prepared = run(0, "prepare", "--reuse");
    var snapshot = object(prepared, "data.snapshot");
    var id = text(snapshot, "id");
    Files.writeString(directory.resolve("guide.txt"), "Changed\n/missing");
    var failure = object(run(4, "prepare", "--reuse"), "error");
    assertThat(text(failure, "message")).contains(id, "/missing");
    Files.delete(target.resolve("tessera-runtime.path"));
    Files.delete(target.resolve("classes"));
    var read = follow(list(prepared, "next.0"));
    assertThat(object(read, "data.snapshot")).isEqualTo(snapshot);
    assertThat(list(read, "data.viewports").toString())
        .contains("Guide", "Install")
        .doesNotContain("Changed");
    var layout = follow(list(read, "next.0"));
    assertThat(object(layout, "data.snapshot")).isEqualTo(snapshot);
    assertThat(list(layout, "diagnostics").toString()).contains("guide.txt");
  }

  @Test
  @DisplayName("a damaged snapshot is refused with the command that prepares it again")
  void detectsADamagedSnapshot() throws Exception {
    var target = handbook();
    var prepared = run(0, "prepare", "--release", "--reuse");
    var snapshot = object(prepared, "data.snapshot");
    var id = text(snapshot, "id");
    try (var files = Files.walk(target)) {
      var artifact = files.filter(file -> file.endsWith(id)).findFirst().orElseThrow();
      Files.writeString(artifact, "Interrupted copy");
    }
    var error = object(run(3, "inspect", "/", "--snapshot", id, "--accessibility"), "error");
    var recovery = list(error, "next.0");
    assertThat(recovery.asList().stream().map(JsonElement::getAsString))
        .contains("prepare", "--release", directory.toString());
  }

  @Test
  @DisplayName("reported sizes are those of the published files")
  void reportsSizes() throws Exception {
    var root = handbook().resolve("site");
    var reply = run(0, "build", "--sizes", "--reuse");
    var data = object(reply, "data");
    var sizes = object(data, "sizes");
    var files = list(sizes, "files").asList();
    var html = Files.size(root.resolve("index.html"));
    long external = 0;
    assertThat(files).hasSize(1 + integer(data, "assets"));
    for (var item : files) {
      var file = item.getAsJsonObject();
      var path = text(file, "path");
      var bytes = Files.size(root.resolve(path.substring(1)));
      assertThat(at(file, "bytes").getAsLong()).isEqualTo(bytes);
      if (!flag(file, "html")) {
        external += bytes;
      }
    }
    assertThat(at(sizes, "htmlBytes").getAsLong()).isEqualTo(html);
    assertThat(at(sizes, "externalBytes").getAsLong()).isEqualTo(external);
    assertThat(at(sizes, "totalBytes").getAsLong()).isEqualTo(html + external);
    var text = execute(0, List.of("tessera", "build", "--sizes", "--reuse"));
    assertThat(text)
        .contains(
            (html + external) + " bytes published",
            html + " HTML",
            external + " external",
            html + "  HTML  /index.html",
            Files.size(root.resolve("_headers")) + "  asset  /_headers");
  }

  public static final class Edition implements SiteProject {
    @Override
    public SiteDefinition definition() {
      var edition = UUID.randomUUID().toString();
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

  @Test
  @DisplayName(
      "a snapshot replays every published byte, and an inspection build leaves the site alone")
  void replaysEveryByte() throws Exception {
    var target = project(Edition.class);
    var suggestion = list(run(0, "api", "release snapshot"), "next.0");
    suggestion.add("--reuse");
    var build = object(follow(suggestion), "data");
    var id = text(build, "snapshot.id");
    var replay = snapshot(id);
    var copy = target.resolve("copy");
    SiteWriter.writeToDirectory(replay.site(), copy);
    var edition = Files.readString(target.resolve("site/edition.txt"));
    assertThat(Files.readAllLines(directory.resolve("editions"))).containsExactly(edition);
    assertThat(Files.readString(copy.resolve("issue/index.html"))).contains(edition);
    var paths =
        list(build, "sizes.files").asList().stream()
            .map(file -> text(file, "path").substring(1))
            .toList();
    assertThat(paths).contains("edition.txt", "index.html", "issue/index.html", "_headers");
    try (var files = Files.walk(copy)) {
      assertThat(
              files
                  .filter(Files::isRegularFile)
                  .map(copy::relativize)
                  .filter(path -> !path.endsWith(".tessera-site"))
                  .map(path -> path.toString().replace(File.separatorChar, '/')))
          .containsExactlyInAnyOrderElementsOf(paths);
    }
    for (var path : paths) {
      assertThat(Files.mismatch(copy.resolve(path), target.resolve("site").resolve(path)))
          .as(path)
          .isEqualTo(-1);
    }
    var inspection = object(run(0, "build", "--sources", "--sizes", "--reuse"), "data");
    var inspected = text(inspection, "snapshot.id");
    assertThat(Files.readString(target.resolve("inspection/site/edition.txt")))
        .isNotEqualTo(edition);
    assertThat(Files.readString(target.resolve("site/edition.txt"))).isEqualTo(edition);
    var styles =
        object(
            run(
                0,
                "inspect",
                "/issue/",
                "--snapshot",
                inspected,
                "--selector",
                "h1",
                "--property",
                "font-size"),
            "data");
    assertThat(list(styles, "viewports").toString()).contains("37px", "PublicationIT.java");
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
  @DisplayName("a build reads its inputs once, refuses a second writer and rejects changed inputs")
  void isolatesABuild() throws Exception {
    var target = project(Bulletin.class);
    var headline = Files.writeString(target.resolve("classes/headline.txt"), "Morning");
    var first = object(run(0, "build", "--reuse"), "data.snapshot");
    var id = text(first, "id");
    Files.writeString(headline, "Evening");
    var hold = Files.createFile(directory.resolve("hold"));
    try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
      var publication = executor.submit(() -> run(4, "build", "--reuse", "--sizes"));
      try {
        var deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (!Files.exists(directory.resolve("loading"))
            && !publication.isDone()
            && System.nanoTime() < deadline) {
          Thread.sleep(20);
        }
        assertThat(directory.resolve("loading")).exists();
        var busy = object(run(4, "prepare", "--release", "--reuse"), "error");
        assertThat(text(busy, "code")).isEqualTo("project.busy");
        Files.writeString(headline, "Weekend");
        assertThat(snapshot(id).site().pages().firstEntry().getValue().html()).contains("Morning");
      } finally {
        Files.delete(hold);
      }
      var error = publication.get().getAsJsonObject("error");
      assertThat(text(error, "code")).isEqualTo("project.inputsChanged");
      assertThat(text(error, "message")).contains(id);
      assertThat(list(error, "next.0").asList().stream().map(JsonElement::getAsString))
          .contains("build", "--sizes", directory.toString())
          .doesNotContain("--reuse");
    }
    assertThat(Files.readString(directory.resolve("rendered"))).isEqualTo("Evening");
    assertThat(Files.readString(target.resolve("site/index.html"))).contains("Morning");
    var last = object(run(0, "build", "--reuse"), "data.snapshot");
    assertThat(Files.readString(target.resolve("site/index.html"))).contains("Weekend");
    assertThat(at(last, "build.runtimeSha256")).isNotEqualTo(at(first, "build.runtimeSha256"));
  }
}
