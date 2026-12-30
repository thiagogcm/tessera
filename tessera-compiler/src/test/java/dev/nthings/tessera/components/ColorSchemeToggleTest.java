package dev.nthings.tessera.components;

import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import dev.nthings.tessera.support.AccessibleText;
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
  @DisplayName("the page loads one script, which restores the saved scheme before first paint")
  void restoresSavedSchemeBeforePaint() {
    var scripts = page.dom().head().select("script");

    assertThat(scripts)
        .singleElement()
        .satisfies(script -> {
          assertThat(script.attr("type")).isEqualTo("module");
          assertThat(script.attr("blocking")).isEqualTo("render");
          assertThat(script.hasAttr("async")).isTrue();
          assertThat(script.data()).contains("localStorage.getItem", "customElements.define");
        });
  }

  @Test
  @DisplayName("the stylesheet sets color-scheme from the root's data-color-scheme")
  void stylesheetFollowsChoice() {
    assertThat(page.css())
        .contains(":root[data-color-scheme=light]{color-scheme:light}")
        .contains(":root[data-color-scheme=dark]{color-scheme:dark}");
  }

  @Test
  @DisplayName("a page without a toggle loads no script")
  void noToggleNoScript() {
    var plain = renderMain(Badge.of("New"));

    assertThat(plain.html()).doesNotContain("tessera-color-scheme");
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
  @DisplayName("rejects a toggle or select when the theme is locked to one scheme")
  void rejectsSingleSchemeTheme() {
    var dark =
        dev.nthings.tessera.css.Theme.defaults()
            .withColorScheme(dev.nthings.tessera.css.ColorScheme.DARK);
    var compiler = dev.nthings.tessera.compiler.Compiler.forPage().withTheme(dark);
    var doc =
        dev.nthings.tessera.page.PageDocument.of(
            "Locked", dev.nthings.tessera.core.Elements.main(ColorSchemeToggle.of()));
    assertThat(dev.nthings.tessera.support.Diagnostics.rules(() -> compiler.compile(doc)))
        .containsExactly("color-scheme-toggle-locked");
  }

  @Test
  void rejectsConflictingPageDefaults() {
    var doc =
        dev.nthings.tessera.page.PageDocument.of(
            "Conflicting defaults",
            dev.nthings.tessera.core.Elements.main(
                ColorSchemeSelect.of("Theme"),
                ColorSchemeToggle.of()
                    .choices(ColorSchemeToggle.Choice.DARK, ColorSchemeToggle.Choice.LIGHT)));
    assertThat(
            dev.nthings.tessera.support.Diagnostics.rules(
                () -> dev.nthings.tessera.compiler.Compiler.forPage().compile(doc)))
        .containsExactly("color-scheme-choices");
  }
}
