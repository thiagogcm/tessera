package dev.nthings.tessera.css;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/// A basic shape for [Styled#clipPath(CssShape)]. Build values with the static factories.
public sealed interface CssShape extends CssValue permits CssText {

  /// A corner of a [#polygon(Point, Point, Point, Point...)], measured from the box's top left.
  record Point(CssLength x, CssLength y) {
    String toCss() {
      return x.toCss() + " " + y.toCss();
    }
  }

  /// `polygon(...)` through the given corners.
  static CssShape polygon(Point first, Point second, Point third, Point... rest) {
    var corners = new ArrayList<Point>(List.of(first, second, third));
    corners.addAll(List.of(rest));
    return new CssText(
        corners.stream().map(Point::toCss).collect(Collectors.joining(", ", "polygon(", ")")));
  }
}
