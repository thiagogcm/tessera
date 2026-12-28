package dev.nthings.tessera.css;

import com.google.errorprone.annotations.CheckReturnValue;

/// A filter function or sequence of them for `filter` ([Styled#filter(CssFilter)]) and
/// `backdrop-filter` ([Styled#backdropFilter(CssFilter)]). Build values with the static factories
/// and [#then(CssFilter)].
@CheckReturnValue
public sealed interface CssFilter extends CssValue permits CssText {

  /// `blur(radius)`, such as `blur(4px)`.
  static CssFilter blur(CssLength radius) {
    return CssText.function("blur", radius);
  }

  /// `brightness(amount)` as a multiplier, such as `1.15`.
  static CssFilter brightness(double amount) {
    return CssText.function("brightness", CssNumber.of(amount));
  }

  /// `contrast(amount)` as a multiplier, such as `1.1`.
  static CssFilter contrast(double amount) {
    return CssText.function("contrast", CssNumber.of(amount));
  }

  /// `saturate(amount)` as a multiplier, such as `1.4`.
  static CssFilter saturate(double amount) {
    return CssText.function("saturate", CssNumber.of(amount));
  }

  /// `grayscale(amount)` in `[0, 1]`, where `1` is fully grayscale.
  static CssFilter grayscale(double amount) {
    return CssText.function("grayscale", CssNumber.of(amount));
  }

  /// `drop-shadow(offsetX offsetY blur color)`, following the alpha mask of the element or SVG.
  static CssFilter dropShadow(
      CssLength offsetX, CssLength offsetY, CssLength blur, CssColor color) {
    return new CssText(
        "drop-shadow("
            + offsetX.toCss()
            + " "
            + offsetY.toCss()
            + " "
            + blur.toCss()
            + " "
            + color.toCss()
            + ")");
  }

  /// Applies this filter followed by `next`.
  default CssFilter then(CssFilter next) {
    return new CssText(toCss() + " " + next.toCss());
  }
}
