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

  /// `scaleY(factor)`, scaling the vertical axis only.
  static Transform scaleY(double factor) {
    return CssText.function("scaleY", CssNumber.of(factor));
  }

  /// `scale(x, y)`, scaling the horizontal and vertical axes independently.
  static Transform scale(double x, double y) {
    return CssText.function("scale", CssNumber.of(x), CssNumber.of(y));
  }

  /// `rotate(<degrees>deg)`.
  static Transform rotate(double degrees) {
    return CssText.function("rotate", CssText.of(degrees, "deg"));
  }

  /// `rotateX(<degrees>deg)`.
  static Transform rotateX(double degrees) {
    return CssText.function("rotateX", CssText.of(degrees, "deg"));
  }

  /// `rotateY(<degrees>deg)`.
  static Transform rotateY(double degrees) {
    return CssText.function("rotateY", CssText.of(degrees, "deg"));
  }

  /// `skew(<xDegrees>deg, <yDegrees>deg)`.
  static Transform skew(double xDegrees, double yDegrees) {
    return CssText.function("skew", CssText.of(xDegrees, "deg"), CssText.of(yDegrees, "deg"));
  }

  /// `perspective(distance)`, setting the viewing distance for 3D transforms.
  static Transform perspective(CssLength distance) {
    return CssText.function("perspective", distance);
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
