package dev.nthings.tessera.css;

import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatThrownBy;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.css.ContrastCheck.Scheme;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.internal.components.Syntax;
import dev.nthings.tessera.internal.css.ContrastPair;
import dev.nthings.tessera.internal.css.Tints;
import dev.nthings.tessera.support.Diagnostics;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("Theme contrast")
class ThemeContrastTest {

  private static final CssColor WHITE = CssColor.white();
  private static final CssColor BLACK = CssColor.srgb(0x000000);

  /// The failure of `text` over `layers`, painted upward over the scheme's canvas, if any.
  private static List<String> failures(
      Theme theme, Scheme scheme, CssColor text, CssColor... layers) {
    var pair =
        new ContrastPair(
            new ContrastPair.Ink(text, "ink"),
            new ContrastPair.Surface(List.of(layers), "paper"),
            "samples");
    return ContrastCheck.diagnostics(theme, List.of(pair)).stream()
        .map(Diagnostic::message)
        .filter(message -> message.contains(" in the " + scheme.label() + " scheme"))
        .toList();
  }

  /// Whether the check can resolve `color`: painted on itself, any color it knows fails.
  private static boolean resolves(Theme theme, CssColor color) {
    return !failures(theme, Scheme.LIGHT, color, color).isEmpty();
  }

  /// The `#rrggbb` that `color` paints over the scheme's canvas, as a failure reports it.
  private static String hex(Theme theme, Scheme scheme, CssColor color) {
    var message = failures(theme, scheme, color, color).getFirst();
    var surface = message.substring(message.indexOf(") on ") + 5);
    return surface.substring(surface.indexOf(" (#") + 2, surface.indexOf(") has "));
  }

  private static List<String> messages(Theme theme) {
    return theme.contrastFailures().stream().map(Diagnostic::message).toList();
  }

  /// A scheme-aware color keeping the default dark value of `token`.
  private static CssColor withLight(DesignToken.Color token, CssColor light) {
    return CssColor.lightDark(light, ((CssColors.LightDark) token.defaultValue()).dark());
  }

  @Nested
  @DisplayName("resolution")
  class Resolution {

    @Test
    @DisplayName("light-dark() follows the scheme")
    void lightDark() {
      var text = CssColor.lightDark(BLACK, WHITE);
      assertThat(hex(Theme.defaults(), Scheme.LIGHT, text)).isEqualTo("#000000");
      assertThat(hex(Theme.defaults(), Scheme.DARK, text)).isEqualTo("#ffffff");
    }

    @Test
    @DisplayName("tokens resolve through the theme, including aliases and sameHue derivations")
    void tokens() {
      var theme = Theme.defaults().with(Tokens.ACCENT_PRIMARY, CssColor.oklch(50, 0.2, 30));
      var expected = hex(theme, Scheme.LIGHT, CssColor.oklch(38, 0.16, 30));
      assertThat(hex(theme, Scheme.LIGHT, Tokens.ACCENT_TEXT)).isEqualTo(expected);

      var aliased = theme.with(Tokens.CONTROL_FG, Tokens.ACCENT_TEXT);
      assertThat(hex(aliased, Scheme.LIGHT, Tokens.CONTROL_FG)).isEqualTo(expected);
    }

    @Test
    @DisplayName("contrast-color() picks white or black, whichever contrasts more")
    void contrastColor() {
      var onCard = Tokens.SURFACE_CARD.contrast();
      assertThat(hex(Theme.defaults(), Scheme.LIGHT, onCard)).isEqualTo("#000000");
      assertThat(hex(Theme.defaults(), Scheme.DARK, onCard)).isEqualTo("#ffffff");
    }

    @Test
    @DisplayName("currentColor, undefined tokens, alias cycles and computed weights are skipped")
    void unresolvable() {
      var theme = Theme.defaults();
      var undefined = new DesignToken.Color("undefined-ink", BLACK);
      var cyclic = theme.with(Tokens.CONTROL_FG, Tokens.CONTROL_FG);
      var computed =
          BLACK.mix(CssColor.Space.OKLAB, CssLength.pct(50).plus(CssLength.px(1)), WHITE);
      assertThat(resolves(theme, CssColor.currentColor())).isFalse();
      assertThat(resolves(theme, undefined)).isFalse();
      assertThat(resolves(cyclic, Tokens.CONTROL_FG)).isFalse();
      assertThat(resolves(theme, computed)).isFalse();
      assertThat(resolves(theme, CssColor.srgb(0x000000, 0.5).contrast())).isFalse();
    }

    @Test
    @DisplayName("a token that depends on an alias cycle is skipped, however it is reached")
    void dependsOnCycle() {
      var theme =
          Theme.defaults()
              .with(Tokens.TEXT_PRIMARY, Tokens.TEXT_MUTED)
              .with(Tokens.TEXT_MUTED, Tokens.TEXT_PRIMARY);
      assertThat(resolves(theme, Tokens.CONTROL_FG)).isFalse();
      assertThat(resolves(theme, Tokens.TEXT_MUTED)).isFalse();
      assertThat(theme.contrastFailures()).isEmpty();
    }
  }

