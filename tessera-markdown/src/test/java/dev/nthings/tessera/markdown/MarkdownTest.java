package dev.nthings.tessera.markdown;

import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.p;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.tuple;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.Callout;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.diagnostic.SourceLocation;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.inspect.SourceTracking;
import dev.nthings.tessera.page.CompilationException;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Markdown")
class MarkdownTest {

  private static final Markdown MARKDOWN = Markdown.of();

  private static Document render(Markdown markdown, String source) {
    return render(markdown.parse(source).body());
  }

  private static Document render(String source) {
    return render(MARKDOWN, source);
  }

  private static Document render(Content body) {
    var page = Compiler.forPage().compile(PageDocument.of("Test", inMain(body)));
    return Jsoup.parse(page.html());
  }

  private static Content inMain(Content body) {
    return main().child(body);
  }

  private static Element first(Document dom, String selector) {
    var found = dom.selectFirst(selector);
    assertThat(found).as(selector).isNotNull();
    return found;
  }

  @Nested
  @DisplayName("source locations")
  class SourceLocations {

    @Test
    @DisplayName(
        "a broken link is reported at its line and column in the file, front matter included")
    void preservesFileCoordinatesAfterFrontMatter(@TempDir Path directory) throws IOException {
      var file =
          Files.writeString(
              directory.resolve("guide.md"),
              "---\r\ntitle: Guide\r\n---\r\n\r\nSee [missing](/gone)\r\n");
      var parsed = MARKDOWN.parse(file);
      var site =
          SiteDefinition.of(
              SiteRoute.of("/guide", PageDocument.of("Guide", inMain(parsed.body()))));
      var failure =
          assertThatExceptionOfType(CompilationException.class)
              .isThrownBy(() -> Compiler.forSite().compile(site))
              .actual();
      var diagnostic = failure.diagnostics().getFirst();
      assertThat(diagnostic.rule()).isEqualTo("missing-route-or-asset");
      assertThat(diagnostic.location().route()).isEqualTo("/guide");
      assertThat(diagnostic.location().source())
          .isEqualTo(SourceLocation.diagnostic(file.toString(), 5, 5));
      assertThat(failure.getMessage()).contains(file + ":5:5");
    }

    @Test
    @DisplayName("an inline element is reported at its own column")
    void locatesInlineElements() {
      var page =
          PageDocument.of(
              "Test", inMain(MARKDOWN.parse("sync.md", "Hi [there](javascript:alert(1))").body()));
      var failure =
          assertThatExceptionOfType(CompilationException.class)
              .isThrownBy(() -> Compiler.forPage().compile(page))
              .actual();
      assertThat(failure.diagnostics())
          .anySatisfy(d -> {
            assertThat(d.rule()).isEqualTo("script-url");
            assertThat(d.location().source()).isEqualTo(SourceLocation.diagnostic("sync.md", 1, 4));
          });
    }

    @Test
    @DisplayName("Markdown inside Java is named by its first words, so its call can be found")
    void namesMarkdownInsideJava() {
      var body = Markdown.md("Read **all** of [the guide](/gone) before you start, please.");
      var site = SiteDefinition.of(SiteRoute.of("/", "Home", inMain(body)));
      assertThatExceptionOfType(CompilationException.class)
          .isThrownBy(() -> Compiler.forSite().compile(site))
          .withMessageContaining("(md(\"Read **all** of [the guide](/gone) befor...\"):1:17)");
    }

    @Test
    @DisplayName("are never published")
    void neverPublishesMarkdownOrigins() {
      for (var tracking : List.of(false, true)) {
        var dom =
            SourceTracking.run(
                tracking,
                () -> render(MARKDOWN.parse("/private/guide.md", "[Guide](/guide)").body()));
        assertThat(dom.html()).doesNotContain("/private/guide.md");
        assertThat(first(dom, "a").hasAttr("data-tessera-origin")).isFalse();
      }
    }

