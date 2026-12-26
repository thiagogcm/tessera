package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.el;

import dev.nthings.tessera.core.SvgTag;
import dev.nthings.tessera.core.TagElement;

/// Shapes of the site's line drawings, in pixels.
public final class Svg {
  private Svg() {}

  /// A decorative drawing `width` by `height`.
  public static TagElement drawing(double width, double height) {
    return el(SvgTag.SVG)
        .attr("width", number(width))
        .attr("height", number(height))
        .attr("viewBox", "0 0 " + number(width) + " " + number(height));
  }

  public static TagElement path(String data) {
    return el(SvgTag.PATH).attr("d", data).attr("fill", "none");
  }

  public static TagElement rect(double x, double y, double width, double height) {
    return el(SvgTag.RECT)
        .attr("x", number(x))
        .attr("y", number(y))
        .attr("width", number(width))
        .attr("height", number(height));
  }

  public static TagElement circle(double x, double y, double radius) {
    return el(SvgTag.CIRCLE).attr("cx", number(x)).attr("cy", number(y)).attr("r", number(radius));
  }

  /// `value` with at most two decimals.
  public static String number(double value) {
    var rounded = Math.round(value * 100) / 100.0;
    return rounded == Math.rint(rounded) ? Long.toString((long) rounded) : Double.toString(rounded);
  }
}
