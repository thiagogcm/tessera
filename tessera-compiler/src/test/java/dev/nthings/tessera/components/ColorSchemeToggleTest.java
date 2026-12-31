package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.css.ColorScheme;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.support.AccessibleText;
import dev.nthings.tessera.support.Diagnostics;
import dev.nthings.tessera.support.RenderedPage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ColorSchemeToggle")
class ColorSchemeToggleTest {
  private static RenderedPage page;

  @BeforeAll
  static void renderToggles() {
    page = renderMain(ColorSchemeToggle.of(), ColorSchemeToggle.of());
  }

  @Test
  @DisplayName("each toggle is a named button inside the tessera-color-scheme element")
  void rendersNamedButton() {
    var buttons = page.elements("main > tessera-color-scheme > button");

    assertThat(buttons).hasSize(2);
    assertThat(AccessibleText.name(buttons.getFirst())).isEqualTo("Color scheme: system");
    assertThat(buttons.getFirst().select("svg"))
        .extracting(svg -> svg.attr("aria-hidden"))
        .containsExactly("true", "true", "true");
  }

  @Test
  @DisplayName("only an animated toggle asks for a view transition")
  void marksAnimatedToggles() {
    var toggles =
        renderMain(ColorSchemeToggle.of().animated(), ColorSchemeToggle.of())
            .elements("main > tessera-color-scheme");

    assertThat(toggles)
        .extracting(toggle -> toggle.hasAttr("data-animated"))
        .containsExactly(true, false);
  }

  @Test
  @DisplayName("the page loads its script once, only when it has a toggle, and before first paint")
  void loadsScriptBeforePaint() {
    assertThat(page.elements("head script[blocking=render]")).hasSize(1);
    assertThat(renderMain(Badge.of("New")).elements("script")).isEmpty();
  }

  @Test
  @DisplayName("rejects a toggle or select when the theme is locked to one scheme")
  void rejectsSingleSchemeTheme() {
    var dark = Theme.defaults().withColorScheme(ColorScheme.DARK);
    var compiler = Compiler.forPage().withTheme(dark);
    var doc = PageDocument.of("Locked", main(ColorSchemeToggle.of()));
    assertThat(Diagnostics.rules(() -> compiler.compile(doc)))
        .containsExactly("color-scheme-toggle-locked");
  }

  @Test
  @DisplayName("rejects controls that disagree on the scheme the page starts with")
  void rejectsConflictingPageDefaults() {
    var doc =
        PageDocument.of(
            "Conflicting defaults",
            main(
                ColorSchemeSelect.of("Theme"),
                ColorSchemeToggle.of()
                    .choices(ColorSchemeToggle.Choice.DARK, ColorSchemeToggle.Choice.LIGHT)));
    assertThat(Diagnostics.rules(() -> Compiler.forPage().compile(doc)))
        .containsExactly("color-scheme-choices");
  }
}