    @Test
    @DisplayName("invalid YAML is reported at its line in the file")
    void mapsYamlErrorsToOriginalLines() {
      var failure =
          assertThatExceptionOfType(MarkdownParseException.class)
              .isThrownBy(() -> MARKDOWN.parse("docs.md", "---\ntitle: Good\nother: ]\n---\nHello"))
              .actual();
      assertThat(failure.diagnostic().rule()).isEqualTo("markdown-front-matter");
      assertThat(failure.diagnostic().location().source())
          .isEqualTo(SourceLocation.diagnostic("docs.md", 3, 8));
    }
  }

  @Nested
  @DisplayName("front matter")
  class FrontMatterTest {

    @Test
    @DisplayName("reads scalars and lists, and keeps the raw YAML")
    void readsFrontMatter() {
      var page =
          MARKDOWN.parse(
              """
              ---
              title: Hello
              tags:
                - java
                - web
              ---
              Body
              """);

      assertThat(page.frontMatter().value("title")).hasValue("Hello");
      assertThat(page.frontMatter().list("tags")).containsExactly("java", "web");
      assertThat(page.frontMatter().value("missing")).isEmpty();
      assertThat(page.frontMatter().values().keySet()).containsExactly("title", "tags");
      assertThat(page.frontMatter().yaml()).isEqualTo("title: Hello\ntags:\n  - java\n  - web\n");
      assertThat(render(page.body()).select("main > p").text()).isEqualTo("Body");
    }

    @Test
    void readsFlowSequencesAndQuotedScalars() {
      var front =
          MARKDOWN
              .parse(
                  """
                  ---
                  title: "One: two"
                  tags: [ "java, web", 'it''s', 007, true ] # comment
                  empty: []
                  nested: {foo: bar}
                  ---
                  """)
              .frontMatter();
      assertThat(front.list("tags")).containsExactly("java, web", "it's", "007", "true");
      assertThat(front.value("title")).hasValue("One: two");
      assertThat(front.values()).containsKey("empty").doesNotContainKey("nested");
      assertThatIllegalArgumentException().isThrownBy(() -> FrontMatter.parse("tags: [oops"));
      assertThatIllegalArgumentException().isThrownBy(() -> FrontMatter.parse("a: 1\na: 2"));
    }

    @Test
    @DisplayName("keeps blank lines inside a block scalar")
    void keepsBlankLines() {
      var front = MARKDOWN.parse("---\nsummary: |\n  One\n\n  Two\n---\n").frontMatter();

      assertThat(front.value("summary")).hasValue("One\n\nTwo\n");
    }

    @Test
    @DisplayName("may be blank, only a comment, or have keys and list items without a value")
    void readsEmptyValues() {
      assertThat(MARKDOWN.parse("---\n---\nBody").frontMatter().values()).isEmpty();
      assertThat(MARKDOWN.parse("---\n# later\n---\n").frontMatter().values()).isEmpty();

      var front = FrontMatter.parse("title:\ntags:\n  - java\n  -\n");

      assertThat(front.values()).containsOnlyKeys("title", "tags");
      assertThat(front.value("title")).isEmpty();
      assertThat(front.list("tags")).containsExactly("java");
    }

    @Test
    @DisplayName("without a closing separator is an error, not an empty page")
    void rejectsUnclosedFrontMatter() {
      var failure =
          assertThatExceptionOfType(MarkdownParseException.class)
              .isThrownBy(() -> MARKDOWN.parse("page.md", "---\n\nSome text"))
              .actual();

      assertThat(failure.diagnostic().message()).contains("no closing");
      assertThat(failure.diagnostic().location().source())
          .isEqualTo(SourceLocation.diagnostic("page.md", 1, 1));
    }

    @Test
    @DisplayName("is read after a byte order mark")
    void skipsByteOrderMark() {
      var page = MARKDOWN.parse("\uFEFF---\ntitle: Hello\n---\nBody");

      assertThat(page.frontMatter().value("title")).hasValue("Hello");
      assertThat(render(page.body()).select("main").text()).isEqualTo("Body");
    }

