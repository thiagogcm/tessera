package dev.nthings.tessera.document.components;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.RenderedPage.renderDocumentMain;

import dev.nthings.tessera.components.Heading;
import dev.nthings.tessera.components.Section;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.OutlineHeading;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.support.CssBlocks;
import dev.nthings.tessera.support.Diagnostics;
import dev.nthings.tessera.support.RenderedPage;
import java.util.ArrayList;
import java.util.List;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("TableOfContents")
class TableOfContentsTest {

  private static DocumentContent outlined(int level, String title) {
    return outlined(new OutlineHeading(ElementRef.page("h" + level), title, level));
  }

  private static DocumentContent outlined(OutlineHeading heading) {
    var ref = heading.target();
    return Heading.of(heading.level(), heading.title()).id(ref).outline(ref);
  }

  /// Each outline link as `level text -> destination text`.
  private static List<String> outline(RenderedPage page, Element nav) {
    return nav.select("a").stream()
        .map(link ->
            link.attr("data-level")
                + " "
                + link.text()
                + " -> "
                + page.elementById(link.attr("href").substring(1)).text())
        .toList();
  }

  @Test
  @DisplayName("explicit headings link to their targets with their levels")
  void linksItemsWithLevels() {
    var intro = ElementRef.page("intro");
    var sub = ElementRef.scoped("sub");
    var toc =
        TableOfContents.of("On This Page")
            .headings(
                List.of(
                    new OutlineHeading(intro, "Introduction", 2),
                    new OutlineHeading(sub, "Details", 3)));

    var page =
        renderDocumentMain(
            div().id(intro).text("Intro body"), div().id(sub).text("Detail body"), toc);

    assertThat(outline(page, page.element("nav[aria-label=On This Page]")))
        .containsExactly("2 Introduction -> Intro body", "3 Details -> Detail body");
  }

  @Test
  @DisplayName("the list animates between no height and its own height")
  void animatesTheDisclosure() {
    var page = renderDocumentMain(Section.of("intro", "Intro"), TableOfContents.of("Contents"));
    var motion =
        CssBlocks.block(
            page.scopeBody(page.element("nav")), "@media (prefers-reduced-motion: no-preference){");

    assertThat(CssBlocks.block(motion, ":scope details::details-content{"))
        .contains("block-size:0", "overflow:clip", "transition-property:block-size");
    assertThat(CssBlocks.block(motion, ":scope details:open::details-content{"))
        .contains("block-size:auto");
  }

  @Test
  void fixedAndAutomaticOutlinesCanShareATitleWithDistinctLandmarkNames() {
    var heading = new OutlineHeading(ElementRef.page("intro"), "Introduction", 2);
    var page =
        renderDocumentMain(
            TableOfContents.of("On this page").label("On this page, compact").initiallyCollapsed(),
            outlined(heading),
            TableOfContents.of("On this page")
                .headings(List.of(heading))
                .label("On this page, sidebar"));

    for (var label : List.of("On this page, compact", "On this page, sidebar")) {
      var nav = page.element("nav[aria-label='" + label + "']");
      assertThat(nav.select("summary").text()).isEqualTo("On this page");
      assertThat(outline(page, nav)).containsExactly("2 Introduction -> Introduction");
    }
  }

  @Test
  @DisplayName("a heading whose target is never bound is reported on its link")
  void rejectsUnboundTargets() {
    var brokenToc =
        TableOfContents.of("Contents")
            .headings(
                List.of(new OutlineHeading(ElementRef.page("missing-section"), "Missing", 2)));

    assertThat(Diagnostics.of(() -> renderDocumentMain(brokenToc)))
        .singleElement()
        .satisfies(found -> {
          assertThat(found.rule()).isEqualTo("unbound-reference");
          assertThat(found.tag()).isEqualTo("a");
          assertThat(found.components()).contains("TableOfContents");
        });
  }

  @Test
  @DisplayName("without explicit headings, it lists the sections placed after it")
  void listsFollowingSections() {
    var page =
        renderDocumentMain(
            TableOfContents.of("On this page"),
            Section.of("intro", "Introduction").child(p().text("a")),
            Section.of("usage", "Usage").level(3).child(p().text("b")));

    assertThat(outline(page, page.element("nav[aria-label=On this page]")))
        .containsExactly("2 Introduction -> Introduction a", "3 Usage -> Usage b");
  }

  @Test
  @DisplayName("a compact outline starts closed and still links to later headings")
  void compactOutline() {
    var page =
        renderDocumentMain(
            TableOfContents.of("Compact")
                .initiallyCollapsed()
                .scopeStyles(
                    scope -> scope.part(TableOfContents.LINK, s -> s.fontSize(CssLength.px(15)))),
            TableOfContents.of("Expanded"),
            outlined(2, "Install"));

    var compact = page.element("nav[aria-label=Compact]");
    assertThat(compact.select("details")).hasSize(1);
    assertThat(compact.select("details[open]")).isEmpty();
    assertThat(outline(page, compact)).containsExactly("2 Install -> Install");
    assertThat(page.elements("nav[aria-label=Expanded] details[open]")).hasSize(1);
    assertThat(page.scopeBody(compact)).contains("font-size:15px");
    assertThat(page.scopeBody(page.element("nav[aria-label=Expanded]"))).doesNotContain("15px");
  }

