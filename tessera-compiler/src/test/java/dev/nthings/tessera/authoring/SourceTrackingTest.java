package dev.nthings.tessera.authoring;

import static dev.nthings.tessera.core.Elements.button;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.document.Documents.rawHtml;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.catchThrowableOfType;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.Inspector;
import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.components.Section;
import dev.nthings.tessera.core.Component;
import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.TransitionKey;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.components.DocLayout;
import dev.nthings.tessera.document.components.DocumentSection;
import dev.nthings.tessera.document.components.Footnote;
import dev.nthings.tessera.image.ImageVariants;
import dev.nthings.tessera.inspect.PageTree;
import dev.nthings.tessera.inspect.SourceTracking;
import dev.nthings.tessera.page.CompilationException;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import dev.nthings.tessera.support.RenderedPage;
import dev.nthings.tessera.visualization.LinearScale;
import dev.nthings.tessera.visualization.SeriesPlot;
import dev.nthings.tessera.visualization.TimeSeries;
import dev.nthings.tessera.visualization.TimeWindow;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/// Source tracking as an application sees it: from outside the library's packages.
@DisplayName("Source tracking")
class SourceTrackingTest {

  private static final String THIS_FILE = "SourceTrackingTest.java";

  private static int here() {
    return new Throwable().getStackTrace()[1].getLineNumber();
  }

  private static String sourceAt(int line) {
    return THIS_FILE + ":" + line;
  }

  static final class Panel implements Component {
    private final String text;
    private int elementLine;

    Panel(String text) {
      this.text = text;
    }

    @Override
    public Element expand(ViewContext context) {
      elementLine = here() + 1;
      return div().child(p().text(text));
    }
  }

  @Test
  void aGeneratedImagePointsToTheLineThatPlacedIt() throws IOException {
    var file = new ByteArrayOutputStream();
    ImageIO.write(new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "png", file);
    var variants = ImageVariants.of(Asset.of("/dot.png", file.toByteArray()), "8px", 8);
    var line = new int[1];
    var tree =
        SourceTracking.run(
            true,
            () -> {
              line[0] = here() + 1;
              var photo = variants.image("A dot");
              return Inspector.of(Compiler.forPage()).tree(PageDocument.of("Photo", main(photo)));
            });
    var body = (PageTree.Tag) tree.body().getFirst();
    var image = (PageTree.Tag) body.children().getFirst();
    assertThat(image.source()).hasToString(sourceAt(line[0]));
  }

  @Test
  void bothEndsOfAConflictHavePageAndSourceContext() {
    var document =
        SourceTracking.run(
            true,
            () -> {
              var first =
                  div().id(ElementRef.page("title")).transitionKey(TransitionKey.of("hero", "a"));
              var second =
                  p("Two")
                      .id(ElementRef.page("title"))
                      .transitionKey(TransitionKey.of("hero", "b"));
              var third = p("Three").id(ElementRef.page("title"));
              return PageDocument.of("Guide", main(first, second, third));
            });
    var site = SiteDefinition.of(SiteRoute.of("/guide", document));
    var failure =
        catchThrowableOfType(CompilationException.class, () -> Compiler.forSite().compile(site));
    assertThat(failure.diagnostics())
        .extracting(Diagnostic::rule)
        .containsExactlyInAnyOrder("duplicate-id", "duplicate-transition-key", "duplicate-id");
    var original = failure.diagnostics().getFirst().firstOccurrence();
    assertThat(failure.diagnostics())
        .allSatisfy(issue -> {
          var first = Objects.requireNonNull(issue.firstOccurrence());
          assertThat(first).isEqualTo(original);
          assertThat(first.tag()).isEqualTo("div");
          assertThat(first.route()).isEqualTo("/guide");
          assertThat(first.page()).isEqualTo("Guide");
          assertThat(first.domId()).isEqualTo("title");
          assertThat(issue.location().tag()).isEqualTo("p");
          assertThat(first.source()).isNotNull().isNotEqualTo(issue.location().source());
          assertThat(issue.format())
              .containsSubsequence(issue.location().describe(), first.describe(), issue.fix());
        });
  }

  @Test
  void reportsBothKeyedSiblingsAndBothBindingsOfAReference() {
    var ref = ElementRef.page("shared");
    var document =
        SourceTracking.run(
            true,
            () ->
                PageDocument.of(
                    "Test", main(div().key("a"), p("B").key("a"), div().id(ref), p("C").id(ref))));
    var failure =
        catchThrowableOfType(
            CompilationException.class, () -> Compiler.forPage().compile(document));
    assertThat(failure.diagnostics())
        .extracting(Diagnostic::rule)
        .containsExactlyInAnyOrder("duplicate-key", "duplicate-reference-binding");
    assertThat(failure.diagnostics())
        .allSatisfy(issue -> {
          assertThat(Objects.requireNonNull(issue.firstOccurrence()).tag()).isEqualTo("div");
          assertThat(issue.location().tag()).isEqualTo("p");
        });
  }