    @ParameterizedTest
    @ValueSource(strings = {"- a\n- b", "just text"})
    @DisplayName("must be a mapping")
    void rejectsOtherCollections(String yaml) {
      assertThatExceptionOfType(MarkdownParseException.class)
          .isThrownBy(() -> MARKDOWN.parse("---\n" + yaml + "\n---\n"))
          .withMessageContaining("YAML mapping");
    }
  }

  @Nested
  @DisplayName("headings")
  class Headings {

    @Test
    @DisplayName("get GitHub-style ids, deduplicated, and join the page outline")
    void outlinesHeadings() {
      var body = MARKDOWN.parse("# Hello *world*\n\n## Setup `mvn`\n\n## Hello world\n").body();
      var outline =
          Documents.late(context ->
              p(context.headings().stream()
                      .map(h -> h.level() + ":" + h.title())
                      .collect(Collectors.joining("|")))
                  .attr("class", "outline"));

      var dom = render(Elements.fragment(body, outline));

      assertThat(dom.select("main > h1, main > h2").eachAttr("id"))
          .containsExactly("hello-world", "setup-mvn", "hello-world-1");
      assertThat(first(dom, "h1").html()).isEqualTo("Hello <em>world</em>");
      assertThat(first(dom, ".outline").text())
          .isEqualTo("1:Hello world|2:Setup mvn|2:Hello world");
    }

    @Test
    @DisplayName("get an id of their own when a title looks like a numbered repeat")
    void keepsIdsDistinct() {
      var dom = render("# A\n\n# A\n\n# A-1\n\n# A\n");

      assertThat(dom.select("h1").eachAttr("id")).containsExactly("a", "a-1", "a-1-1", "a-2");
    }

    @Test
    @DisplayName("leave an inline note out of the id and the outline")
    void omitsInlineNotes() {
      var dom = render("# Title^[A long note.]\n\n[Up](#title)\n");

      assertThat(first(dom, "h1").id()).isEqualTo("title");
      assertThat(first(dom, "h1").text()).isEqualTo("Title[1]");
    }
  }

  @Nested
  @DisplayName("inline content")
  class Inlines {

    @Test
    @DisplayName("maps emphasis, code, strikethrough, breaks and autolinks to elements")
    void mapsInlines() {
      var dom = render("*a* **b** `c` ~~d~~ https://example.com\nnext\\\nbreak");

      var paragraph = first(dom, "main > p");
      assertThat(paragraph.select("em").text()).isEqualTo("a");
      assertThat(paragraph.select("strong").text()).isEqualTo("b");
      assertThat(paragraph.select("code").text()).isEqualTo("c");
      assertThat(paragraph.select("del").text()).isEqualTo("d");
      assertThat(paragraph.select("a").attr("href")).isEqualTo("https://example.com");
      assertThat(paragraph.select("br")).hasSize(1);
    }

    @Test
    @DisplayName("passes link and image URLs through the resolver")
    void resolvesUrls() {
      var source = URI.create("/docs/guide.md");
      var markdown =
          Markdown.of()
              .withUrlResolver(url -> {
                var target = source.resolve(url);
                return target.isAbsolute()
                    ? url
                    : target.toString().replaceFirst("\\.md(?=#|$)", "/");
              });

      var dom =
          render(
              markdown,
              "[Setup](setup.md#install \"Install\") [Top](../index.md) [Code](https://a.dev/b.md)"
                  + " ![Logo](logo.svg)");

      assertThat(dom.select("a").eachAttr("href"))
          .containsExactly("/docs/setup/#install", "/index/", "https://a.dev/b.md");
      assertThat(first(dom, "a").attr("title")).isEqualTo("Install");
      assertThat(first(dom, "img").attr("src")).isEqualTo("/docs/logo.svg");
    }

    @Test
    @DisplayName("sizes images from attributes, and otherwise marks dimensions unknown")
    void sizesImages() {
      var dom = render("![Chart](chart.png){width=640 height=480}\n\n![Photo](photo.jpg \"Sea\")");

      var images = dom.select("img");
      assertThat(images.get(0).attr("width")).isEqualTo("640");
      assertThat(images.get(0).attr("height")).isEqualTo("480");
      assertThat(images.get(0).attr("alt")).isEqualTo("Chart");
      assertThat(images.get(1).hasAttr("width")).isFalse();
      assertThat(images.get(1).attr("title")).isEqualTo("Sea");
    }

