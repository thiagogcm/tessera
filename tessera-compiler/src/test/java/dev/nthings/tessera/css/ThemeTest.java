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
}
