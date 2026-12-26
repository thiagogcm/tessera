package dev.nthings.tessera.css;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import org.junit.jupiter.api.Test;

class LocalThemeTest {
  @Test
  void emitsLocalAliasesWithoutChangingGlobalTokens() {
    var brand = new DesignToken.Length("gutter", Tokens.SPACE_1);
    var compact =
        Theme.defaults().with(Tokens.DENSITY, CssNumber.of(0.5)).with(brand, Tokens.SPACE_4);
    var page =
        renderMain(div().theme(compact), div().theme(compact), div().token(brand, CssLength.px(7)));
    assertThat(page.css()).containsOnlyOnce("--density:0.5").contains("--density:1;");
    assertThat(page.ruleOf(page.element("main > div:first-child")))
        .contains("--gutter:var(--space-4)", "var(--density)");
    assertThat(page.ruleOf(page.element("main > div:last-child")))
        .contains("--gutter:7px")
        .doesNotContain("--density");
  }

  @Test
  void mergesInCallOrderAndRespectsConditions() {
    var page =
        renderMain(
            div()
                .token(Tokens.RADIUS_SM, CssLength.px(13))
                .theme(Theme.defaults())
                .token(Tokens.RADIUS_SM, CssLength.px(4))
                .on(State.HOVER, s -> s.token(Tokens.RADIUS_SM, CssLength.px(9))));
    assertThat(page.ruleOf(page.element("main > div")))
        .contains("--radius-sm:4px", "--radius-sm:9px")
        .doesNotContain("--radius-sm:13px");
  }

  @Test
  void rejectsLowContrastBeforeChangingTheStyle() {
    var invalid = Theme.defaults().with(Tokens.TEXT_PRIMARY, Tokens.SURFACE_CANVAS);
    var style = new Declarations();
    assertThatIllegalArgumentException()
        .isThrownBy(() -> style.theme(invalid))
        .withMessageContaining("theme-contrast");
    assertThat(style.toCssBlockBody()).isEmpty();
  }
}
