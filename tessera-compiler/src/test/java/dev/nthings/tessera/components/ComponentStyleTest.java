package dev.nthings.tessera.components;

import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Media;
import java.util.List;
import org.junit.jupiter.api.Test;

class ComponentStyleTest {
  @Test
  void resolvesPartsInNestedQueriesAndKeepsRawSelectors() {
    var page =
        renderMain(
            Callout.of(Callout.Kind.NOTE, "Details")
                .scopeStyles(scope ->
                    scope
                        .part(Callout.HEADER, s -> s.fontWeight(650))
                        .select(":scope strong", s -> s.fontWeight(780))
                        .on(
                            Media.FORCED_COLORS,
                            forced ->
                                forced.part(Callout.ICON, s -> s.inlineSize(CssLength.px(28))))));
    assertThat(page.css())
        .contains(
            "font-weight:650",
            ":scope strong{font-weight:780}",
            "@media (forced-colors: active){:scope > .callout-header > .callout-icon{inline-size:28px}");
  }

  /// An element's own class sits in a later cascade layer than scope rules, so a default written
  /// there would beat every refinement.
  @Test
  void defaultsLeaveRoomForRefinements() {
    var page =
        renderMain(
            Callout.of(Callout.Kind.NOTE, "Details"),
            CodeBlock.of("x").language("java"),
            Prose.of(Elements.p("Text")));

    assertThat(page.ruleOf(page.element("[role=note]")))
        .doesNotContain("background", "border")
        .contains("--callout-tone:", "--callout-fill:");
    for (var part : List.of(".callout-icon", ".code-header", "pre", "[data-scope^=prose]")) {
      assertThat(page.element(part).className()).as(part).doesNotContain("u-");
    }
  }

  @Test
  void refinedPlacementsKeepTheirStylesApartFromTheSharedOnes() {
    var page =
        renderMain(
            Callout.of(Callout.Kind.NOTE, "First"),
            Callout.of(Callout.Kind.TIP, "Refined")
                .scopeStyles(scope -> scope.part(Callout.HEADER, s -> s.fontWeight(650))),
            Callout.of(Callout.Kind.NOTE, "Last"));
    var scopes = page.elements("[data-scope^=callout]").eachAttr("data-scope");

    assertThat(scopes).hasSize(3);
    assertThat(scopes.get(2)).isEqualTo(scopes.get(0)).isNotEqualTo(scopes.get(1));
    assertThat(page.css()).containsOnlyOnce("@scope ([data-scope=\"" + scopes.get(0) + "\"])");
    assertThat(page.css()).containsOnlyOnce("@scope ([data-scope=\"" + scopes.get(1) + "\"])");
  }
}
