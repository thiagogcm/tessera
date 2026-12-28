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

  /// `brightness(amount)` as a finite nonnegative multiplier, such as `1.15`. Throws
  /// IllegalArgumentException if `amount` is negative or non-finite.
  static CssFilter brightness(double amount) {
    return factor("brightness", amount);
  }

  /// `contrast(amount)` as a finite nonnegative multiplier, such as `1.1`. Throws
  /// IllegalArgumentException if `amount` is negative or non-finite.
  static CssFilter contrast(double amount) {
    return factor("contrast", amount);
  }

  /// `saturate(amount)` as a finite nonnegative multiplier, such as `1.4`. Throws
  /// IllegalArgumentException if `amount` is negative or non-finite.
  static CssFilter saturate(double amount) {
    return factor("saturate", amount);
  }

  /// `grayscale(amount)` in `[0, 1]`, where `1` is fully grayscale. Throws IllegalArgumentException
  /// outside `[0, 1]`.
  static CssFilter grayscale(double amount) {
    if (!(amount >= 0 && amount <= 1)) {
      throw new IllegalArgumentException("grayscale must be within [0, 1]: " + amount);
    }
    return CssText.function("grayscale", CssNumber.of(amount));
  }

  private static CssFilter factor(String name, double amount) {
    if (!Double.isFinite(amount) || amount < 0) {
      throw new IllegalArgumentException(name + " must be finite and nonnegative: " + amount);
    }
    return CssText.function(name, CssNumber.of(amount));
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
