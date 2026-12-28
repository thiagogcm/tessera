package dev.nthings.tessera.publish;

import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.SiteFixtures.docsSite;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.page.CompilationException;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("SiteWriter.writeToDirectory")
class SiteWriterTest {

  @TempDir private Path out;

  @Test
  @DisplayName("every page and file lands at its URL path with its exact bytes, beside the marker")
  void writesEveryPageAndFileAtItsUrlPath() throws IOException {
    var site =
        Compiler.forSite().compile(docsSite().withBaseUrl(URI.create("https://example.com")));

    SiteWriter.writeToDirectory(site, out.resolve("site"));

    var root = out.resolve("site");
    var pageFiles =
        Map.of(
            "/", "index.html",
            "/guide", "guide/index.html",
            "/guide/install", "guide/install/index.html",
            "/notes.html", "notes.html");
    assertThat(site.pages().keySet()).containsExactlyInAnyOrderElementsOf(pageFiles.keySet());
    pageFiles.forEach((route, file) ->
        assertThat(root.resolve(file))
            .hasBinaryContent(site.pages().get(route).getBytes(StandardCharsets.UTF_8)));
    site.assets()
        .forEach((path, file) ->
            assertThat(root.resolve(path.substring(1))).hasBinaryContent(file.content()));
    assertThat(root.resolve(".tessera-site")).isRegularFile();
    try (var written = Files.walk(root)) {
      assertThat(written.filter(Files::isRegularFile))
          .hasSize(site.pages().size() + site.assets().size() + 1);
    }
  }

  @Test
  @DisplayName("a relative output directory with dot segments resolves cleanly")
  void writesToARelativeDirectory() {
    var site = Compiler.forSite().compile(docsSite());
    var target = out.resolve("nested").resolve(".").resolve("site");
    var relative = Path.of("").toAbsolutePath().relativize(target);

    SiteWriter.writeToDirectory(site, relative);

    assertThat(target.resolve("index.html")).hasContent(site.pages().get("/"));
  }

  @Test
  @DisplayName(
      "files and directories left by an earlier build are replaced, top-level dot entries kept")
  void deletesStaleOutput() throws IOException {
    var site = Compiler.forSite().compile(docsSite());
    SiteWriter.writeToDirectory(site, out);
    Files.createDirectories(out.resolve("old/nested"));
    Files.writeString(out.resolve("old/nested/page.html"), "stale");
    Files.writeString(out.resolve("removed.html"), "stale");
    Files.writeString(out.resolve("index.html"), "stale");
    Files.createDirectories(out.resolve(".git"));
    Files.writeString(out.resolve(".git/HEAD"), "ref");

    SiteWriter.writeToDirectory(site, out);

    assertThat(out.resolve("old")).doesNotExist();
    assertThat(out.resolve("removed.html")).doesNotExist();
    assertThat(out.resolve(".git/HEAD")).hasContent("ref");
    assertThat(out.resolve("index.html")).hasContent(site.pages().get("/"));
  }

  @Test
  @DisplayName("a directory holding files of another origin is refused and left untouched")
  void refusesToReplaceUnmarkedFiles() throws IOException {
    var site = Compiler.forSite().compile(docsSite());
    Files.writeString(out.resolve("notes.txt"), "mine");

    assertThatIllegalArgumentException()
        .isThrownBy(() -> SiteWriter.writeToDirectory(site, out))
        .withMessageContaining(out.getFileName().toString())
        .withMessageContaining("PRESERVE");

    try (var entries = Files.list(out)) {
      assertThat(entries).containsExactly(out.resolve("notes.txt"));
    }
    assertThat(out.resolve("notes.txt")).hasContent("mine");
  }

  @Test
  @DisplayName("preserving another origin's files does not let a later build replace them")
  void preservingDoesNotClaimTheDirectory() throws IOException {
    var site = Compiler.forSite().compile(docsSite());
    Files.writeString(out.resolve("notes.txt"), "mine");
    SiteWriter.writeToDirectory(site, out, SiteWriter.Cleanup.PRESERVE);

    assertThatIllegalArgumentException().isThrownBy(() -> SiteWriter.writeToDirectory(site, out));
    assertThat(out.resolve("notes.txt")).hasContent("mine");
  }

  @Test
  void publicationMarkerCannotBeSuppliedByTheSite() throws IOException {
    var home = SiteRoute.of("/", PageDocument.of("Home", main().text("Home")));
    Files.writeString(out.resolve("notes.txt"), "mine");
    for (var path : List.of("/.tessera-site", "/.tessera-site/sub")) {
      var definition = SiteDefinition.of(home).withAssets(List.of(Asset.text(path, "data")));
      assertThatThrownBy(
              () -> {
                var site = Compiler.forSite().compile(definition);
                SiteWriter.writeToDirectory(site, out, SiteWriter.Cleanup.PRESERVE);
              })
          .isInstanceOf(CompilationException.class)
          .hasMessageContaining("file-path-collision")
          .hasMessageContaining("/.tessera-site");
      assertThat(out.resolve(".tessera-site")).doesNotExist();
      assertThat(out.resolve("notes.txt")).hasContent("mine");
    }
  }