    @Test
    @DisplayName("keeps one image dimension on its own")
    void keepsOneDimension() {
      var image = first(render("![Chart](chart.png){Width=640}"), "img");

      assertThat(image.attr("width")).isEqualTo("640");
      assertThat(image.hasAttr("height")).isFalse();
    }

    @Test
    @DisplayName("an image without alternative text is decorative")
    void marksDecorativeImages() {
      var image = first(render("![](wave.png){width=64 height=8}"), "img");

      assertThat(image.attr("alt")).isEmpty();
      assertThat(image.attr("role")).isEqualTo("presentation");
    }

    @Test
    @DisplayName("reports images without a source or with a size that is not in pixels")
    void rejectsUnusableImages() {
      var body = MARKDOWN.parse("page.md", "![Logo]()\n\n![Chart](a.png){width=50%}").body();

      var failure =
          assertThatExceptionOfType(CompilationException.class)
              .isThrownBy(() -> render(body))
              .actual();

      assertThat(failure.diagnostics())
          .extracting(d -> d.rule(), d -> d.location().source())
          .containsExactly(
              tuple("markdown-image", SourceLocation.diagnostic("page.md", 1, 1)),
              tuple("markdown-image", SourceLocation.diagnostic("page.md", 3, 1)));
    }
  }

  @Nested
  @DisplayName("blocks")
  class Blocks {

    @Test
    @DisplayName("renders tight lists without paragraphs and keeps an ordered list's start")
    void rendersLists() {
      var dom = render("- one\n- two\n\n3. three\n4. four\n\n- loose\n\n- items\n");

      assertThat(dom.select("main > ul").first().select("li").eachText())
          .containsExactly("one", "two");
      assertThat(dom.select("main > ul").first().select("p")).isEmpty();
      assertThat(first(dom, "ol").attr("start")).isEqualTo("3");
      assertThat(dom.select("main > ul").get(1).select("li > p")).hasSize(2);
    }

    @Test
    @DisplayName("renders task list items as labelled, disabled checkboxes")
    void rendersTasks() {
      var dom = render("- [ ] todo\n- [x] done\n");

      var boxes = dom.select("li > input[type=checkbox]");
      assertThat(boxes).hasSize(2);
      assertThat(boxes.get(0).hasAttr("checked")).isFalse();
      assertThat(boxes.get(1).hasAttr("checked")).isTrue();
      assertThat(boxes.eachAttr("aria-label")).containsExactly("Not done", "Done");
      assertThat(boxes.get(0).hasAttr("disabled")).isTrue();
    }

    @Test
    @DisplayName("starts the first line of a task with its checkbox, in tight and loose lists")
    void placesTaskCheckboxes() {
      var tight = render("- [x] done\n");
      assertThat(first(tight, "li").html()).endsWith("> done");

      var loose = render("- [ ] todo\n\n  More.\n");
      assertThat(first(loose, "li > p:first-child").html()).startsWith("<input").endsWith("> todo");
      assertThat(loose.select("li > input")).isEmpty();
    }

    @Test
    @DisplayName("renders tables with header scope and column alignment")
    void rendersTables() {
      var dom = render("| Left | Center | Right |\n| :--- | :---: | ---: |\n| a | **b** | c |\n");

      assertThat(dom.select("thead th").eachText()).containsExactly("Left", "Center", "Right");
      assertThat(dom.select("thead th").eachAttr("scope")).containsOnly("col");
      assertThat(dom.select("tbody td").eachText()).containsExactly("a", "b", "c");
      assertThat(first(dom, "tbody td:nth-child(2) strong").text()).isEqualTo("b");
      var centerClass = first(dom, "thead th:nth-child(2)").className();
      assertThat(centerClass).isNotBlank();
      assertThat(first(dom, "tbody td:nth-child(2)").className()).isEqualTo(centerClass);
    }

