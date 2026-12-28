package dev.nthings.tessera.css;

import dev.nthings.tessera.internal.css.CssUrls;
import dev.nthings.tessera.internal.foundation.Decimals;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/// An image for [Styled#backgroundImage(CssImage, CssImage...)]. Build values with the static
/// factories.
public sealed interface CssImage extends CssValue
    permits CssText, CssImage.None, CssImage.Stack, CssImage.LightDark, DesignToken.Image {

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

  /// `none`, removing any inherited or previous background image.
  static CssImage none() {
    return None.INSTANCE;
  }

  /// One or more image layers, first on top, for multi-layer gradients stored in a
  /// [DesignToken.Image].
  static CssImage of(CssImage first, CssImage... rest) {
    if (rest.length == 0) {
      return java.util.Objects.requireNonNull(first, "first");
    }
    var layers = new ArrayList<CssImage>(rest.length + 1);
    layers.add(java.util.Objects.requireNonNull(first, "first"));
    for (var layer : rest) {
      layers.add(java.util.Objects.requireNonNull(layer, "image layer"));
    }
    return new Stack(List.copyOf(layers));
  }

  /// An image pair whose branches follow the active color scheme when stored in a
  /// [DesignToken.Image]. In plain declarations outside a theme token, only `light` can be emitted
  /// because CSS `light-dark()` applies only to `<color>` values; use a [DesignToken.Image] in
  /// [Theme] for adaptive gradients or image layers.
  static CssImage lightDark(CssImage light, CssImage dark) {
    return new LightDark(
        java.util.Objects.requireNonNull(light, "light"),
        java.util.Objects.requireNonNull(dark, "dark"));
  }

  /// The `none` keyword.
  enum None implements CssImage {
    INSTANCE;

    @Override
    public String toCss() {
      return "none";
    }
  }

  /// Comma-separated image layers.
  record Stack(List<CssImage> layers) implements CssImage {
    public Stack {
      if (layers.isEmpty()) {
        throw new IllegalArgumentException("An image stack needs at least one layer");
      }
      layers = List.copyOf(layers);
    }

    @Override
    public String toCss() {
      return CssText.joined(", ", layers);
    }
  }

  /// A light/dark pair resolved by [Theme] when emitted as a custom property.
  record LightDark(CssImage light, CssImage dark) implements CssImage, SchemeValue {
    public LightDark {
      if (light instanceof LightDark || dark instanceof LightDark) {
        throw new IllegalArgumentException("Cannot nest CssImage.lightDark()");
      }
    }

    @Override
    public String toCss() {
      return light.toCss();
    }

    @Override
    public CssValue lightValue() {
      return light;
    }

    @Override
    public CssValue darkValue() {
      return dark;
    }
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
