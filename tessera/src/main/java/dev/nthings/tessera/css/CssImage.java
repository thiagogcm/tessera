package dev.nthings.tessera.css;

import dev.nthings.tessera.internal.css.CssUrls;
import dev.nthings.tessera.internal.foundation.Decimals;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/// An image for [Styled#backgroundImage(CssImage, CssImage...)]. Build values with the static
/// factories.
public sealed interface CssImage extends CssValue permits CssText {

  /// A trusted image URL escaped for a quoted CSS string. Prefer a root-relative path such as
  /// `/assets/tile.svg`: site compilation reports one that no asset, route or endpoint answers.
  /// Other relative URLs resolve against the stylesheet and are not checked. This does not register
  /// a site asset.
  static CssImage url(String url) {
    if (url.isBlank()) {
      throw new IllegalArgumentException("Image URL cannot be blank");
    }
    return new CssText(CssUrls.write(url));
  }

  /// A flat color as an image, for a mask or a clipped layer above another image.
  static CssImage solid(CssColor color) {
    return CssText.function("linear-gradient", color, color);
  }

  /// `color` at `position` along a gradient. Two stops at one position make a hard edge.
  record Stop(CssColor color, CssLength position) {
    String toCss() {
      return color.toCss() + " " + position.toCss();
    }
  }

  /// A gradient along a line at `degrees`, where 0 points up and 90 points right.
  static CssImage linearGradient(double degrees, Stop first, Stop second, Stop... rest) {
    return gradient("linear-gradient", Decimals.format(degrees) + "deg", first, second, rest);
  }

  /// A circular gradient from the center to the closest side.
  static CssImage radialGradient(Stop first, Stop second, Stop... rest) {
    return gradient("radial-gradient", "circle closest-side", first, second, rest);
  }

  /// Repeat the interval from the first stop to the last along a line.
  static CssImage repeatingLinearGradient(double degrees, Stop first, Stop second, Stop... rest) {
    return gradient(
        "repeating-linear-gradient", Decimals.format(degrees) + "deg", first, second, rest);
  }

  /// Geometry of a radial gradient.
  enum Shape implements CssKeyword {
    CIRCLE,
    ELLIPSE
  }

  /// The side or corner at which the gradient reaches 100%.
  enum Extent implements CssKeyword {
    CLOSEST_SIDE,
    FARTHEST_SIDE,
    CLOSEST_CORNER,
    FARTHEST_CORNER
  }

  /// A gradient centered at `x`, `y` within its tile.
  static CssImage radialGradient(
      Shape shape, Extent extent, CssLength x, CssLength y, Stop first, Stop second, Stop... rest) {
    return gradient(
        "radial-gradient",
        shape.toCss() + " " + extent.toCss() + " at " + x.toCss() + " " + y.toCss(),
        first,
        second,
        rest);
  }

  /// A color at an angle in degrees, relative to the conic gradient's starting angle.
  record AngularStop(CssColor color, double degrees) {
    String toCss() {
      return color.toCss() + " " + Decimals.format(degrees) + "deg";
    }
  }

  /// A clockwise sweep from `degrees`, with zero pointing up.
  static CssImage conicGradient(
      double degrees, AngularStop first, AngularStop second, AngularStop... rest) {
    var stops = new ArrayList<>(List.of(first, second));
    stops.addAll(List.of(rest));
    return new CssText(
        stops.stream()
            .map(AngularStop::toCss)
            .collect(
                Collectors.joining(
                    ", ", "conic-gradient(from " + Decimals.format(degrees) + "deg, ", ")")));
  }

  private static CssImage gradient(
      String name, String line, Stop first, Stop second, Stop... rest) {
    var stops = new ArrayList<Stop>(List.of(first, second));
    stops.addAll(List.of(rest));
    return new CssText(
        stops.stream()
            .map(Stop::toCss)
            .collect(Collectors.joining(", ", name + "(" + line + ", ", ")")));
  }
}
