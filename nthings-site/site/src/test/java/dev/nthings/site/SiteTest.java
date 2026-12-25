package dev.nthings.site;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.site.content.Library;
import dev.nthings.site.ui.Trial;
import dev.nthings.tessera.compiler.CompiledSite;
import dev.nthings.tessera.document.WasmBundle;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/// The whole site, built from three small repositories. Compiling it also checks every link.
@DisplayName("Site")
class SiteTest {
  private static final byte[] EMPTY_MODULE = {0, 'a', 's', 'm', 1, 0, 0, 0};

  private static CompiledSite site;
  private static String revision = "";

  @BeforeAll
  static void compile(@TempDir Path directory) throws IOException, InterruptedException {
    var content = directory.resolve("site");
    write(
        content,
        "sources.yaml",
        "branch: main\ndocs: docs\nsources:\n"
            + "  - https://example.com/adf4j\n  - https://example.com/otlp4j\n");
    write(content, "projects/website.md", front("This site") + "Written in Java.\n");
    write(
        content,
        "blog/first.md",
        "---\ntitle: First\ndescription: A post.\npubDate: 2026-01-02\ntags: [Java]\n---\nHello.\n");
    commit(content);

    var upstream = directory.resolve("upstream/adf4j");
    write(upstream, "docs/project.md", front("adf4j") + "See the [guide](guide.md#install).\n");
    write(
        upstream,
        "docs/guide.md",
        """
        # adf4j: Guide

        ## Install

        ```java
        var a = 1;
        ```

        Built by [the script](../build.sh).

        ```mermaid
        flowchart LR
            json[ADF JSON] --> markdown[Markdown]
        ```
        """);
    write(upstream, "docs/_draft.md", "# Draft\n");
    commit(upstream);
    var clones = Files.createDirectories(directory.resolve("clones"));
    git(clones, "clone", "--quiet", upstream.toString());
    var gateway = directory.resolve("upstream/otlp4j");
    write(gateway, "docs/project.md", front("otlp4j") + "Receives telemetry.\n");
    commit(gateway);
    git(clones, "clone", "--quiet", gateway.toString());
    revision = git(upstream, "log", "-1", "--format=%h").strip();

    var library = Library.read(content, directory.resolve("cache"), clones);
    var bundle = new WasmBundle("run();".getBytes(StandardCharsets.UTF_8), EMPTY_MODULE);
    var lab = new Trial.Lab(bundle, 1.5);
    site = Site.compile(library, new Trial.Labs(lab, lab));
  }

  private static String front(String title) {
    return "---\ntitle: " + title + "\ndescription: What it is.\ntags: [Java]\n---\n";
  }

  private static void write(Path directory, String name, String text) throws IOException {
    var file = directory.resolve(name);
    Files.createDirectories(Objects.requireNonNull(file.getParent()));
    Files.writeString(file, text);
  }

  private static void commit(Path directory) throws IOException, InterruptedException {
    git(directory, "init", "--quiet", "--initial-branch=main");
    git(directory, "add", ".");
    git(
        directory,
        "-c",
        "user.name=Test",
        "-c",
        "user.email=test@example.com",
        "-c",
        "commit.gpgsign=false",
        "commit",
        "--quiet",
        "--message=Test");
  }

  private static String git(Path directory, String... arguments)
      throws IOException, InterruptedException {
    var command = new ArrayList<>(List.of("git"));
    command.addAll(List.of(arguments));
    var process =
        new ProcessBuilder(command).directory(directory.toFile()).redirectErrorStream(true).start();
    var output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    assertThat(process.waitFor()).as(output).isZero();
    return output;
  }

  private static String page(String route) {
    return Objects.requireNonNull(site.pages().get(route), route);
  }

  @Test
  @DisplayName("every project, documentation page and post has a page, and a draft has none")
  void publishesPages() {
    assertThat(site.pages())
        .containsKeys(
            "/",
            "/projects",
            "/projects/adf4j",
            "/projects/adf4j/guide",
            "/projects/adf4j/demo",
            "/projects/otlp4j",
            "/projects/otlp4j/demo",
            "/projects/website",
            "/blog",
            "/blog/first",
            "/about")
        .doesNotContainKey("/projects/adf4j/_draft");
  }

  @Test
  @DisplayName("links between files become links between pages, and others lead to the repository")
  void resolvesLinks() {
    assertThat(page("/projects/adf4j")).contains("href=\"/projects/adf4j/guide/#install\"");
    assertThat(page("/projects/adf4j/guide"))
        .contains("href=\"https://example.com/adf4j/blob/" + revision + "/build.sh\"");
  }

  @Test
  @DisplayName("a page names the commit it was read from and drops the project from its title")
  void namesItsRevision() {
    assertThat(page("/projects/adf4j/guide"))
        .contains("<title>Guide | adf4j | NThings</title>", revision);
  }

  @Test
  @DisplayName("a diagram is drawn in the page and described in words")
  void drawsDiagrams() {
    assertThat(page("/projects/adf4j/guide"))
        .contains("<svg", "ADF JSON")
        .containsPattern("role=\"img\"[^>]*aria-label=\"[^\"]*Markdown")
        .doesNotContain("flowchart LR");
  }

  @ParameterizedTest
  @ValueSource(strings = {"adf4j", "otlp4j"})
  @DisplayName("a bench waits for a press, and only the button that starts it works before that")
  void benchWaits(String project) {
    var demo = page("/projects/" + project + "/demo");
    var host = demo.substring(demo.indexOf("data-tessera-bundle"), demo.indexOf("</main>"));
    var working =
        Pattern.compile("<button(?![^>]*\\sdisabled)[^>]*>")
            .matcher(host)
            .results()
            .map(found -> host.substring(found.end(), host.indexOf("</button>", found.end())))
            .toList();

    assertThat(host).contains("data-tessera-activation=\"press\"");
    assertThat(page("/projects/" + project)).contains("href=\"/projects/" + project + "/demo/\"");
    assertThat(working).singleElement().asString().contains("Run " + project + " here");
  }
}