  @Test
  @DisplayName("a directory holding only dot entries, such as a fresh checkout, is published into")
  void publishesBesideDotEntries() throws IOException {
    var site = Compiler.forSite().compile(docsSite());
    Files.createDirectories(out.resolve(".git"));
    Files.writeString(out.resolve(".git/HEAD"), "ref");

    SiteWriter.writeToDirectory(site, out);
    SiteWriter.writeToDirectory(site, out);

    assertThat(out.resolve(".git/HEAD")).hasContent("ref");
    assertThat(out.resolve("index.html")).hasContent(site.pages().get("/"));
  }

  @Test
  void switchesBetweenFileAndDirectory() {
    var page = PageDocument.of("Home", main().text("Home"));
    var file =
        Compiler.forSite()
            .compile(
                SiteDefinition.of(SiteRoute.of("/", page))
                    .withAssets(List.of(Asset.text("/guide", "old"))));
    var directory = Compiler.forSite().compile(docsSite());
    SiteWriter.writeToDirectory(file, out);
    SiteWriter.writeToDirectory(directory, out);
    assertThat(out.resolve("guide/index.html")).isRegularFile();
    SiteWriter.writeToDirectory(file, out);
    assertThat(out.resolve("guide")).hasContent("old");
  }

  @Test
  void preservesUnmanagedFilesAndLeavesPreviousOutputOnFailure() throws IOException {
    var site = Compiler.forSite().compile(docsSite());
    Files.writeString(out.resolve("notes.txt"), "mine");
    Files.writeString(out.resolve("guide"), "conflict");
    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> SiteWriter.writeToDirectory(site, out, SiteWriter.Cleanup.PRESERVE))
        .isInstanceOf(java.io.UncheckedIOException.class);
    assertThat(out.resolve("guide")).hasContent("conflict");
    assertThat(out.resolve("index.html")).doesNotExist();
    Files.delete(out.resolve("guide"));
    SiteWriter.writeToDirectory(site, out, SiteWriter.Cleanup.PRESERVE);
    assertThat(out.resolve("notes.txt")).hasContent("mine");
    assertThat(out.resolve("guide/index.html")).isRegularFile();
  }

  @Test
  void explicitHtmlPageCannotBeAnOutputDirectory() {
    var notes = SiteRoute.of("/notes.html", PageDocument.of("Notes", main().text("Notes")));
    var child = SiteRoute.of("/notes.html/child", PageDocument.of("Child", main().text("Child")));
    var site = SiteDefinition.of(notes);
    for (var conflict :
        List.of(
            site.withAssets(List.of(Asset.text("/notes.html/icon.svg", "svg"))),
            SiteDefinition.of(notes, child),
            SiteDefinition.of(child, notes))) {
      assertThatThrownBy(() -> Compiler.forSite().compile(conflict))
          .isInstanceOf(CompilationException.class)
          .hasMessageContaining("file-path-collision")
          .hasMessageContaining("/notes.html");
    }
    var compiler = Compiler.forSite().withOutputMode(OutputMode.external("/notes.html"));
    assertThatThrownBy(() -> compiler.compile(site))
        .isInstanceOf(CompilationException.class)
        .hasMessageContaining("file-path-collision")
        .hasMessageContaining("/notes.html");
  }

  @Test
  void detectsFileDirectoryConflictsBeforePublication() {
    for (var files :
        List.of(
            List.of(Asset.text("/icons", "a"), Asset.text("/icons/b.svg", "b")),
            List.of(Asset.text("/_headers/sub", "a")),
            List.of(Asset.text("/assets", "a")),
            List.of(Asset.text("/guide/index.html/sub", "a")))) {
      org.assertj.core.api.Assertions.assertThatThrownBy(
              () -> Compiler.forSite().compile(docsSite().withAssets(files)))
          .isInstanceOf(CompilationException.class)
          .hasMessageContaining("file-path-collision");
    }
  }

  @Test
  @DisplayName("the not-found page is written as 404.html")
  void writesNotFoundPage() {
    var site =
        Compiler.forSite()
            .compile(
                docsSite(SiteRoute.notFound(PageDocument.of("Not found", main().text("Gone")))));

    SiteWriter.writeToDirectory(site, out);

    assertThat(out.resolve("404.html")).hasContent(site.pages().get("/404.html"));
  }

  @Test
  @DisplayName("the working directory, its parents and the home directory are refused")
  void refusesUnsafeDirectories() {
    var site = Compiler.forSite().compile(docsSite());
    var working = Path.of("").toAbsolutePath();

    for (var unsafe :
        List.of(working, working.getParent(), Path.of(System.getProperty("user.home")))) {
      assertThatIllegalArgumentException()
          .isThrownBy(() -> SiteWriter.writeToDirectory(site, unsafe));
    }
  }
}
