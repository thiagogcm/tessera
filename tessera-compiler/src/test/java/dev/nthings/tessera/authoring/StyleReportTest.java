package dev.nthings.tessera.authoring;

import static dev.nthings.tessera.core.Elements.button;
import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatThrownBy;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.Inspector;
import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.components.Callout;
import dev.nthings.tessera.components.ContentTabs;
import dev.nthings.tessera.components.Size;
import dev.nthings.tessera.components.StyleRecipe;
import dev.nthings.tessera.components.Variant;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.CssShadow;
import dev.nthings.tessera.css.DesignToken;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.Shadow;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.diagnostic.StyleReport.Block;
import dev.nthings.tessera.diagnostic.StyleRule;
import dev.nthings.tessera.diagnostic.StyleRule.Declaration;
import dev.nthings.tessera.page.CompilationException;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;

class StyleReportTest {
  @Test
  void measuredSiteAndDeclarationHistoryBelongToTheSameEdition() {
    var editions = List.of("Morning", "Evening").iterator();
    var snapshot =
        Inspector.of(Compiler.forSite())
            .route(
                () -> {
                  var edition = editions.next();
                  var headline =
                      edition.equals("Morning")
                          ? p(edition).fontWeight(400).fontWeight(700)
                          : p(edition).fontWeight(600).fontWeight(700);
                  return SiteDefinition.of(
                      SiteRoute.of("/", PageDocument.of("Home", main(p("Index").fontWeight(500)))),
                      SiteRoute.of("/news", PageDocument.of("News", main(headline))));
                },
                "/news")
            .orElseThrow();
    var article = snapshot.site().page("/news");
    var blocks = snapshot.styles().forProperty("font-weight").blocks();
    assertThat(blocks).hasSize(1);
    var block = blocks.getFirst();
    assertThat(article.html()).contains("Morning", block.key());
    var declaration = block.rules().getFirst().declarations().getFirst();
    assertThat(declaration.source()).isNotNull().isEqualTo(block.owner().source());
    assertThat(declaration.replaced()).extracting(Declaration::value).containsExactly("400");
  }

  @Test
  void publicationSeparatesTheHistoryOfIdenticalRulesAcrossRoutes() {
    var publication =
        Inspector.of(Compiler.forSite())
            .site(() ->
                SiteDefinition.of(
                    SiteRoute.of(
                        "/",
                        PageDocument.of(
                            "Home", main(p("Summary").fontWeight(300).fontWeight(600)))),
                    SiteRoute.of(
                        "/article",
                        PageDocument.of(
                            "Story", main(p("Story").fontWeight(400).fontWeight(600))))));
    for (var path : publication.site().pages().keySet()) {
      var block =
          Objects.requireNonNull(publication.styles().get(path))
              .overrides()
              .forProperty("font-weight")
              .blocks()
              .getFirst();
      assertThat(publication.site().page(path).html()).contains(block.key());
      var write = block.rules().getFirst().declarations().getFirst();
      assertThat(write.replaced())
          .extracting(Declaration::value)
          .containsExactly(path.equals("/") ? "300" : "400");
      assertThat(write.source()).isNotNull();
    }
  }

  @Test
  void placementsShareCssButKeepTheirOwnWrites() {
    var compiler = Compiler.forPage();
    var report =
        Inspector.of(compiler)
            .styles(() -> {
              var first = p("First").fontWeight(400).fontWeight(700);
              var second = p("Second").fontWeight(700);
              return PageDocument.of("Page", main(first, second));
            });
    var blocks = report.forProperty("font-weight").blocks();
    assertThat(blocks).hasSize(2);
    var key = blocks.getFirst().key();
    assertThat(report.forKey(key).blocks()).isEqualTo(blocks);
    var first = blocks.getFirst().rules().getFirst().declarations().getFirst();
    var second = blocks.getLast().rules().getFirst().declarations().getFirst();
    assertThat(first.source()).isNotNull().isEqualTo(blocks.getFirst().owner().source());
    assertThat(second.source()).isNotNull().isNotEqualTo(first.source());
    assertThat(first.replaced()).extracting(Declaration::value).containsExactly("400");
    assertThat(second.replaced()).isEmpty();
    assertThat(report.overrides().blocks()).containsExactly(blocks.getFirst());
    assertThat(report.toText()).containsOnlyOnce("replaced font-weight: 400");
    var css = compiler.compile(PageDocument.of("Page", main(p("Third").fontWeight(700)))).css();
    assertThat(css).contains("." + key + "{font-weight:700}");
  }

  @Test
  void filtersRetainTheWriteThatClearedALonghandInAControlRecipe() {
    var report =
        Inspector.of(Compiler.forPage())
            .styles(() -> {
              var recipe =
                  StyleRecipe.element(Variant.OUTLINE, Size.MD, s -> s.pt(CssLength.px(6)))
                      .size(Size.MD, s -> s.py(CssLength.px(9)));
              return PageDocument.of(
                  "Page", main(Button.of("Save").unstyled().styles(recipe.defaults())));
            });
    assertThat(report.overrides().toText())
        .containsSubsequence(
            "<button>",
            "padding-block: 9px  at StyleReportTest.java:",
            "cleared padding-block-start: 6px  at StyleReportTest.java:");
    var match = report.forProperty("padding-block-start").blocks().getFirst();
    assertThat(match.owner().tag()).isEqualTo("button");
    var emitted = match.rules().getFirst().declarations().getFirst();
    assertThat(emitted.property()).isEqualTo("padding-block");
    assertThat(emitted.value()).isEqualTo("9px");
    var removed = emitted.replaced().getFirst();
    assertThat(removed.value()).isEqualTo("6px");
    assertThat(removed.source()).isNotNull().isNotEqualTo(emitted.source());
    assertThat(emitted.source())
        .isNotNull()
        .extracting(source -> source.file())
        .isEqualTo("StyleReportTest.java");
  }