  @Test
  @DisplayName("a doc layout lists its sections in a named rail")
  void listsSectionsInRail() {
    var layout =
        DocLayout.of(
                Section.of("getting-started", "Getting Started").child(p().text("a")),
                Section.of("telemetry", "Telemetry").level(3).child(p().text("b")))
            .tableOfContents(
                TableOfContents.of("Table of Contents")
                    .scopeStyles(s -> s.part(TableOfContents.SUMMARY, row -> row.fontWeight(800))));

    var page = renderDocumentMain(layout);

    assertThat(page.scopeBody(page.element("summary"))).contains("font-weight:800");
    assertThat(outline(page, page.element("nav[aria-label=Table of Contents]")))
        .containsExactly("2 Getting Started -> Getting Started a", "3 Telemetry -> Telemetry b");
  }

  @Test
  void explicitOutlineRefinesTheBuiltInPartsInRegistrationOrder() {
    var heading = new OutlineHeading(ElementRef.page("detail"), "Detail", 3);
    var toc =
        TableOfContents.of("Contents")
            .headings(List.of(heading))
            .scopeStyles(s -> s.part(TableOfContents.SUMMARY, row -> row.fontWeight(500)))
            .scopeStyles(s ->
                s.part(TableOfContents.SUMMARY, row -> row.fontWeight(800))
                    .part(TableOfContents.DISCLOSURE, box -> box.ps(CssLength.px(7)))
                    .part(TableOfContents.CHEVRON, icon -> icon.opacity(0.5))
                    .part(TableOfContents.OPEN_CHEVRON, icon -> icon.opacity(1))
                    .part(TableOfContents.LIST, list -> list.gap(CssLength.px(11)))
                    .part(TableOfContents.linkAtLevel(3), link -> link.ps(CssLength.px(17)))
                    .part(TableOfContents.CURRENT, link -> link.underline()));

    var page = renderDocumentMain(toc, outlined(heading));
    var scope = page.scopeBody(page.element("nav"));
    assertThat(CssBlocks.block(scope, ":scope .toc-summary{"))
        .contains("font-weight:800")
        .doesNotContain("font-weight:500");
    assertThat(CssBlocks.block(scope, ":scope .toc-collapsible-wrapper{"))
        .contains("padding-inline-start:7px", "scroll-target-group:auto");
    assertThat(CssBlocks.block(scope, ":scope .toc-chevron{")).contains("opacity:0.5");
    assertThat(CssBlocks.block(scope, ":scope details:open .toc-chevron{")).contains("opacity:1");
    assertThat(CssBlocks.block(scope, ":scope ol{")).contains("gap:11px");
    assertThat(CssBlocks.block(scope, ":scope a[data-level=\"3\"]{"))
        .contains("padding-inline-start:17px");
    assertThat(CssBlocks.block(scope, ":scope a:target-current{")).contains("underline");
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 7})
  void rejectsInvalidLinkLevels(int level) {
    assertThatIllegalArgumentException().isThrownBy(() -> TableOfContents.linkAtLevel(level));
  }

  @Test
  @DisplayName("levels 3 through 6 receive progressive indentation styles")
  void indentsHeadingLevelsThreeThroughSix() {
    var page =
        renderDocumentMain(
            TableOfContents.of("Deep Outline"),
            outlined(2, "Level 2"),
            outlined(3, "Level 3"),
            outlined(4, "Level 4"),
            outlined(5, "Level 5"),
            outlined(6, "Level 6"));

    assertThat(outline(page, page.element("nav[aria-label=Deep Outline]")))
        .containsExactly(
            "2 Level 2 -> Level 2",
            "3 Level 3 -> Level 3",
            "4 Level 4 -> Level 4",
            "5 Level 5 -> Level 5",
            "6 Level 6 -> Level 6");
    var css = page.css();
    for (var level = 3; level <= 6; level++) {
      assertThat(CssBlocks.block(css, ":scope a[data-level=\"" + level + "\"]{"))
          .contains(
              "padding-inline-start:var(--space-" + (2 * level) + ")",
              "font-size:var(--font-size-xs)");
    }
  }

  @Test
  @DisplayName("levels filters both late-collected and explicit headings to the inclusive range")
  void filtersHeadingsByLevelRange() {
    var titles = List.of("Title", "Chapter", "Section", "Subsection", "Detail", "Fine");
    var explicit = new ArrayList<OutlineHeading>();
    for (var level = 1; level <= 6; level++) {
      explicit.add(new OutlineHeading(ElementRef.page("h" + level), titles.get(level - 1), level));
    }
    var content = new ArrayList<DocumentContent>();
    content.add(TableOfContents.of("Auto Filtered").levels(2, 4));
    content.add(TableOfContents.of("Explicit Filtered").headings(explicit).levels(3, 5));
    explicit.forEach(heading -> content.add(outlined(heading)));

    var page = renderDocumentMain(content.toArray(DocumentContent[]::new));

    assertThat(outline(page, page.element("nav[aria-label=Auto Filtered]")))
        .containsExactly(
            "2 Chapter -> Chapter", "3 Section -> Section", "4 Subsection -> Subsection");
    assertThat(outline(page, page.element("nav[aria-label=Explicit Filtered]")))
        .containsExactly(
            "3 Section -> Section", "4 Subsection -> Subsection", "5 Detail -> Detail");
  }

  @ParameterizedTest
  @CsvSource({"0, 3", "2, 7", "4, 2", "0, 0", "7, 7", "-1, 6"})
  @DisplayName("levels rejects bounds outside 1 through 6 or inverted ranges")
  void rejectsInvalidLevelRanges(int min, int max) {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> TableOfContents.of("Contents").levels(min, max));
  }
}
