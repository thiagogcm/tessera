package dev.nthings.tessera.css;

import com.google.errorprone.annotations.CheckReturnValue;

/// A `transform` function or a sequence of them, applied with [Styled#transform(Transform)]. Build
/// values with the static factories and [#then(Transform)].
@CheckReturnValue
public sealed interface Transform extends CssValue permits CssText {

  /// `scale(factor)`.
  static Transform scale(double factor) {
    return CssText.function("scale", CssNumber.of(factor));
  }

  /// `scaleX(factor)`, scaling the horizontal axis only.
  static Transform scaleX(double factor) {
    return CssText.function("scaleX", CssNumber.of(factor));
  }

  /// `rotate(<degrees>deg)`.
  static Transform rotate(double degrees) {
    return CssText.function("rotate", CssText.of(degrees, "deg"));
  }

  /// `translateX(distance)`, along the horizontal axis whatever the writing mode.
  static Transform translateX(CssLength distance) {
    return CssText.function("translateX", distance);
  }

  /// `translateY(distance)`.
  static Transform translateY(CssLength distance) {
    return CssText.function("translateY", distance);
  }

  /// A chain of this transform followed by `next`, written in that order in the CSS list. CSS
  /// composes them right to left, so the last function acts first on the element.
  default Transform then(Transform next) {
    return new CssText(toCss() + " " + next.toCss());
  }
}