  @Nested
  @DisplayName("diagnostics")
  class Reported {

    @Test
    @DisplayName("the default theme passes in both schemes")
    void defaultsPass() {
      assertThat(Theme.defaults().contrastFailures()).isEmpty();
    }

    @Test
    @DisplayName("a light-only failure reports only the light scheme")
    void lightOnly() {
      var theme =
          Theme.defaults()
              .with(Tokens.TEXT_MUTED, withLight(Tokens.TEXT_MUTED, CssColor.oklch(70, 0.02, 260)));
      var messages = messages(theme);

      assertThat(messages)
          .isNotEmpty()
          .allSatisfy(message ->
              assertThat(message).contains("--text-muted (").contains(" in the light scheme, "))
          .contains(
              "--text-muted (#979fab) on --surface-subtle (#ebeff5) has a contrast ratio of 2.30:1"
                  + " in the light scheme, below the WCAG AA minimum of 4.5:1 for text in table"
                  + " headers and code captions");
      assertThat(theme.contrastFailures())
          .allSatisfy(diagnostic -> {
            assertThat(diagnostic.rule()).isEqualTo("theme-contrast");
            assertThat(diagnostic.location()).isEqualTo(Location.ROOT);
            assertThat(diagnostic.fix()).contains("--text-muted").contains("light scheme");
          });
    }

    @Test
    @DisplayName("a dark-only failure reports only the dark scheme")
    void darkOnly() {
      var theme =
          Theme.defaults()
              .with(
                  Tokens.SURFACE_SUBTLE,
                  CssColor.lightDark(CssColor.oklch(95, 0.01, 260), CssColor.oklch(60, 0.02, 260)));

      assertThat(messages(theme))
          .isNotEmpty()
          .allSatisfy(message -> assertThat(message).contains(" in the dark scheme, "))
          .anySatisfy(message -> assertThat(message).startsWith("--text-primary ("));
    }

    @Test
    @DisplayName("an alias names the token it follows")
    void aliased() {
      var brand = new DesignToken.Color("brand-ink", CssColor.oklch(80, 0.1, 150));
      var theme = Theme.defaults().with(brand, brand.defaultValue()).with(Tokens.CONTROL_FG, brand);

      assertThat(messages(theme))
          .anySatisfy(message ->
              assertThat(message)
                  .startsWith("--control-fg = --brand-ink (")
                  .contains(" on --surface-canvas (")
                  .contains(" in the light scheme, "));
      assertThat(theme.contrastFailures())
          .allSatisfy(diagnostic ->
              assertThat(diagnostic.fix()).contains("CssColor.lightDark(light, dark)"));
    }

    @Test
    @DisplayName("a sameHue text token derived from a pale source still uses its own lightness")
    void sameHue() {
      var theme =
          Theme.defaults()
              .with(
                  Tokens.STATUS_INFO_TEXT,
                  CssColor.lightDark(
                      CssColor.sameHue(Tokens.STATUS_INFO, 62, 0.14),
                      CssColor.sameHue(Tokens.STATUS_INFO, 84, 0.12)));

      assertThat(messages(theme))
          .anySatisfy(message ->
              assertThat(message)
                  .startsWith("--status-info-text (")
                  .contains(" on --status-info at 14% over --surface-canvas (")
                  .endsWith("for text in info tinted badges"))
          .noneSatisfy(message -> assertThat(message).contains("dark scheme"));
    }

    @Test
    @DisplayName("a mixed text color is measured after mixing")
    void mixed() {
      var faded = Tokens.TEXT_PRIMARY.mix(CssColor.Space.OKLAB, 40, Tokens.SURFACE_CANVAS);
      var theme = Theme.defaults().with(Tokens.CONTROL_FG, faded);

      assertThat(messages(theme))
          .isNotEmpty()
          .allSatisfy(message -> assertThat(message).startsWith("--control-fg ("))
          .anySatisfy(message -> assertThat(message).contains("light scheme"))
          .anySatisfy(message -> assertThat(message).contains("dark scheme"));
    }

    @Test
    @DisplayName("solid tone labels automatically pick the contrasting ink via contrast-color()")
    void solidFill() {
      var qdrantDark =
          Theme.defaults()
              .withColorScheme(ColorScheme.DARK)
              .with(Tokens.SURFACE_CANVAS, CssColor.hex("#040609"))
              .with(Tokens.SURFACE_CARD, CssColor.hex("#0b1017"))
              .with(Tokens.SURFACE_SUBTLE, CssColor.hex("#141b25"))
              .with(Tokens.ACCENT_PRIMARY, CssColor.hex("#544dff"))
              .with(Tokens.ACCENT_TEXT, CssColor.hex("#7b88ff"));
      assertThat(qdrantDark.contrastFailures()).isEmpty();
      assertThat(hex(qdrantDark, Scheme.DARK, Tone.ACCENT.onSolid())).isEqualTo("#ffffff");

      var bright =
          Theme.defaults()
              .with(
                  Tokens.STATUS_SUCCESS,
                  CssColor.lightDark(CssColor.oklch(60, 0.17, 152), CssColor.oklch(72, 0.16, 152)));
      assertThat(bright.contrastFailures()).isEmpty();
      assertThat(hex(bright, Scheme.LIGHT, Tone.SUCCESS.onSolid())).isEqualTo("#000000");
    }

