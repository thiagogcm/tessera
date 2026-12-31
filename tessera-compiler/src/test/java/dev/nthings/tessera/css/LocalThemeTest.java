package dev.nthings.tessera.css;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.section;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.components.ThemeContrast;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.support.Diagnostics;
import dev.nthings.tessera.support.Snapshots;
import java.util.List;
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
  void theDocumentRootFollowsTheReadersChoiceToo() {
    var ring = new DesignToken.Shadow("ring", CssShadow.none());
    var theme =
        Theme.defaults()
            .with(
                ring,
                CssShadow.lightDark(
                    CssShadow.none(), Shadow.ring(CssLength.px(1), CssColor.hex("#fff"))));
    var css =
        Compiler.forPage()
            .withDocumentStyles(document -> document.root(s -> s.theme(theme)))
            .compile(PageDocument.of("Page", main()))
            .css();
    assertThat(css)
        .contains(
            "&:where(html[data-color-scheme=light],html[data-color-scheme=light] *)"
                + "{color-scheme:light}",
            "&:where(html[data-color-scheme=dark],html[data-color-scheme=dark] *)"
                + "{color-scheme:dark;--ring:",
            "&:where(html:not([data-color-scheme=light]),html:not([data-color-scheme=light]) *)"
                + "{--ring:");
  }

  @Test
  void reportsLowContrastOnceWhereTheThemeIsSet() {
    var invalid = Theme.defaults().with(Tokens.TEXT_PRIMARY, Tokens.SURFACE_CANVAS);
    var expected = ThemeContrast.check(invalid);
    var content = main().children(section().theme(invalid), div().theme(invalid));

    assertThat(Diagnostics.of(() -> Compiler.forPage().compile(PageDocument.of("Page", content))))
        .hasSameSizeAs(expected)
        .allSatisfy(failure -> {
          assertThat(failure.rule()).isEqualTo("theme-contrast");
          assertThat(failure.tag()).isEqualTo("section");
        });
  }

  @Test
  void reportsLowContrastOnTheStyledControl() {
    var invalid = Theme.defaults().with(Tokens.TEXT_PRIMARY, Tokens.SURFACE_CANVAS);
    var content = main().child(Button.of("Save").theme(invalid));
    assertThat(Diagnostics.of(() -> Compiler.forPage().compile(PageDocument.of("Page", content))))
        .isNotEmpty()
        .hasSameSizeAs(ThemeContrast.check(invalid))
        .allSatisfy(failure -> {
          assertThat(failure.rule()).isEqualTo("theme-contrast");
          assertThat(failure.tag()).isEqualTo("button");
        });
  }

  @Test
  void reportsLowContrastInsideConditionsScopesAndDocumentStyles() {
    var invalid = Theme.defaults().with(Tokens.TEXT_PRIMARY, Tokens.SURFACE_CANVAS);
    Scope panel =
        new Scope() {
          @Override
          public String scopeName() {
            return "panel";
          }

          @Override
          public void configureScope(ScopeStyle scope) {
            scope.on(Media.MOTION_SAFE, rules -> rules.root(s -> s.theme(invalid)));
          }

          @Override
          public TagElement expand(ViewContext context) {
            return div();
          }
        };

    for (IntoElement content :
        List.of(div().on(State.HOVER, s -> s.theme(invalid)), main().child(panel))) {
      assertThat(
              Diagnostics.rules(() -> Compiler.forPage().compile(PageDocument.of("Page", content))))
          .isNotEmpty()
          .containsOnly("theme-contrast");
    }
    var styled = Compiler.forPage().withDocumentStyles(scope -> scope.root(s -> s.theme(invalid)));
    assertThat(Diagnostics.rules(() -> styled.compile(PageDocument.of("Page", main()))))
        .isNotEmpty()
        .containsOnly("theme-contrast");
  }

  @Test
  void rejectsLowContrastInALiveRender() {
    var invalid = Theme.defaults().with(Tokens.TEXT_PRIMARY, Tokens.SURFACE_CANVAS);

    assertThat(Diagnostics.rules(() -> Snapshots.render(div().theme(invalid))))
        .isNotEmpty()
        .containsOnly("theme-contrast");
  }
}
