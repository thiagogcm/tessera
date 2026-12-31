package dev.nthings.tessera.css;

import com.google.errorprone.annotations.CheckReturnValue;
import java.util.Optional;

/// A CSS color: OKLCH and sRGB literals, keywords, derived colors (`color-mix`, relative
/// `oklch(from ...)`, `light-dark`, `contrast-color`), and design tokens. Build values with the
/// static factories and the derivation methods.
@CheckReturnValue
public sealed interface CssColor extends CssValue
    permits CssColors.Oklch,
        CssColors.Srgb,
        CssColors.Named,
        CssColors.Mix,
        CssColors.Relative,
        CssColors.LightDark,
        CssColors.ContrastOn,
        DesignToken.Color {

  /// Interpolation color spaces for [#mix(Space, int, CssColor)].
  enum Space implements CssKeyword {
    OKLCH,
    OKLAB
  }

  /// `oklch(L% C H)` with lightness as a percentage, such as `oklch(54% 0.21 262)`.
  static CssColor oklch(double lightnessPercent, double chroma, double hue) {
    return new CssColors.Oklch(lightnessPercent, chroma, hue, 1);
  }

  /// `oklch(L% C H / A)`, or `oklch(L% C H)` at full opacity. Throws IllegalArgumentException if
  /// `alpha` is outside `[0, 1]`.
  static CssColor oklch(double lightnessPercent, double chroma, double hue, double alpha) {
    return new CssColors.Oklch(lightnessPercent, chroma, hue, alpha);
  }

  /// `#rrggbb` from a 24-bit value, such as `0x1d4ed8`. Throws IllegalArgumentException outside
  /// `0x000000` to `0xffffff`.
  static CssColor srgb(int rgb) {
    return new CssColors.Srgb(rgb);
  }

  /// `rgb(R G B / A)` from a 24-bit value and opacity, or `#rrggbb` at full opacity. Throws
  /// IllegalArgumentException if `rgb` is outside `0x000000` to `0xffffff` or `alpha` is outside
  /// `[0, 1]`.
  static CssColor srgb(int rgb, double alpha) {
    return new CssColors.Srgb(rgb, alpha);
  }

  /// `#rrggbb` from 8-bit channels (`0..255`). Throws IllegalArgumentException outside that range.
  static CssColor srgb(int red, int green, int blue) {
    return srgb(red, green, blue, 1);
  }

  /// `rgb(R G B / A)` from 8-bit channels (`0..255`) and opacity (`[0, 1]`), or `#rrggbb` at full
  /// opacity. Throws IllegalArgumentException if any channel or `alpha` is out of range.
  static CssColor srgb(int red, int green, int blue, double alpha) {
    if ((red | green | blue) < 0 || red > 255 || green > 255 || blue > 255) {
      throw new IllegalArgumentException(
          "RGB channels must be within [0, 255]: (" + red + ", " + green + ", " + blue + ")");
    }
    return new CssColors.Srgb((red << 16) | (green << 8) | blue, alpha);
  }

  /// Parses a CSS hexadecimal color (`#rgb`, `#rgba`, `#rrggbb`, or `#rrggbbaa`). Throws
  /// IllegalArgumentException for invalid input. Use [#parseHex(String)] for untrusted strings.
  static CssColor hex(String hex) {
    return parseHex(hex)
        .orElseThrow(() -> new IllegalArgumentException("Invalid hex color: '" + hex + "'"));
  }

  /// Parses a CSS hexadecimal color (`#rgb`, `#rgba`, `#rrggbb`, or `#rrggbbaa`). Returns an empty
  /// optional for invalid input without throwing.
  static Optional<CssColor> parseHex(String hex) {
    return CssColors.parseHex(hex);
  }

  /// `#ffffff`.
  static CssColor white() {
    return new CssColors.Srgb(0xffffff);
  }

  /// `transparent`.
  static CssColor transparent() {
    return CssColors.Named.TRANSPARENT;
  }

  /// `currentColor`, the element's `color` value.
  static CssColor currentColor() {
    return CssColors.Named.CURRENT_COLOR;
  }

  /// `oklch(from base L% C h)`: `base`'s hue at a fixed lightness (a percentage) and chroma.
  static CssColor sameHue(CssColor base, double lightnessPercent, double chroma) {
    return new CssColors.Relative(base, lightnessPercent, chroma);
  }

  /// `light-dark(light, dark)`, following the page's color scheme.
  static CssColor lightDark(CssColor light, CssColor dark) {
    return new CssColors.LightDark(light, dark);
  }

  /// The pair of [hex colors][#hex(String)] `light` and `dark`, following the page's color scheme.
  static CssColor lightDark(String light, String dark) {
    return lightDark(hex(light), hex(dark));
  }

  /// This color at `percent` of full strength over transparency, mixed in OKLCH.
  default CssColor mixTransparent(int percent) {
    return mix(Space.OKLCH, percent, transparent());
  }

  /// This color at `percent`% weight against `other`, mixed in `space`.
  default CssColor mix(Space space, int percent, CssColor other) {
    return mix(space, CssLength.pct(percent), other);
  }

  /// This color weighted by `weight` (a percentage or a calculation of one) against `other`, mixed
  /// in `space`.
  default CssColor mix(Space space, CssLength weight, CssColor other) {
    return new CssColors.Mix(space, this, weight, other);
  }

  /// A readable foreground for this color: `contrast-color(this)`, black or white.
  default CssColor contrast() {
    return new CssColors.ContrastOn(this);
  }
}