    @Test
    @DisplayName("a single-scheme theme checks only its active scheme and omits lightDark hints")
    void singleScheme() {
      var darkOnly =
          Theme.defaults()
              .withColorScheme(ColorScheme.DARK)
              .with(Tokens.TEXT_MUTED, CssColor.hex("#94a3b8"));
      assertThat(darkOnly.contrastFailures()).isEmpty();

      var lightOnlyFailing =
          Theme.defaults()
              .withColorScheme(ColorScheme.LIGHT)
              .with(Tokens.TEXT_MUTED, CssColor.hex("#cccccc"));
      assertThat(lightOnlyFailing.contrastFailures())
          .isNotEmpty()
          .allSatisfy(diagnostic -> {
            assertThat(diagnostic.message()).contains(" in the light scheme, ");
            assertThat(diagnostic.fix()).doesNotContain("lightDark");
          });
    }

    @Test
    @DisplayName("tinted surfaces are measured in every tone, under the name of what paints them")
    void tints() {
      var uses = String.join("\n", messages(Theme.defaults().with(Tokens.TEXT_PRIMARY, WHITE)));
      assertThat(uses)
          .contains("for text in highlighted code lines")
          .contains("for text in invalid form fields")
          .contains("for text in highlight sections")
          .contains("for text in success text highlights")
          .contains(" on --accent-primary mixed 20% into --surface-subtle (")
          .contains(" on --accent-primary mixed 60% into --surface-subtle (");

      var hover =
          Theme.defaults()
              .with(
                  Tokens.STATUS_WARNING_TEXT,
                  withLight(Tokens.STATUS_WARNING_TEXT, CssColor.oklch(55, 0.12, 75)));
      assertThat(messages(hover))
          .anySatisfy(message ->
              assertThat(message)
                  .contains(" on --status-warning at 12% over --surface-card (")
                  .contains("warning outline and ghost buttons on hover"));
    }

    @Test
    @DisplayName("every syntax color is measured on highlighted code lines")
    void syntaxColors() {
      assertThat(Tints.CODE_HIGHLIGHT.texts(Tone.ACCENT))
          .containsAll(EnumSet.allOf(Syntax.Kind.class).stream().map(Syntax.Kind::color).toList());
    }

    @Test
    @DisplayName("a tint paints only the tones it declares, so nothing paints unmeasured")
    void undeclaredTone() {
      assertThatThrownBy(() -> Tints.CODE_CHANGE.fill(Tone.INFO))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("changed code lines");
      assertThatThrownBy(() -> Tints.STEP.fill(Tone.ACCENT))
          .isInstanceOf(IllegalStateException.class);
      assertThat(Tints.CODE_CHANGE.text(Tone.DANGER)).isEqualTo(Tokens.STATUS_DANGER_TEXT);
    }

    @Test
    @DisplayName("the reported ratio truncates, so a near miss never prints as 4.50:1")
    void boundary() {
      var passing = Theme.defaults().with(Tokens.CONTROL_FG, withLight(Tokens.TEXT_PRIMARY, BLACK));
      assertThat(passing.contrastFailures()).isEmpty();

      // #777777 reaches 4.48:1 on white, the light card; the canvas is darker still.
      var failing =
          Theme.defaults()
              .with(
                  Tokens.CONTROL_FG,
                  CssColor.lightDark(CssColor.srgb(0x777777), CssColor.oklch(96, 0.01, 260)));
      assertThat(messages(failing))
          .contains(
              "--control-fg (#777777) on --surface-card (#ffffff) has a contrast ratio of 4.47:1"
                  + " in the light scheme, below the WCAG AA minimum of 4.5:1 for text in field"
                  + " labels inside cards");
    }

    @Test
    @DisplayName("unresolvable pairs are skipped without false positives")
    void skipsUnresolvable() {
      var theme =
          Theme.defaults()
              .with(Tokens.TEXT_MUTED, CssColor.currentColor())
              .with(Tokens.CONTROL_FG, new DesignToken.Color("missing", BLACK));
      assertThat(theme.contrastFailures()).isEmpty();
    }
  }

  @Nested
  @DisplayName("compilation")
  class Compilation {

    private final Theme failing =
        Theme.defaults().with(Tokens.ACCENT_TEXT, CssColor.oklch(65, 0.14, 150));

    @Test
    @DisplayName("a compiler rejects a failing theme when it is configured")
    void configured() {
      assertThat(Diagnostics.rules(() -> Compiler.forPage().withTheme(failing)))
          .isNotEmpty()
          .containsOnly("theme-contrast");
      assertThat(Diagnostics.rules(() -> Compiler.forSite().withTheme(failing)))
          .containsOnly("theme-contrast");
    }
  }
}
