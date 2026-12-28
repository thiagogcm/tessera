package dev.nthings.tessera.css;

import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.page.PageDocument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Theme")
class ThemeTest {

  private static String compileCss(Theme theme) {
    return Compiler.forPage().withTheme(theme).compile(PageDocument.of("Theme", main())).css();
  }

  @Test
  @DisplayName("overrides replace token values in compiled CSS without changing defaults")
  void overridesKeepDerivedTokens() {
    var theme =
        Theme.defaults()
            .with(Tokens.DENSITY, CssNumber.of(0.8))
            .with(
                Tokens.CONTROL_FG,
                CssColor.lightDark(CssColor.oklch(20, 0.02, 150), CssColor.oklch(96, 0.01, 150)));

    assertThat(compileCss(theme))
        .contains(
            "--density:0.8", "--control-fg:light-dark(oklch(20% 0.02 150), oklch(96% 0.01 150))")
        .doesNotContain("--density:1;");
    assertThat(compileCss(Theme.defaults())).contains("--density:1");
  }

  @Test
  @DisplayName("a new token is added, and a name of another category is refused")
  void addsTokensAndRefusesClashes() {
    var brand = new DesignToken.Color("brand", CssColor.oklch(60, 0.2, 300));
    var theme = Theme.defaults().with(brand, brand.defaultValue());

    assertThat(compileCss(theme)).contains("--brand:oklch(60% 0.2 300)");
    assertThatIllegalArgumentException()
        .isThrownBy(
            () -> theme.with(new DesignToken.Length("brand", CssLength.rem(1)), CssLength.rem(2)));
  }

  @Test
  @DisplayName("a single-scheme theme emits color-scheme without data-color-scheme overrides")
  void singleColorScheme() {
    var dark = Theme.defaults().withColorScheme(ColorScheme.DARK);
    var light = Theme.defaults().withColorScheme(ColorScheme.LIGHT);

    assertThat(compileCss(dark)).contains("color-scheme:dark;").doesNotContain("data-color-scheme");
    assertThat(compileCss(light))
        .contains("color-scheme:light;")
        .doesNotContain("data-color-scheme");
    assertThat(compileCss(Theme.defaults()))
        .contains("color-scheme:light dark;")
        .contains("data-color-scheme=dark");
    assertThat(dark).isNotEqualTo(Theme.defaults());
    assertThat(dark.hashCode()).isNotEqualTo(Theme.defaults().hashCode());

    var nested =
        dev.nthings.tessera.support.RenderedPage.renderMain(
            dev.nthings.tessera.core.Elements.section()
                .theme(dark)
                .child(dev.nthings.tessera.core.Elements.div().theme(Theme.defaults())));
    assertThat(nested.ruleOf(nested.element("main > section"))).contains("color-scheme:dark");
    assertThat(nested.ruleOf(nested.element("main > section > div")))
        .contains("color-scheme:light dark");
  }

