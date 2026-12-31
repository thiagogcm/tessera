package dev.nthings.site;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import dev.nthings.site.content.Library;
import dev.nthings.site.lab.search.Entry;
import dev.nthings.site.lab.search.Entry.Kind;
import dev.nthings.site.ui.Trial;
import dev.nthings.tessera.document.WasmBundle;
import dev.nthings.tessera.site.CompiledSite;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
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

  private static Library library;
  private static CompiledSite site;
  private static String revision = "";

  @BeforeAll
  static void compile(@TempDir Path directory) throws IOException, InterruptedException {
    var content = directory.resolve("site");
    write(
        content,
        "sources.yaml",
        "branch: main\nsources:\n"
            + "  - https://example.com/adf4j\n  - https://example.com/otlp4j\n");
    write(content, "about.md", "Writes software.\n");
    write(content, "projects/website.md", front("This site") + "Written in Java.\n");
    write(
        content,
        "blog/first.md",
        "---\ntitle: First\ndescription: A post.\npubDate: 2026-01-02\ntags: [Java]\n---\nHello.\n");
    write(
        content,
        "blog/code-is-cheap-verification-is-not.md",
        "---\ntitle: Verification\ndescription: A post.\npubDate: 2026-01-03\ntags: [Java]\n---\nHi.\n");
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
    write(
        gateway, "docs/project.md", front("otlp4j") + "Receives telemetry, and sampled traces.\n");
    write(gateway, "docs/public-api.md", "# API\n\n| `Gate<T>` | [Gates](gates.md#open) |\n");
    write(
        gateway,
        "core/src/main/java/module-info.java",
        "module org.gate {\n  exports org.gate;\n}\n");
    write(
        gateway,
        "docs/gates.md",
        "# Gates\n\n## Open\n\n```java\ngate.open();\n```\n\nA latch keeps it shut.\n");
    write(
        gateway,
        "docs/start.md",
        "---\ntitle: Start\n---\n\nLift the latch, and the latch stays up.\n\n```java\nGate.of(1).open();\ngate.open();\n```\n\n```java does-not-compile\ngate.open(1);\n```\n");
    write(
        gateway,
        "core/src/main/java/org/gate/Gate.java",
        """
        package org.gate;

        /// Lets telemetry in.
        public interface Gate<T> {
          /// Opens it.
          void open();

          static <T> Gate<T> of(T value) {
            return () -> {};
          }
        }
        """);
    write(
        content,
        "examples/otlp4j.java",
        "class Surroundings {\n  org.gate.Gate<String> gate;\n}\n");
    commit(gateway);
    git(clones, "clone", "--quiet", gateway.toString());
    revision = git(upstream, "log", "-1", "--format=%h").strip();

    library = Library.read(content, directory.resolve("cache"), clones);
    var labs = new Trial.Labs(bundle("adf"), bundle("otlp"), bundle("lucene"));
    var project = new Site();
    site = project.compiler().compile(project.definition(library, labs));
  }

  private static WasmBundle bundle(String entry) {
    return new WasmBundle(entry, "run();".getBytes(StandardCharsets.UTF_8), EMPTY_MODULE);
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
            "/projects/otlp4j/types",
            "/projects/website",
            "/blog",
            "/blog/first",
            "/about",
            "/search")
        .doesNotContainKeys("/projects/adf4j/_draft", "/projects/adf4j/types");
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
  @DisplayName("a public API can span unrelated top-level packages")
  void packageRoots() {
    assertThat(PublicTypes.shared(List.of("dev.tools", "org.example"))).isEmpty();
    assertThat(PublicTypes.shared(List.of("org.api", "org.api.io"))).isEqualTo("org.api");
    assertThat(PublicTypes.shared(List.of("org.api", "org.api2"))).isEqualTo("org");
  }

  @Test
  @DisplayName("examples link each referenced public type once without adding it to copied code")
  void exampleApi() {
    var start = Jsoup.parse(page("/projects/otlp4j/start"));
    var example = Objects.requireNonNull(start.selectFirst("[data-example]"));
    assertThat(example.select(".api a").eachAttr("href"))
        .containsExactly("/projects/otlp4j/types/#Gate");
    assertThat(example.select("pre button, pre .api")).isEmpty();
    assertThat(example.select("[data-tessera-code-controls] button").eachText())
        .containsExactly("Wrap", "Copy");
  }

  @Test
  @DisplayName(
      "the activity chart publishes all weeks and waits for script before enabling the slider")
  void activity() {
    var home = Jsoup.parse(page("/"));
    var slider =
        Objects.requireNonNull(home.selectFirst("[data-activity] input[type=range][hidden]"));
    assertThat(slider.attr("data-weeks").split(",")).hasSize(30);
    assertThat(home.select("[data-counts]"))
        .hasSize(2)
        .allSatisfy(channel -> assertThat(channel.attr("data-counts").split(",")).hasSize(30));
  }

  @Test
  @DisplayName("a diagram is drawn in the page and described in words")
  void drawsDiagrams() {
    assertThat(page("/projects/adf4j/guide"))
        .contains("<svg", "ADF JSON")
        .containsPattern("role=\"img\"[^>]*aria-label=\"[^\"]*Markdown")
        .doesNotContain("flowchart LR");
  }

  @Test
  @DisplayName("a name in an example shows its card and leads to its guide, or to its source there")
  void describesExamples() {
    var start = Jsoup.parse(page("/projects/otlp4j/start"));
    var gates = Jsoup.parse(page("/projects/otlp4j/gates"));
    var names = start.select("pre [data-name]");

    assertThat(names)
        .extracting(Element::text)
        .containsExactly("Gate", "of", "open", "gate", "open", "gate", "open");
    assertThat(names)
        .extracting(name -> name.attr("tabindex"))
        .containsExactly("", "", "", "", "-1", "-1", "0");
    assertThat(names.getFirst().attr("href")).isEqualTo("/projects/otlp4j/gates/#open");
    assertThat(names.get(2).attr("href"))
        .matches("https://example.com/otlp4j/blob/\\w+/core/src/main/java/org/gate/Gate.java#L6");
    assertThat(card(start, names.getFirst()).text())
        .isEqualTo("interface org.gate interface Gate<T> Lets telemetry in. Explained in Gates");
    assertThat(card(gates, gates.select("pre [data-name]").getFirst()).text())
        .isEqualTo(
            "variable outside this example Gate<String> gate Gate: Lets telemetry in."
                + " Gate.java, line 4");
    assertThat(card(start, names.getLast()).text())
        .startsWith("compiler error method open in interface Gate<T> cannot be applied");
    assertThat(start.select(".compiled").eachText())
        .satisfiesExactly(
            compiled -> assertThat(compiled).startsWith("Compiled with "),
            rejected -> assertThat(rejected).startsWith("Rejected by the compiler with "));
    assertThat(page("/projects/adf4j/guide")).doesNotContain("Compiled with");
  }

  @Test
  @DisplayName("a public type opens to its declaration, the pages about it and its members")
  void listsTypes() {
    var types = Jsoup.parse(page("/projects/otlp4j/types"));
    var gate = Objects.requireNonNull(types.getElementById("Gate"));

    assertThat(types.select("h2").eachText()).contains("otlp4j");
    assertThat(types.select("[data-types] input[type=search]").eachAttr("aria-label"))
        .containsExactly("Filter public types");
    assertThat(gate.select(".permalink").eachAttr("href")).containsExactly("#Gate");
    assertThat(Objects.requireNonNull(gate.parent()).select("summary").text())
        .isEqualTo("Gate interface Lets telemetry in.");
    assertThat(gate.select("dl a"))
        .extracting(Element::text, link -> link.attr("href").replaceFirst("blob/\\w+", "blob"))
        .containsExactly(
            tuple("Gates", "/projects/otlp4j/gates/#open"),
            tuple("Gates", "/projects/otlp4j/gates/"),
            tuple("Start", "/projects/otlp4j/start/"),
            tuple(
                "Gate.java, line 4",
                "https://example.com/otlp4j/blob/core/src/main/java/org/gate/Gate.java#L4"));
    assertThat(gate.select("li").eachText())
        .containsExactly("void open() Opens it.", "static <T> Gate<T> of(T value)");
    assertThat(page("/projects/otlp4j/start")).contains("href=\"/projects/otlp4j/types/\"");
  }

  @Test
  @DisplayName("the post about verification shows one recorded run for each defect")
  void showsRuns() {
    var post = Jsoup.parse(page("/blog/code-is-cheap-verification-is-not"));

    assertThat(post.select("input[name=defect]")).hasSize(5);
    assertThat(post.select("input[name=defect][checked]")).hasSize(1);
    assertThat(post.select(".run h3 .broken").eachText())
        .containsExactly("3 of 4 hold", "3 of 4 hold", "3 of 4 hold", "3 of 4 hold");
    assertThat(post.select(".run .contradicts")).hasSize(4);
    assertThat(page("/blog/first")).doesNotContain("name=\"defect\"");
  }

  @Test
  @DisplayName("the search finds sections and types, without the frame of their pages")
  void collectsEntries() {
    var entries = Entries.of(library, site);

    assertThat(entries)
        .contains(
            new Entry(
                Kind.DOCS,
                "Install",
                "/projects/adf4j/guide/#install",
                "adf4j, Guide",
                "Built by the script."),
            new Entry(
                Kind.POST,
                "First",
                "/blog/first/",
                "Writing",
                "A post. 2 Jan 2026, 1 min read Hello."),
            new Entry(
                Kind.TYPE,
                "Gate",
                "/projects/otlp4j/types/#Gate",
                "otlp4j, org.gate",
                "Lets telemetry in. interface Gate<T> Opens it. void open()"
                    + " static <T> Gate<T> of(T value)"));
    assertThat(entries).extracting(Entry::url).doesNotHaveDuplicates().doesNotContain("/search/");
    assertThat(entries)
        .extracting(Entry::text)
        .noneMatch(text -> text.contains("Skip to content") || text.contains("Compiled with"));
  }

  @Test
  @DisplayName("the search page shows the answer to one query, with the reasons for each result")
  void publishesAnAnswer() {
    var search = Jsoup.parse(page("/search"));
    var bench = Objects.requireNonNull(search.getElementById("search-bench"));
    var result = bench.select(".results > li");

    assertThat(site.assets()).containsKey("/search/index.bin");
    assertThat(bench.select(".typed").eachText()).containsExactly("sampled", "traces");
    assertThat(bench.select(".stem").eachText()).containsExactly("sampl", "trace");
    var overview =
        Objects.requireNonNull(result.selectFirst("li:has(h3 a[href='/projects/otlp4j/'])"));
    assertThat(overview.select("mark").eachText()).containsExactly("sampled", "traces");
    assertThat(overview.select(".why li")).hasSize(2);
    assertThat(bench.select("button:not([disabled])")).isEmpty();
    assertThat(page("/projects/website")).contains("href=\"/search/\"");
  }

  @Test
  @DisplayName("a page leads to sections of other pages that are about the same things")
  void relatesSections() {
    var start = Jsoup.parse(page("/projects/otlp4j/start"));
    var related =
        Objects.requireNonNull(start.selectFirst("nav[data-search-ignore] .why")).parent();

    assertThat(related.select("a").eachAttr("href"))
        .containsExactly("/projects/otlp4j/gates/#open");
    assertThat(related.text()).isEqualTo("Open in Gates Both mention latch");
    assertThat(page("/projects/website")).doesNotContain("Related sections");
  }

  private static Element card(Document page, Element name) {
    return Objects.requireNonNull(page.getElementById(name.attr("aria-describedby")));
  }

  @ParameterizedTest
  @ValueSource(strings = {"adf4j", "otlp4j"})
  @DisplayName("a published lab offers a readable sample without requiring JavaScript")
  void recordedSample(String project) {
    var demo = Jsoup.parse(page("/projects/" + project + "/demo"));
    var bench = Objects.requireNonNull(demo.selectFirst(".experiment"));
    var controls = bench.select(project.equals("otlp4j") ? ".waterfall button" : ".modes button");
    assertThat(controls).isNotEmpty().allMatch(button -> button.hasAttr("disabled"));
    if (project.equals("otlp4j")) {
      assertThat(bench.select(".waterfall li").eachText())
          .anyMatch(row -> row.contains("authorize card"));
    } else {
      assertThat(bench.select(".sheet").text()).isNotBlank();
      assertThat(bench.select(".forms pre").text()).isNotBlank();
    }
    assertThat(page("/projects/" + project)).contains("href=\"/projects/" + project + "/demo/\"");
  }
}
