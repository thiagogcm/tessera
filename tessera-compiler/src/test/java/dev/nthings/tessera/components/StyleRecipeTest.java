package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.Styled;
import org.junit.jupiter.api.Test;

class StyleRecipeTest {
  private enum Look {
    PLAIN,
    PILL
  }

  private enum Density {
    ROOMY,
    TIGHT
  }

  @Test
  void derivedDefaultsKeepBothAxesAndRunBaseExtensionsBeforeSpecificRules() {
    var calls = new java.util.ArrayList<String>();
    var original =
        StyleRecipe.element(Look.PLAIN, Size.MD, s -> calls.add("base"))
            .variant(Look.PILL, s -> calls.add("pill"))
            .size(Size.SM, s -> calls.add("small"))
            .combination(Look.PILL, Size.SM, s -> calls.add("both"));
    var compact =
        original
            .withDefaults(Look.PILL, Size.SM)
            .base(s -> calls.add("first"))
            .base(s -> calls.add("second"));
    assertThat(calls).isEmpty();
    p("A").styles(original.defaults());
    p("B").styles(compact.defaults());
    p("C").styles(compact.forVariant(Look.PLAIN));
    p("D").styles(compact.forSize(Size.LG));
    p("E").styles(compact.resolve(Look.PLAIN, Size.MD));
    assertThat(calls)
        .containsExactly(
            "base", "base", "first", "second", "pill", "small", "both", "base", "first", "second",
            "small", "base", "first", "second", "pill", "base", "first", "second");
  }

  @Test
  void partPresetsKeepTheOwnerAndLocalOverridesWinOnTheSameSelector() {
    var label = ContentTabs.TAB.styles(t -> t.fontWeight(450));
    var compact =
        StyleRecipe.component(ContentTabs.class, Look.PLAIN, Size.MD, label)
            .size(Size.SM, ContentTabs.TAB.styles(t -> t.fontWeight(650)))
            .withDefaults(Look.PILL, Size.SM)
            .base(ContentTabs.TAB.styles(t -> t.fontWeight(500)));
    var page =
        renderMain(
            tabs("one").scopeStyles(compact.defaults()),
            tabs("two")
                .scopeStyles(compact.defaults())
                .scopeStyles(ContentTabs.TAB.styles(t -> t.fontWeight(750))));
    assertThat(page.scopeBody(page.element("[data-scope-id=one]")))
        .contains("font-weight:650")
        .doesNotContain("font-weight:500");
    assertThat(page.scopeBody(page.element("[data-scope-id=two]")))
        .contains("font-weight:750")
        .doesNotContain("font-weight:650");
  }

  @Test
  void conditionalRefinementsRetainTheComponentType() {
    var page =
        renderMain(
            tabs("mail")
                .scopeStyles(s ->
                    s.onlyIf(
                            false,
                            _ -> {
                              throw new AssertionError();
                            })
                        .ifPresent(
                            CssLength.px(17),
                            (view, gap) -> view.part(ContentTabs.TAB, b -> b.gap(gap))))
                .scopeStyles(s ->
                    s.onlyIf(true, view -> view.part(ContentTabs.TAB, b -> b.fontWeight(750)))));
    assertThat(page.scopeBody(page.element("[data-scope-id=mail]")))
        .contains("17px", "font-weight:750");
  }