    @Test
    @DisplayName("a table scrolls inside its own box when it is wider than the text")
    void tablesScroll() {
      var dom = render("| A |\n| --- |\n| a |\n");

      var box = first(dom, "main > div > table").parent();
      assertThat(box.className()).isNotBlank();
      assertThat(box.attr("tabindex")).isEqualTo("0");
    }

    @Test
    @DisplayName("an empty corner keeps its place and alignment without announcing a blank heading")
    void emptyTableHeader() {
      var dom = render("|   | `Client` | Server |\n| :--- | --- | --- |\n| Queue | A | B |\n");

      var corner = first(dom, "thead tr > td:first-child");
      assertThat(corner.hasAttr("scope")).isFalse();
      assertThat(corner.className()).isNotBlank().isEqualTo(first(dom, "tbody td").className());
      assertThat(dom.select("thead th[scope=col]").eachText()).containsExactly("Client", "Server");
    }

    @Test
    @DisplayName("renders blockquotes and thematic breaks")
    void rendersQuotesAndRules() {
      var dom = render("> quoted\n\n---\n");

      assertThat(first(dom, "main > blockquote > p").text()).isEqualTo("quoted");
      assertThat(dom.select("main > hr")).hasSize(1);
    }

    @Test
    @DisplayName("renders alerts as callouts, with custom titles")
    void rendersAlerts() {
      var dom = render("> [!WARNING] Careful\n> Body.\n\n> [!TIP]\n> Hint.\n");

      var callouts = dom.select("aside.callout");
      assertThat(callouts).hasSize(2);
      assertThat(callouts.get(0).hasClass("callout--warning")).isTrue();
      assertThat(callouts.get(0).select(".callout-title").text()).isEqualTo("Careful");
      assertThat(callouts.get(0).select(".callout-content p").text()).isEqualTo("Body.");
      assertThat(callouts.get(1).hasClass("callout--tip")).isTrue();
    }
  }

  @Nested
  @DisplayName("code")
  class CodeTest {

    @Test
    @DisplayName("renders fenced and indented code as code blocks with the language")
    void rendersCodeBlocks() {
      var dom = render("```java\nclass A {}\n```\n\n    plain\n");

      var blocks = dom.select(".code-block-wrapper");
      assertThat(blocks).hasSize(2);
      assertThat(blocks.get(0).select(".code-header").text()).isEqualTo("java");
      assertThat(blocks.get(0).select(".code-line").eachText()).containsExactly("class A {}");
      assertThat(blocks.get(1).select(".code-line").eachText()).containsExactly("plain");
    }

    @Test
    @DisplayName("hands fences of a registered language to its renderer")
    void rendersRegisteredFences() {
      var markdown =
          Markdown.of()
              .withFence(
                  "Mermaid",
                  fence ->
                      Documents.rawHtml(
                          "<pre class=\"mermaid\" data-info=\""
                              + fence.info()
                              + "\">"
                              + fence.code()
                              + "</pre>"));

      var dom = render(markdown, "```mermaid theme=dark\ngraph TD\n```\n");

      assertThat(first(dom, "pre.mermaid").text()).isEqualTo("graph TD");
      assertThat(first(dom, "pre.mermaid").attr("data-info")).isEqualTo("mermaid theme=dark");
      assertThat(dom.select(".code-block-wrapper")).isEmpty();
    }

    @Test
    @DisplayName("hands every other code block to the code renderer, with an indented one unnamed")
    void rendersCodeWithRenderer() {
      var markdown =
          Markdown.of()
              .withCode(code ->
                  Documents.rawHtml("<pre>" + code.language() + ":" + code.code() + "</pre>"))
              .withFence("mermaid", fence -> Documents.rawHtml("<figure></figure>"));

      var dom =
          render(markdown, "```java\nint a;\n```\n\n    plain\n\n```mermaid\ngraph TD\n```\n");

      assertThat(dom.select("pre").eachText()).containsExactly("java:int a;", ":plain");
      assertThat(dom.select("figure")).hasSize(1);
    }

