package dev.nthings.tessera.css;

/// A timing function, used by [Transition] and [Animation]: a keyword, steps, a cubic Bézier curve,
/// a [Spring]'s compiled `linear()` curve, or a [DesignToken.Easing] that holds one of them in the
/// theme. Build values with the static factories or [Spring#easing()].
public sealed interface Easing extends CssValue permits CssText, DesignToken.Easing {

  /// `linear`.
  static Easing linear() {
    return new CssText("linear");
  }

  /// Holds each value until the next of `count` equal intervals. CSS `steps(count, end)`.
  static Easing steps(int count) {
    if (count < 1) {
      throw new IllegalArgumentException("Choose at least one step");
    }
    return new CssText("steps(" + count + ")");
  }

  /// `ease`.
  static Easing ease() {
    return new CssText("ease");
  }

  /// `ease-in`.
  static Easing easeIn() {
    return new CssText("ease-in");
  }

  /// `ease-out`.
  static Easing easeOut() {
    return new CssText("ease-out");
  }

  /// `ease-in-out`.
  static Easing easeInOut() {
    return new CssText("ease-in-out");
  }

  /// `cubic-bezier(x1, y1, x2, y2)`. Throws IllegalArgumentException if an x coordinate is outside
  /// `[0, 1]`.
  static Easing cubicBezier(double x1, double y1, double x2, double y2) {
    if (!(x1 >= 0 && x1 <= 1 && x2 >= 0 && x2 <= 1)) {
      throw new IllegalArgumentException("Bézier x coordinates must be within [0, 1]");
    }
    return CssText.function(
        "cubic-bezier", CssNumber.of(x1), CssNumber.of(y1), CssNumber.of(x2), CssNumber.of(y2));
  }
}