  @Test
  void scopesKeepConditionsAndTrustedRulesAtTheirActualPositions() {
    var report =
        Inspector.of(
                Compiler.forSite().withDocumentStyles(s -> s.select("p", p -> p.fontWeight(400))))
            .styles(() ->
                PageDocument.of(
                    "Mail",
                    main(
                        ContentTabs.of("Mailbox")
                            .scopeId("mail")
                            .unstyled()
                            .scopeStyles(scope -> {
                              scope
                                  .part(ContentTabs.TAB, tab -> tab.fontWeight(500))
                                  .stylesheet(":scope span{color:red}")
                                  .on(
                                      Media.FORCED_COLORS,
                                      f ->
                                          f.part(
                                              ContentTabs.TAB,
                                              tab ->
                                                  tab.on(State.SELECTED, s -> s.fontWeight(800))));
                            })
                            .tab("one", "One", p("Hello").fontWeight(600)))));
    var scope =
        report.blocks().stream()
            .filter(block -> block.owner().components().contains("content-tabs[mail]"))
            .findFirst()
            .orElseThrow();
    assertThat(scope.rules()).extracting(StyleRule::rawCss).contains(":scope span{color:red}");
    var filtered = report.forKey(scope.key()).forProperty("font-weight");
    assertThat(filtered.toText())
        .contains("font-weight: 500", "forced-colors: active", "aria-selected", "font-weight: 800");
    assertThat(report.forKey("none").blocks()).isEmpty();
  }

  @Test
  void eachPlacementOfAComponentReportsItsScope() {
    var report =
        Inspector.of(Compiler.forPage())
            .styles(() ->
                PageDocument.of(
                    "Page",
                    main(
                        Callout.of(Callout.Kind.NOTE, "First").scopeId("first"),
                        Callout.of(Callout.Kind.NOTE, "Second").scopeId("second"))));
    var owners =
        report.blocks().stream()
            .filter(block -> block.key().startsWith("callout-"))
            .map(block -> block.owner().components().getLast());

    assertThat(owners).containsExactly("callout[first]", "callout[second]");
  }

  @Test
  void prebuiltStylesHaveUnknownSourceAndValidationStillRuns() {
    var page = PageDocument.of("Page", main(p("Test").css("font-weight", "500")));
    var report = Inspector.of(Compiler.forPage()).styles(() -> page);
    var write =
        report
            .forProperty("font-weight")
            .blocks()
            .getFirst()
            .rules()
            .getFirst()
            .declarations()
            .getFirst();
    assertThat(write.source()).isNull();
    assertThat(write.value()).isEqualTo("500");
    assertThatThrownBy(() ->
            Inspector.of(Compiler.forPage()).styles(() -> PageDocument.of("Bad", main(button()))))
        .isInstanceOf(CompilationException.class)
        .hasMessageContaining("role-name-required");
    assertThat(Compiler.forPage().compile(page).html()).doesNotContain("StyleReportTest.java");
  }

  @Test
  void followsRootAliasesAndKeepsLocalDefinitionsSeparate() {
    var label = new DesignToken.Length("label-size", Tokens.CONTROL_FONT_SIZE);
    var theme =
        Theme.defaults()
            .with(label, Tokens.CONTROL_FONT_SIZE)
            .with(Tokens.FONT_SIZE_SM, CssLength.px(15));
    var report =
        Inspector.of(Compiler.forPage().withTheme(theme))
            .styles(
                () -> PageDocument.of("Example", main(p("Hello").token(label, CssLength.px(20)))));
    var trace = report.forToken("--label-size");
    assertThat(trace.blocks()).extracting(Block::layer).containsExactly("theme", "utilities");
    assertThat(trace.toText())
        .containsSubsequence(
            "--label-size: var(--control-font-size)",
            "--control-font-size: var(--font-size-sm)",
            "--font-size-sm: 15px",
            "--label-size: 20px")
        .doesNotContain("--space-4:");
    assertThat(report.forToken("--absent").blocks()).isEmpty();
  }

  @Test
  void tokenTraceShowsTheDarkValueOfTheRootTheme() {
    var ring = new DesignToken.Shadow("ring", CssShadow.none());
    var glow = Shadow.ring(CssLength.px(1), CssColor.white());
    var theme = Theme.defaults().with(ring, CssShadow.lightDark(CssShadow.none(), glow));
    var report =
        Inspector.of(Compiler.forPage().withTheme(theme))
            .styles(() -> PageDocument.of("Example", main(p("Hello"))));
    assertThat(report.forToken("--ring").toText())
        .containsSubsequence(
            "--ring: none", "data-color-scheme=dark", "--ring: 0px 0px 0px 1px #ffffff");
  }

  @Test
  void tokenTraceStopsAtCyclesAndCompoundValues() {
    var a = new DesignToken.Length("first", CssLength.px(1));
    var b = new DesignToken.Length("second", CssLength.px(2));
    var theme = Theme.defaults().with(a, b).with(b, a);
    var report =
        Inspector.of(Compiler.forPage().withTheme(theme))
            .styles(() -> PageDocument.of("Example", main(p("Hello"))));
    var trace = report.forToken("--first").toText();
    assertThat(trace)
        .containsOnlyOnce("--first: var(--second)")
        .containsOnlyOnce("--second: var(--first)");
    assertThat(report.forToken("--space-4").toText())
        .contains("var(--density)")
        .doesNotContain("--density:");
    assertThatThrownBy(() -> report.forToken("first")).isInstanceOf(IllegalArgumentException.class);
  }
}