  @Test
  void choicesComposeInLayerOrderWithoutChangingEarlierRecipes() {
    var base =
        StyleRecipe.component(
            ContentTabs.class,
            Look.PLAIN,
            Density.ROOMY,
            s -> s.part(ContentTabs.TAB, t -> t.fontWeight(400)));
    var custom =
        base.combination(
                Look.PILL, Density.TIGHT, s -> s.part(ContentTabs.TAB, t -> t.fontWeight(800)))
            .size(Density.TIGHT, s -> s.part(ContentTabs.TAB, t -> t.fontWeight(700)))
            .variant(Look.PILL, s -> s.part(ContentTabs.TAB, t -> t.fontWeight(500)))
            .variant(Look.PILL, s -> s.part(ContentTabs.TAB, t -> t.p(CssLength.px(7))));
    var page =
        renderMain(
            tabs("base").scopeStyles(base.resolve(Look.PILL, Density.TIGHT)),
            tabs("pill").scopeStyles(custom.resolve(Look.PILL, Density.TIGHT)),
            tabs("plain").scopeStyles(custom.defaults()),
            tabs("roomy").scopeStyles(custom.forVariant(Look.PILL)),
            tabs("tight").scopeStyles(custom.forSize(Density.TIGHT)));
    var original = page.scopeBody(page.element("[data-scope-id=base]"));
    assertThat(original).contains("font-weight:400").doesNotContain("7px");
    assertThat(page.scopeBody(page.element("[data-scope-id=plain]"))).isEqualTo(original);
    assertThat(page.scopeBody(page.element("[data-scope-id=pill]")))
        .contains("font-weight:800", "7px")
        .doesNotContain("font-weight:500", "font-weight:700");
    assertThat(page.scopeBody(page.element("[data-scope-id=roomy]")))
        .contains("font-weight:500", "7px");
    assertThat(page.scopeBody(page.element("[data-scope-id=tight]")))
        .contains("font-weight:700")
        .doesNotContain("7px");
  }

  @Test
  void elementRecipesKeepStatesAndAllowLocalOverrides() {
    var rules =
        StyleRecipe.element(Look.PLAIN, Size.MD, s -> s.fontWeight(400))
            .variant(Look.PLAIN, s -> s.on(State.HOVER, h -> h.fontWeight(600)))
            .variant(
                Look.PILL,
                s -> {
                  throw new AssertionError("Unused variant");
                })
            .size(Size.MD, s -> s.p(CssLength.px(11)))
            .combination(Look.PLAIN, Size.MD, s -> s.fontWeight(750));
    var page =
        renderMain(
            emphasize(Button.of("Save").styles(rules.defaults())).unstyled(),
            Badge.of("Draft").styles(rules.forSize(Size.LG)),
            p("Note").styles(rules.defaults()));
    assertThat(page.ruleOf(page.element("button")))
        .contains("font-weight:800", "11px", ":hover", "font-weight:600")
        .doesNotContain("border-radius");
    assertThat(page.ruleOf(page.element("main > span")))
        .contains("font-weight:400", ":hover")
        .doesNotContain("11px", "font-weight:750");
    assertThat(page.ruleOf(page.element("p"))).contains("font-weight:750", "11px");
  }

  @Test
  void recipesCanBeAppliedInQueriesAndRefinedLocally() {
    var tabs =
        StyleRecipe.component(
            ContentTabs.class,
            Look.PLAIN,
            Size.MD,
            scope -> scope.part(ContentTabs.TAB, tab -> tab.fontWeight(550)));
    var page =
        renderMain(
            tabs("mail")
                .scopeStyles(scope ->
                    scope.on(
                        Media.FORCED_COLORS,
                        forced ->
                            forced
                                .styles(tabs.defaults())
                                .part(ContentTabs.TAB, tab -> tab.underline()))));
    assertThat(page.scopeBody(page.element("[data-scope-id=mail]")))
        .contains("@media (forced-colors: active)", "font-weight:550", "underline");
  }

  private static <T extends Styled<T>> T emphasize(T target) {
    return target.fontWeight(800);
  }

  @Test
  void controlsConfigureStylesOnceAtAuthorTime() {
    var calls = new java.util.ArrayList<String>();
    var button = Button.of("Save").styles(s -> calls.add("button"));
    var badge = Badge.of("New").styles(s -> calls.add("badge")).fontWeight(650);
    assertThat(calls).containsExactly("button", "badge");
    renderMain(button, badge);
    assertThat(calls).containsExactly("button", "badge");
  }

  private static ContentTabs tabs(String name) {
    return ContentTabs.of(name).scopeId(name).unstyled().tab("one", "One", p("Body"));
  }
}