  @Test
  void duplicateRoutesPointToBothPageTitles() {
    var site =
        SiteDefinition.of(
            SiteRoute.of("/guide", PageDocument.of("First", main())),
            SiteRoute.of("/guide/", PageDocument.of("Second", main())));
    var failure =
        catchThrowableOfType(CompilationException.class, () -> Compiler.forSite().compile(site));
    var issue = failure.diagnostics().getFirst();
    assertThat(issue.rule()).isEqualTo("duplicate-route");
    assertThat(issue.location().page()).isEqualTo("Second");
    assertThat(Objects.requireNonNull(issue.firstOccurrence()).page()).isEqualTo("First");
  }

  @Test
  @DisplayName("records and emits no source by default")
  void recordsNothingByDefault() {
    var page = RenderedPage.renderMain(div());
    var failure =
        catchThrowableOfType(
            CompilationException.class,
            () -> Compiler.forPage().compile(PageDocument.of("Bad", main(button()))));

    assertThat(page.html()).doesNotContain(THIS_FILE);
    assertThat(failure.diagnostics().getFirst().location().source()).isNull();
  }

  @Test
  void aCapturedDocumentKeepsApplicationDataAndOnlyExportsLocationsOnRequest() {
    var page =
        SourceTracking.run(
            true,
            () ->
                PageDocument.of(
                    "Gallery", main(div("Photo").attr("data-src", "/assets/orders.webp"))));
    var compiler = Compiler.forPage();
    var preview = RenderedPage.of(compiler.withSources(true).compile(page));
    var release = RenderedPage.of(compiler.compile(page));
    assertThat(preview.element("div")).hasAttribute("data-src", "/assets/orders.webp");
    assertThat(preview.html()).contains(THIS_FILE);
    assertThat(release.element("div")).hasAttribute("data-src", "/assets/orders.webp");
    assertThat(release.html()).doesNotContain(THIS_FILE);
  }

  private static Stream<PageTree.Tag> tags(PageTree.Node node) {
    return node instanceof PageTree.Tag tag
        ? Stream.concat(Stream.of(tag), tag.children().stream().flatMap(SourceTrackingTest::tags))
        : Stream.empty();
  }

  @Test
  void cardsCopiedFromTheSamePresetKeepTheirLastApplicationPlacement() {
    SourceTracking.run(
        true,
        () -> {
          var template = div();
          var highlighted = template.copy().textColor(CssColor.currentColor());
          var first = highlighted.copy().text("Orders");
          var second = highlighted.copy().text("Revenue");
          var tree =
              Inspector.of(Compiler.forPage())
                  .tree(
                      PageDocument.of(
                          "Cards",
                          DocumentElement.of(main())
                              .child(DocumentElement.of(first))
                              .child(DocumentElement.of(second))));
          var cards =
              tree.body().stream()
                  .flatMap(SourceTrackingTest::tags)
                  .filter(tag -> tag.tag().equals("div"))
                  .map(tag ->
                      Objects.requireNonNull(Objects.requireNonNull(tag.source()).provenance()))
                  .toList();
          assertThat(cards).hasSize(2);
          assertThat(cards.getFirst().application()).isEqualTo(cards.getLast().application());
          assertThat(cards.getFirst().placement().line())
              .isLessThan(cards.getLast().placement().line());
          return tree;
        });
  }

  @Test
  void reusedChartsKeepTheirDefinitionAndEachPlacement() {
    SourceTracking.run(
        true,
        () -> {
          var series = new TimeSeries<Integer>(new TimeWindow(0, 10), List.of()).regular(1);
          var scale = new LinearScale(0, 10);
          var plot = new SeriesPlot<>(series, scale, 300, 90);
          int dimensions = here() - 1;
          var other = new SeriesPlot<>(series, scale, 300, 90);
          var grid = CssColor.currentColor();
          var traffic = plot.chart("Traffic", grid, List.of(), List.of());
          int definition = here() - 1;
          var first = traffic.layout();
          int top = here() - 1;
          var second = traffic.layout();
          int bottom = here() - 1;
          var chart = other.chart("Latency", grid, List.of(), List.of());
          var tree =
              Inspector.of(Compiler.forPage())
                  .tree(PageDocument.of("Dashboard", main(first, chart.layout(), second)));
          var origins =
              tree.body().stream()
                  .flatMap(SourceTrackingTest::tags)
                  .filter(tag -> tag.tag().equals("svg"))
                  .map(tag ->
                      Objects.requireNonNull(Objects.requireNonNull(tag.source()).provenance()))
                  .toList();
          assertThat(origins).hasSize(3);
          var copies = List.of(origins.getFirst(), origins.getLast());
          assertThat(copies)
              .extracting(provenance -> provenance.placement().line())
              .containsExactly(top, bottom);
          assertThat(copies)
              .allSatisfy(provenance -> {
                assertThat(provenance.application().line()).isEqualTo(definition);
                assertThat(provenance.dimensions().line()).isEqualTo(dimensions);
                assertThat(provenance.renderer().file()).isEqualTo("PlotFrame.java");
              });
          assertThat(origins.get(1).dimensions()).isNotEqualTo(origins.getFirst().dimensions());
          return tree;
        });
  }