    @Test
    @DisplayName("tells a renderer the line on which the code starts, after front matter too")
    void locatesCode() {
      var lines = new ArrayList<String>();
      var markdown =
          Markdown.of()
              .withCode(code -> {
                lines.add(code.code() + " at " + code.line());
                return Elements.fragment();
              });

      markdown.parse(
          "page.md",
          "---\ntitle: A\n---\n\n```\nfence\n```\n\n    indented\n\n- item\n\n  ```\n  nested\n  ```\n");

      assertThat(lines).containsExactly("fence at 6", "indented at 9", "nested at 14");
    }

    @Test
    @DisplayName("rejects a blank fence language")
    void rejectsBlankFenceLanguage() {
      assertThatIllegalArgumentException()
          .isThrownBy(() -> Markdown.of().withFence(" ", fence -> Elements.fragment()));
    }
  }

  @Nested
  @DisplayName("footnotes")
  class Footnotes {

    @Test
    @DisplayName("number references and list each note once")
    void rendersFootnotes() {
      var dom = render("One[^a], two^[inline note], again[^a].\n\n[^a]: The note.\n");

      assertThat(dom.select("main a[role=doc-noteref]").eachText())
          .containsExactly("[1]", "[2]", "[1]");
      assertThat(dom.select("[role=doc-footnote]")).isEmpty();
      assertThat(dom.select("section[role=doc-endnotes] > ol > li").eachText())
          .containsExactly("The note. ↩ ↩", "inline note ↩");
      assertThat(dom.select("section[role=doc-endnotes] > ol > li p")).isEmpty();
    }

    @Test
    @DisplayName("keep the blocks and raw HTML of a longer note, and resolve its URLs once")
    void keepsNoteMarkup() {
      var urls = new ArrayList<String>();
      var markdown =
          MARKDOWN.withUrlResolver(url -> {
            urls.add(url);
            return url;
          });

      var dom = render(markdown, "One[^a].\n\n[^a]: Press <kbd>K</kbd> [now](/x).\n\n    More.\n");

      assertThat(dom.select("section[role=doc-endnotes] > ol > li > p")).hasSize(2);
      assertThat(first(dom, "section[role=doc-endnotes] > ol > li kbd").text()).isEqualTo("K");
      assertThat(urls).containsExactly("/x");
    }

    @Test
    @DisplayName("may refer to each other, and are defined at any depth")
    void linksNotesToEachOther() {
      var dom = render("> See[^a].\n>\n> [^a]: First[^b].\n\n[^b]: Second[^a].\n");

      assertThat(dom.select("section[role=doc-endnotes] > ol > li")).hasSize(2);
      assertThat(dom.select("section[role=doc-endnotes] > ol > li a[role=doc-noteref]").eachText())
          .containsExactly("[2]", "[1]");
      for (var reference : dom.select("a[role=doc-noteref]")) {
        assertThat(dom.getElementById(reference.attr("href").substring(1))).isNotNull();
      }
    }

    @Test
    @DisplayName("of two bodies on one page do not clash")
    void combinesBodies() {
      var dom =
          render(
              Elements.fragment(
                  MARKDOWN.parse("One[^1].\n\n[^1]: First.").body(),
                  MARKDOWN.parse("Two[^1].\n\n[^1]: Second.").body()));

      assertThat(dom.select("section[role=doc-endnotes] > ol > li").eachText())
          .containsExactly("First. ↩", "Second. ↩");
    }

    @Test
    @DisplayName("keep an undefined reference as text")
    void keepsUndefinedReferences() {
      assertThat(first(render("See [^missing]."), "main > p").text()).isEqualTo("See [^missing].");
    }
  }

  @Nested
  @DisplayName("raw HTML")
  class RawHtml {

    @Test
    @DisplayName("passes HTML blocks and inline tags through as written")
    void passesHtmlThrough() {
      var dom =
          render(
              """
              <table class="matrix"><tr><td colspan="2">wide</td></tr></table>

              Press <kbd>Ctrl</kbd> and <span class="hint">*go*</span>.
              """);

      assertThat(first(dom, "table.matrix td").attr("colspan")).isEqualTo("2");
      assertThat(first(dom, "main > p kbd").text()).isEqualTo("Ctrl");
      assertThat(first(dom, "main > p span.hint em").text()).isEqualTo("go");
    }

