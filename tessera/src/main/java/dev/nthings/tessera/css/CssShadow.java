package dev.nthings.tessera.css;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/// A `box-shadow` value applied with [Styled#shadow(CssShadow)]: a single [Shadow] layer, several
/// stacked layers from [#of(Shadow, Shadow...)], [#none()], a [#lightDark(CssShadow, CssShadow)]
/// pair, or a [DesignToken.Shadow].
public sealed interface CssShadow extends CssValue
    permits Shadow, CssShadow.Stack, CssShadow.None, CssShadow.LightDark, DesignToken.Shadow {

  /// `none`, removing any inherited or previous box shadow.
  static CssShadow none() {
    return None.INSTANCE;
  }

  /// One or more shadow layers, first on top.
  static CssShadow of(Shadow first, Shadow... rest) {
    if (rest.length == 0) {
      return Objects.requireNonNull(first, "first");
    }
    var layers = new ArrayList<Shadow>(rest.length + 1);
    layers.add(Objects.requireNonNull(first, "first"));
    for (var layer : rest) {
      layers.add(Objects.requireNonNull(layer, "shadow layer"));
    }
    return new Stack(List.copyOf(layers));
  }

  /// A shadow pair whose branches follow the active color scheme when stored in a
  /// [DesignToken.Shadow]. In plain declarations outside a theme token, only `light` can be emitted
  /// because CSS `light-dark()` applies only to `<color>` values; use a [DesignToken.Shadow] in
  /// [Theme] for adaptive multi-layer shadows.
  static CssShadow lightDark(CssShadow light, CssShadow dark) {
    return new LightDark(
        Objects.requireNonNull(light, "light"), Objects.requireNonNull(dark, "dark"));
  }

  /// Comma-separated shadow layers.
  record Stack(List<Shadow> layers) implements CssShadow {
    public Stack {
      if (layers.isEmpty()) {
        throw new IllegalArgumentException("A shadow stack needs at least one layer");
      }
      layers = List.copyOf(layers);
    }

    @Override
    public String toCss() {
      return CssText.joined(", ", layers);
    }
  }

  /// The `none` keyword.
  enum None implements CssShadow {
    INSTANCE;

    @Override
    public String toCss() {
      return "none";
    }
  }

  /// A light/dark pair resolved by [Theme] when emitted as a custom property.
  record LightDark(CssShadow light, CssShadow dark) implements CssShadow, SchemeValue {
    public LightDark {
      if (light instanceof LightDark || dark instanceof LightDark) {
        throw new IllegalArgumentException("Cannot nest CssShadow.lightDark()");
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
}
