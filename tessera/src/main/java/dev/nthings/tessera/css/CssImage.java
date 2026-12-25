package dev.nthings.tessera.css;

import dev.nthings.tessera.internal.foundation.Decimals;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/// A gradient image for [Styled#backgroundImage(CssImage, CssImage...)]. Build values with the
/// static factories.
public sealed interface CssImage extends CssValue permits CssText {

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