    @Test
    @DisplayName("links to its anchors, and reports its broken links at their position")
    void checksLinksInHtml() {
      var dom = render("See [the setup](#setup).\n\n<a name=\"setup\"></a>\n\nInstall it.");
      assertThat(first(dom, "main > p a").attr("href")).isEqualTo("#setup");

      var body =
          MARKDOWN
              .parse("guide.md", "Intro.\n\n<p align=\"center\"><img src=\"/gone.png\"></p>")
              .body();
      var site = SiteDefinition.of(SiteRoute.of("/", "Home", inMain(body)));
      var failure =
          assertThatExceptionOfType(CompilationException.class)
              .isThrownBy(() -> Compiler.forSite().compile(site))
              .actual();
      assertThat(failure.diagnostics())
          .extracting(d -> d.rule(), d -> d.location().tag(), d -> d.location().source())
          .containsExactly(
              tuple("missing-route-or-asset", "img", SourceLocation.diagnostic("guide.md", 3, 1)));
    }

    @Test
    @DisplayName("places raw HTML, footnotes and rendered fences inside headings and alerts")
    void placesDocumentContentInComponents() {
      var markdown = MARKDOWN.withFence("raw", fence -> Documents.rawHtml(fence.code()));

      var dom =
          render(
              markdown,
              """
              # API <small>beta</small>[^a]

              > [!note]
              > Press <kbd>K</kbd>[^a].
              >
              > ```raw
              > <hr class="rendered">
              > ```

              [^a]: The note.
              """);

      assertThat(first(dom, "h1 > small").text()).isEqualTo("beta");
      assertThat(first(dom, "h1").id()).isEqualTo("api-beta");
      assertThat(first(dom, "aside.callout kbd").text()).isEqualTo("K");
      assertThat(dom.select("aside.callout hr.rendered")).hasSize(1);
      assertThat(dom.select("h1 a[role=doc-noteref], aside.callout a[role=doc-noteref]"))
          .hasSize(2);
    }
  }

  @Nested
  @DisplayName("typography options")
  class TypographyTest {

    @Test
    @DisplayName("permalinks link every heading but the title to itself")
    void addsHeadingPermalinks() {
      var dom = render(MARKDOWN.withHeadingPermalinks(), "# Title\n\n## Install\n\n### Run it\n");

      assertThat(dom.select("h1 a")).isEmpty();
      assertThat(first(dom, "h2 a").attr("href")).isEqualTo("#install");
      assertThat(first(dom, "h2 a").attr("aria-label")).isEqualTo("Link to Install");
      assertThat(first(dom, "h3 a").attr("href")).isEqualTo("#run-it");
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        quoteCharacter = '`',
        value = {
          "*\"em\"* | “em”",
          "(\"x\") [\"y\"] | (“x”) [“y”]",
          "one\\\\ \"two\" | one\\ “two”",
          "5'10\" | 5’10”",
          ".... | ….",
        })
    @DisplayName("quotes face the words they enclose")
    void facesQuotes(String source, String expected) {
      assertThat(render(MARKDOWN.withSmartPunctuation(), source).select("main > p").text())
          .isEqualTo(expected);
    }

    @Test
    @DisplayName("the texts added to a document can be in its language")
    void translatesAddedTexts() {
      var markdown =
          MARKDOWN
              .withHeadingPermalinks(title -> "Link para " + title)
              .withTaskLabels("Feito", "A fazer")
              .withAlertTitles(kind -> kind == Callout.Kind.NOTE ? "Nota" : "Atenção");
      var dom =
          render(
              markdown,
              "## Início\n\n- [x] Um\n- [ ] Dois\n\n> [!NOTE]\n> Um\n\n> [!TIP] Dica\n> Dois");

      assertThat(first(dom, "h2 a").attr("aria-label")).isEqualTo("Link para Início");
      assertThat(dom.select("input").eachAttr("aria-label")).containsExactly("Feito", "A fazer");
      assertThat(dom.select(".callout-title").eachText()).containsExactly("Nota", "Dica");
    }