  @Test
  @DisplayName("shadow and image tokens emit light/dark overrides and resolve on single schemes")
  void shadowAndImageLightDarkTokens() {
    var lightShadow =
        CssShadow.of(
            Shadow.ring(CssLength.px(1), CssColor.hex("#000")),
            Shadow.drop(CssLength.px(4), CssLength.px(12), CssColor.hex("#0000001a")));
    var darkShadow = Shadow.ring(CssLength.px(1), CssColor.hex("#fff"));
    var lightGrad =
        CssImage.linearGradient(
            180,
            new CssImage.Stop(CssColor.hex("#2b2b30"), CssLength.pct(0)),
            new CssImage.Stop(CssColor.hex("#1a1a1d"), CssLength.pct(100)));
    var darkGrad =
        CssImage.of(
            CssImage.linearGradient(
                180,
                new CssImage.Stop(CssColor.hex("#ffffff"), CssLength.pct(0)),
                new CssImage.Stop(CssColor.hex("#000000"), CssLength.pct(100))),
            CssImage.solid(CssColor.hex("#e9e9ec")));

    var cardShadow =
        new DesignToken.Shadow("card-shadow", CssShadow.lightDark(lightShadow, darkShadow));
    var buttonBg = new DesignToken.Image("button-bg", CssImage.lightDark(lightGrad, darkGrad));
    var dual =
        Theme.defaults()
            .with(cardShadow, cardShadow.defaultValue())
            .with(buttonBg, buttonBg.defaultValue());
    var dualOtherDark =
        Theme.defaults()
            .with(cardShadow, CssShadow.lightDark(lightShadow, CssShadow.none()))
            .with(buttonBg, buttonBg.defaultValue());

    assertThat(dual).isNotEqualTo(dualOtherDark);
    assertThat(dual.hashCode()).isNotEqualTo(dualOtherDark.hashCode());

    var dualCss = compileCss(dual);
    assertThat(dualCss)
        .contains("--card-shadow:0px 0px 0px 1px #000000, 0px 4px 12px rgb(0 0 0 / 0.102)")
        .contains(":root[data-color-scheme=dark]{--card-shadow:0px 0px 0px 1px #ffffff;")
        .contains("@media (prefers-color-scheme:dark){:root:not([data-color-scheme=light]){")
        .contains("--button-bg:linear-gradient(180deg, #ffffff 0%, #000000 100%)");

    var darkOnlyCss = compileCss(dual.withColorScheme(ColorScheme.DARK));
    assertThat(darkOnlyCss)
        .contains("--card-shadow:0px 0px 0px 1px #ffffff")
        .doesNotContain("data-color-scheme=dark");

    var page =
        dev.nthings.tessera.support.RenderedPage.renderMain(
            dev.nthings.tessera.core.Elements.div()
                .shadow(cardShadow)
                .backgroundImage(buttonBg)
                .shadow(CssShadow.none()));
    assertThat(page.ruleOf(page.element("main > div")))
        .contains("box-shadow:none")
        .contains("background-image:var(--button-bg)");
  }

  @Test
  void adaptiveLayersSurviveStacksAndBothBranchesOfAnOuterPair() {
    var art = new DesignToken.Image("art", CssImage.none());
    var pair = CssImage.lightDark(CssImage.url("/day.jpg"), CssImage.url("/night.jpg"));
    var stack = CssImage.of(CssImage.none(), CssImage.of(pair, CssImage.none()));
    var theme = Theme.defaults().with(art, stack);
    assertThat(compileCss(theme)).contains("day.jpg", "night.jpg");
    assertThat(compileCss(theme.withColorScheme(ColorScheme.DARK)))
        .contains("night.jpg")
        .doesNotContain("day.jpg");
    assertThat(compileCss(theme.with(art, CssImage.lightDark(CssImage.none(), stack))))
        .contains("night.jpg")
        .doesNotContain("day.jpg");
  }

  @Test
  void nestedThemesKeepDarkValuesUntilOverridden() {
    var art = new DesignToken.Image("art", CssImage.none());
    var ring = new DesignToken.Shadow("ring", CssShadow.none());
    var theme =
        Theme.defaults()
            .with(art, CssImage.lightDark(CssImage.none(), CssImage.url("/night.jpg")))
            .with(
                ring,
                CssShadow.lightDark(
                    CssShadow.none(), Shadow.ring(CssLength.px(1), CssColor.hex("#fff"))));
    var style = new Declarations().theme(theme);
    var page =
        dev.nthings.tessera.support.RenderedPage.renderMain(
            dev.nthings.tessera.core.Elements.div().styles(s -> s.mergeFrom(style)));
    assertThat(page.css())
        .contains("night.jpg", "--ring:0px 0px 0px 1px #ffffff", "prefers-color-scheme:dark");
    var overridden =
        dev.nthings.tessera.support.RenderedPage.renderMain(
            dev.nthings.tessera.core.Elements.div().theme(theme).token(art, CssImage.none()));
    assertThat(overridden.css()).doesNotContain("night.jpg");
  }
}
