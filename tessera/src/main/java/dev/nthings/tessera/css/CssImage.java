package dev.nthings.tessera.css;

import dev.nthings.tessera.internal.css.CssUrls;
import java.util.ArrayList;
import java.util.List;

/// An image for [Styled#backgroundImage(CssImage, CssImage...)]. Build values with the static
/// factories.
public sealed interface CssImage extends CssValue
    permits CssText, ImageStack, SchemePair, DesignToken.Image {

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
  record Stop(CssColor color, CssLength position) implements CssValue {
    @Override
    public String toCss() {
      return CssText.spaced(color, position).toCss();
    }
  }

  /// A gradient along a line at `degrees`, where 0 points up and 90 points right.
  static CssImage linearGradient(double degrees, Stop first, Stop second, Stop... rest) {
    return gradient("linear-gradient", CssText.of(degrees, "deg"), first, second, rest);
  }

  /// A circular gradient from the center to the closest side.
  static CssImage radialGradient(Stop first, Stop second, Stop... rest) {
    return gradient("radial-gradient", CssText.spaced(Shape.CIRCLE, Extent.CLOSEST_SIDE), first, second, rest);
  }

  /// Repeat the interval from the first stop to the last along a line.
  static CssImage repeatingLinearGradient(double degrees, Stop first, Stop second, Stop... rest) {
    return gradient(
        "repeating-linear-gradient", CssText.of(degrees, "deg"), first, second, rest);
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
        CssText.spaced(shape, extent, new CssText("at"), x, y),
        first,
        second,
        rest);
  }

  /// A color at an angle in degrees, relative to the conic gradient's starting angle.
  record AngularStop(CssColor color, double degrees) implements CssValue {
    @Override
    public String toCss() {
      return CssText.spaced(color, CssText.of(degrees, "deg")).toCss();
    }
  }

  /// A clockwise sweep from `degrees`, with zero pointing up.
  static CssImage conicGradient(
      double degrees, AngularStop first, AngularStop second, AngularStop... rest) {
    var start = CssText.spaced(new CssText("from"), CssText.of(degrees, "deg"));
    return gradient("conic-gradient", start, first, second, rest);
  }

  /// `none`, removing any inherited or previous background image.
  static CssImage none() {
    return new CssText("none");
  }

  /// One or more image layers, first on top, for multi-layer gradients stored in a
  /// [DesignToken.Image]. A layer may be a [#lightDark(CssImage, CssImage)] pair, which makes the
  /// whole stack one.
  static CssImage of(CssImage first, CssImage... rest) {
    if (rest.length == 0) {
      return first;
    }
    var layers = CssText.listOf(first, rest);
    var light = stack(layers.stream().map(SchemePair::light).toList());
    return layers.stream().anyMatch(SchemePair.class::isInstance)
        ? SchemePair.of(light, stack(layers.stream().map(SchemePair::dark).toList()))
        : light;
  }

  private static CssImage stack(List<CssValue> layers) {
    return new ImageStack(CssText.joined(", ", layers));
  }

  /// An image pair whose branches follow the active color scheme when stored in a
  /// [DesignToken.Image]. In plain declarations outside a theme token, only `light` can be emitted
  /// because CSS `light-dark()` applies only to `<color>` values; use a [DesignToken.Image] in
  /// [Theme] for adaptive gradients or image layers. A pair given as one side counts as its own
  /// light or dark side.
  static CssImage lightDark(CssImage light, CssImage dark) {
    return SchemePair.of(light, dark);
  }

  private static CssImage gradient(
      String name, CssValue line, CssValue first, CssValue second, CssValue... rest) {
    var arguments = new ArrayList<>(List.of(line, first, second));
    arguments.addAll(List.of(rest));
    return CssText.function(name, arguments);
  }
}