    @Test
    @DisplayName("a prefix lets texts with the same headings share a page, with their own links")
    void prefixesHeadingIds() {
      var source = "## Início\n\nVer [início](#in%C3%ADcio) ou [o índice](#index).\n\n## Início";
      var dom =
          render(
              Elements.fragment(
                  Elements.div().id(ElementRef.page("index")).text("Índice"),
                  MARKDOWN.withHeadingIdPrefix("java-").parse(source).body(),
                  MARKDOWN.withHeadingIdPrefix("kotlin-").parse(source).body()));

      assertThat(dom.select("h2").eachAttr("id"))
          .containsExactly("java-início", "java-início-1", "kotlin-início", "kotlin-início-1");
      assertThat(dom.select("main > p a").eachAttr("href"))
          .containsExactly("#java-in%C3%ADcio", "#index", "#kotlin-in%C3%ADcio", "#index");
    }

    @Test
    @DisplayName("smart punctuation curls quotes and joins dashes and dots outside code")
    void convertsPunctuation() {
      var dom =
          render(
              MARKDOWN.withSmartPunctuation(),
              """
              "Hi," she said -- it's 1990--1995... and *that*'s all --- `"raw" -- ...`

              ('quoted' text)
              """);

      var paragraphs = dom.select("main > p");
      assertThat(paragraphs.get(0).text())
          .isEqualTo(
              "\u201cHi,\u201d she said \u2013 it\u2019s 1990\u20131995\u2026 and"
                  + " that\u2019s all \u2014 \"raw\" -- ...");
      assertThat(paragraphs.get(1).text()).isEqualTo("(\u2018quoted\u2019 text)");
    }

    @Test
    @DisplayName("smart quotes open and close around inline markup, dashes and other quotes")
    void curlsQuotesAroundMarkup() {
      var dom =
          render(
              MARKDOWN.withSmartPunctuation(),
              """
              "*word*" "`c`" "[l](https://e.com/)" "'in' out" said---"yes" *don*'t

              <b>"hi"</b> a<br>"next" &nbsp;"x" "a
              b"
              """);

      var paragraphs = dom.select("main > p");
      assertThat(paragraphs.get(0).text())
          .isEqualTo(
              "\u201cword\u201d \u201cc\u201d \u201cl\u201d \u201c\u2018in\u2019 out\u201d"
                  + " said\u2014\u201cyes\u201d don\u2019t");
      assertThat(paragraphs.get(1).text().replace('\u00a0', ' '))
          .isEqualTo("\u201chi\u201d a \u201cnext\u201d \u201cx\u201d \u201ca b\u201d");
    }

    @Test
    @DisplayName("smart punctuation leaves bare URLs and raw code elements as written")
    void keepsUrlsAndRawCode() {
      var dom =
          render(
              MARKDOWN.withSmartPunctuation(),
              "https://example.com/a--b www.example.com/c--d <kbd>--port \"x\"</kbd> a--b");

      assertThat(first(dom, "main > p").text())
          .isEqualTo("https://example.com/a--b www.example.com/c--d --port \"x\" a\u2013b");
    }

    @Test
    @DisplayName("smart headings keep ids from the plain text")
    void keepsPlainHeadingIds() {
      var dom = render(MARKDOWN.withSmartPunctuation(), "## Don't panic\n");

      assertThat(first(dom, "h2").text()).isEqualTo("Don\u2019t panic");
      assertThat(first(dom, "h2").id()).isEqualTo("dont-panic");
    }

    @Test
    @DisplayName("smart heading labels keep code spans as written")
    void keepsCodeInHeadingLabels() {
      var markdown = MARKDOWN.withSmartPunctuation().withHeadingPermalinks();

      var dom = render(markdown, "## Don't run `--all`\n");

      assertThat(first(dom, "h2 a").attr("aria-label")).isEqualTo("Link to Don\u2019t run --all");
    }
  }
}