  @Test
  void libraryComponentKeepsPlacement() {
    var tree =
        SourceTracking.run(
            true,
            () ->
                Inspector.of(Compiler.forPage())
                    .tree(PageDocument.of("Edit", main(Button.of("Save")))));
    var source =
        tree.body().stream()
            .flatMap(SourceTrackingTest::tags)
            .filter(tag -> tag.tag().equals("button"))
            .findFirst()
            .orElseThrow()
            .source();
    assertThat(Objects.requireNonNull(source).file()).isEqualTo(THIS_FILE);
  }

  @Test
  @DisplayName("content placed in a document component points to the line that placed it")
  void documentComponentsKeepThePlacementOfTheirContent() {
    SourceTracking.run(
        true,
        () -> {
          var layout = DocLayout.of(Section.of("in-layout", "Layout"));
          int inLayout = here() - 1;
          var nested = Section.of("in-section", "Section");
          var section = DocumentSection.of(Section.of("notes", "Notes"), nested);
          int inSection = here() - 1;
          var note = Footnote.of(Section.of("in-note", "Note"));
          int inNote = here() - 1;
          var tree =
              Inspector.of(Compiler.forPage())
                  .tree(
                      PageDocument.of(
                          "Guide",
                          DocumentElement.of(main()).children(layout, section, note.reference())));
          assertThat(
                  tree.body().stream()
                      .flatMap(SourceTrackingTest::tags)
                      .filter(tag -> tag.attributes().getOrDefault("id", "").startsWith("in-"))
                      .map(tag -> Objects.requireNonNull(tag.source()))
                      .map(source -> source.file() + ":" + source.line()))
              .containsExactly(sourceAt(inLayout), sourceAt(inSection), sourceAt(inNote));
          return tree;
        });
  }

  @Test
  @DisplayName("site pages rendered on worker threads keep their sources; head content has none")
  void tracksSiteWorkerThreads() {
    var first = new Panel("a");
    var second = new Panel("b");
    var compiled =
        SourceTracking.run(
            true,
            () ->
                Compiler.forSite()
                    .withSources(true)
                    .compile(
                        SiteDefinition.of(
                            SiteRoute.of("/", PageDocument.of("Home", main(first))),
                            SiteRoute.of("/b", PageDocument.of("B", main(second))))));

    var home = RenderedPage.of(compiled, "/");
    var other = RenderedPage.of(compiled, "/b");
    assertThat(home.element("p").outerHtml()).contains(sourceAt(first.elementLine));
    assertThat(other.element("p").outerHtml()).contains(sourceAt(second.elementLine));
    assertThat(home.element("head").outerHtml()).doesNotContain(THIS_FILE);
  }

  @Test
  @DisplayName("the page tree lists elements with their components, call sites and raw HTML")
  void explainsThePageTree() {
    var panel = new Panel("hi");
    var svg = "<svg viewBox=\"0 0 10 10\"><circle cx=\"5\" cy=\"5\" r=\"4\"/></svg>";
    var tree =
        SourceTracking.run(
            true,
            () ->
                Inspector.of(Compiler.forPage())
                    .tree(
                        PageDocument.of(
                            "Tree", DocumentElement.of(main()).child(panel).child(rawHtml(svg)))));

    var body = (PageTree.Tag) tree.body().getFirst();
    assertThat(body.tag()).isEqualTo("main");
    assertThat(body.children()).hasSize(2);
    var paragraph = ((PageTree.Tag) body.children().getFirst()).children().getFirst();
    assertThat(paragraph)
        .isInstanceOfSatisfying(
            PageTree.Tag.class,
            tag -> {
              assertThat(tag.tag()).isEqualTo("p");
              assertThat(tag.componentPath()).containsExactly("Panel");
              assertThat(tag.source()).hasToString(sourceAt(panel.elementLine));
              assertThat(tag.children()).containsExactly(new PageTree.Text("hi"));
            });
    assertThat(body.children().get(1)).isEqualTo(new PageTree.Raw(svg.length()));
  }
}
