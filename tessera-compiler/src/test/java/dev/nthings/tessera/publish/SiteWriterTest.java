package dev.nthings.tessera.publish;

import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.SiteFixtures.docsSite;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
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
    pageFiles.forEach((route, file) ->
        assertThat(root.resolve(file))
            .hasBinaryContent(site.page(route).html().getBytes(StandardCharsets.UTF_8)));
    site.assets()
        .forEach((path, file) ->
            assertThat(root.resolve(path.substring(1))).hasBinaryContent(file.content()));
  }

  @Test
  @DisplayName("a relative output directory with dot segments resolves cleanly")
  void writesToARelativeDirectory() {
    var site = Compiler.forSite().compile(docsSite());
    var target = out.resolve("nested").resolve(".").resolve("site");
    var relative = Path.of("").toAbsolutePath().relativize(target);

    SiteWriter.writeToDirectory(site, relative);

    assertThat(target.resolve("index.html")).hasContent(site.page("/").html());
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
    assertThat(out.resolve("index.html")).hasContent(site.page("/").html());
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
  @DisplayName("files preserved in a directory of ours stop later builds from replacing it")
  void preservedFilesEndOwnership() throws IOException {
    var site = Compiler.forSite().compile(docsSite());
    SiteWriter.writeToDirectory(site, out);
    Files.writeString(out.resolve("notes.txt"), "mine");
    SiteWriter.writeToDirectory(site, out, SiteWriter.Cleanup.PRESERVE);

    assertThatIllegalArgumentException().isThrownBy(() -> SiteWriter.writeToDirectory(site, out));
    assertThat(out.resolve("notes.txt")).hasContent("mine");
  }

  @Test
  @DisplayName("preserving only earlier output keeps the directory replaceable")
  void preservedOutputStaysOwned() {
    var page = SiteRoute.of("/", PageDocument.of("Home", main().text("Home")));
    var old = SiteDefinition.of(page).withAssets(List.of(Asset.text("/old.txt", "old")));
    SiteWriter.writeToDirectory(Compiler.forSite().compile(old), out);
    var site = Compiler.forSite().compile(SiteDefinition.of(page));

    SiteWriter.writeToDirectory(site, out, SiteWriter.Cleanup.PRESERVE);
    assertThat(out.resolve("old.txt")).hasContent("old");
    SiteWriter.writeToDirectory(site, out);
    assertThat(out.resolve("old.txt")).doesNotExist();
  }

  @Test
  @DisplayName("stale dot entries of an earlier build go, those of others stay")
  void replacesPublishedDotEntries() throws IOException {
    var page = SiteRoute.of("/", PageDocument.of("Home", main().text("Home")));
    var plain = SiteDefinition.of(page);
    var nested = plain.withAssets(List.of(Asset.text("/.well-known/security.txt", "old")));
    SiteWriter.writeToDirectory(Compiler.forSite().compile(nested), out);
    Files.createDirectories(out.resolve(".git/refs/tags"));

    var file = plain.withAssets(List.of(Asset.text("/.well-known", "file")));
    SiteWriter.writeToDirectory(Compiler.forSite().compile(file), out);
    assertThat(out.resolve(".well-known")).hasContent("file");
    assertThat(out.resolve(".git/refs/tags")).isDirectory();

    SiteWriter.writeToDirectory(Compiler.forSite().compile(nested), out);
    Files.writeString(out.resolve(".well-known/token"), "mine");
    SiteWriter.writeToDirectory(Compiler.forSite().compile(plain), out);
    assertThat(out.resolve(".well-known/security.txt")).doesNotExist();
    assertThat(out.resolve(".well-known/token")).hasContent("mine");
  }

  @Test
  @EnabledOnOs({OS.LINUX, OS.MAC})
  @DisplayName("kept directories keep their permissions, even one the writer cannot write to")
  void keepsDirectoryPermissions() throws IOException {
    var site = Compiler.forSite().compile(docsSite());
    var output = out.resolve("site");
    var locked = Files.createDirectories(output.resolve(".private"));
    Files.writeString(locked.resolve("key"), "mine");
    Files.setPosixFilePermissions(locked, PosixFilePermissions.fromString("r-x------"));
    Files.setPosixFilePermissions(output, PosixFilePermissions.fromString("rwx------"));
    try {
      SiteWriter.writeToDirectory(site, output);

      assertThat(locked.resolve("key")).hasContent("mine");
      assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(locked)))
          .isEqualTo("r-x------");
      assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(output)))
          .isEqualTo("rwx------");
      try (var entries = Files.list(out)) {
        assertThat(entries).containsExactly(output);
      }
    } finally {
      Files.setPosixFilePermissions(locked, PosixFilePermissions.fromString("rwx------"));
    }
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
    assertThatThrownBy(() -> SiteWriter.writeToDirectory(site, out, SiteWriter.Cleanup.PRESERVE))
        .isInstanceOf(UncheckedIOException.class);
    assertThat(out.resolve("guide")).hasContent("conflict");
    assertThat(out.resolve("index.html")).doesNotExist();
    Files.delete(out.resolve("guide"));
    SiteWriter.writeToDirectory(site, out, SiteWriter.Cleanup.PRESERVE);
    assertThat(out.resolve("notes.txt")).hasContent("mine");
    assertThat(out.resolve("guide/index.html")).isRegularFile();
  }

  @Test
  @DisplayName("a link in stale output is removed without touching what it points to")
  void leavesLinkTargetsAlone(@TempDir Path elsewhere) throws IOException {
    var site = Compiler.forSite().compile(docsSite());
    SiteWriter.writeToDirectory(site, out);
    Files.createDirectories(elsewhere.resolve("guide"));
    Files.writeString(elsewhere.resolve("guide/index.html"), "mine");
    Files.createSymbolicLink(out.resolve("album"), elsewhere);
    Files.delete(out.resolve("guide/index.html"));
    Files.createSymbolicLink(
        out.resolve("guide/index.html"), elsewhere.resolve("guide/index.html"));

    SiteWriter.writeToDirectory(site, out);

    assertThat(elsewhere.resolve("guide/index.html")).hasContent("mine");
    assertThat(out.resolve("album")).doesNotExist();
    assertThat(out.resolve("guide/index.html")).hasContent(site.page("/guide").html());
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

  @Test
  @DisplayName("the home directory is refused by its real path when user.home is a link to it")
  void refusesTheTargetOfALinkedHome() throws IOException {
    var site = Compiler.forSite().compile(docsSite());
    var home = Files.createDirectory(out.resolve("home"));
    var configured = System.getProperty("user.home");
    System.setProperty("user.home", Files.createSymbolicLink(out.resolve("link"), home).toString());
    try {
      assertThatIllegalArgumentException()
          .isThrownBy(() -> SiteWriter.writeToDirectory(site, home));
    } finally {
      System.setProperty("user.home", configured);
    }
    assertThat(home).isEmptyDirectory();
  }
}
