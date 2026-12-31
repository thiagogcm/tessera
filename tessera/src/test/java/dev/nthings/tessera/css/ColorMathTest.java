package dev.nthings.tessera.css;

import static dev.nthings.tessera.css.ColorMath.BLACK;
import static dev.nthings.tessera.css.ColorMath.WHITE;
import static dev.nthings.tessera.css.ColorMath.contrast;
import static dev.nthings.tessera.css.ColorMath.mix;
import static dev.nthings.tessera.css.ColorMath.oklch;
import static dev.nthings.tessera.css.ColorMath.over;
import static dev.nthings.tessera.css.ColorMath.srgb;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import dev.nthings.tessera.css.CssColor.Space;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("Color math")
class ColorMathTest {

  private static String hex(ColorMath.Lab color) {
    return ColorMath.toSrgb(color).toCss();
  }

  @Test
  @DisplayName("every sRGB color survives the trip through OKLab")
  void roundTrip() {
    for (var rgb = 0; rgb <= 0xffffff; rgb += 4_099) {
      assertThat(ColorMath.toSrgb(srgb(rgb, 1))).isEqualTo(new CssColors.Srgb(rgb));
    }
  }

  @ParameterizedTest(name = "oklch({0}% {1} {2}) is {3}")
  @CsvSource({
    "62.796, 0.25768, 29.234, #ff0000",
    "45.201, 0.31321, 264.052, #0000ff",
    "59.987, 0, 0, #808080",
    "100, 0, 0, #ffffff",
    "120, -1, 0, #ffffff",
    "90, 0.4, 145, #00ff00",
  })
  @DisplayName("OKLCH converts as CSS Color 4 specifies, clipping what sRGB cannot show")
  void oklchToSrgb(double lightness, double chroma, double hue, String expected) {
    assertThat(hex(oklch(lightness, chroma, hue, 1))).isEqualTo(expected);
  }

  @ParameterizedTest(name = "#{0} on #{1} is {2}:1")
  @CsvSource({
    "000000, ffffff, 21.00",
    "ffffff, 000000, 21.00",
    "ffffff, ffffff, 1.00",
    "ff0000, ffffff, 4.00",
    "0000ff, ffffff, 8.59",
    "767676, ffffff, 4.54",
    "777777, ffffff, 4.48",
  })
  @DisplayName("contrast matches the WCAG tables in either order")
  void wcagContrast(String text, String surface, double expected) {
    var ink = srgb(Integer.parseInt(text, 16), 1);
    var paper = srgb(Integer.parseInt(surface, 16), 1);
    assertThat(contrast(ink, paper)).isCloseTo(expected, within(0.005));
    assertThat(contrast(paper, ink)).isEqualTo(contrast(ink, paper));
  }

  @ParameterizedTest(name = "{0}% of hue {1} and hue {2} is hue {3}")
  @CsvSource({
    "50, 20, 300, 340",
    "50, 300, 20, 340",
    "25, 350, 30, 20",
    "75, 350, 30, 0",
    "50, 100, 200, 150",
  })
  @DisplayName("mixing in OKLCH takes the shorter way around the hue circle")
  void hueArc(double percent, double first, double second, double expected) {
    var mixed =
        mix(Space.OKLCH, oklch(60, 0.1, first, 1), percent / 100, oklch(60, 0.1, second, 1));
    assertThat(hex(mixed)).isEqualTo(hex(oklch(60, 0.1, expected, 1)));
  }

  @Test
  @DisplayName("an achromatic color takes the hue of the color it mixes with")
  void achromaticMix() {
    var red = oklch(60, 0.2, 20, 1);
    var grey = oklch(60, 0, 0, 1);
    var expected = hex(oklch(60, 0.1, 20, 1));
    assertThat(hex(mix(Space.OKLCH, red, 0.5, grey))).isEqualTo(expected);
    assertThat(hex(mix(Space.OKLCH, grey, 0.5, red))).isEqualTo(expected);
    assertThat(hex(mix(Space.OKLAB, WHITE, 0.5, BLACK))).isEqualTo(hex(oklch(50, 0, 0, 1)));
  }

  @ParameterizedTest
  @CsvSource({"OKLAB", "OKLCH"})
  @DisplayName("mixing with transparent keeps the color and scales its opacity")
  void mixesTransparent(Space space) {
    var red = srgb(0xcc3311, 0.5);
    var mixed = mix(space, red, 0.4, ColorMath.TRANSPARENT);
    assertThat(mixed.alpha()).isCloseTo(0.2, within(1e-12));
    assertThat(hex(mixed)).isEqualTo("#cc3311");
    assertThat(mix(space, red, 0, ColorMath.TRANSPARENT)).isEqualTo(ColorMath.TRANSPARENT);
  }

  @ParameterizedTest(name = "#{0} at {1} over #{2} is {3}")
  @CsvSource({
    "000000, 0.4, ffffff, #999999",
    "ffffff, 0.2, 000000, #333333",
    "ff0000, 0.2, 0000ff, #3300cc",
    "123456, 0, abcdef, #abcdef",
    "123456, 1, abcdef, #123456",
  })
  @DisplayName("translucent colors composite in gamma-encoded sRGB, as browsers paint them")
  void composites(String top, double alpha, String bottom, String expected) {
    var painted =
        over(srgb(Integer.parseInt(top, 16), alpha), srgb(Integer.parseInt(bottom, 16), 1));
    assertThat(hex(painted)).isEqualTo(expected);
    assertThat(painted.opaque()).isTrue();
  }
}
