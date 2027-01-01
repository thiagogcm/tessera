package dev.nthings.tessera.css;

/// A `box-shadow` value applied with [Styled#shadow(CssShadow)]: a single [Shadow] layer, several
/// stacked layers from [#of(Shadow, Shadow...)], [#none()], a [#lightDark(CssShadow, CssShadow)]
/// pair, or a [DesignToken.Shadow].
public sealed interface CssShadow extends CssValue
    permits Shadow, CssText, SchemePair.Shadows, DesignToken.Shadow {

  /// `none`, removing any inherited or previous box shadow.
  static CssShadow none() {
    return new CssText("none");
  }

  /// One or more shadow layers, first on top.
  static CssShadow of(Shadow first, Shadow... rest) {
    return rest.length == 0
        ? first
        : new CssText(CssText.joined(", ", CssText.listOf(first, rest)));
  }

  /// A shadow pair whose branches follow the active color scheme when stored in a
  /// [DesignToken.Shadow]. In plain declarations outside a theme token, only `light` can be emitted
  /// because CSS `light-dark()` does not apply to shadows; use a [DesignToken.Shadow] in [Theme]
  /// for adaptive multi-layer shadows. A pair given as one side counts as its own light or dark
  /// side.
  static CssShadow lightDark(CssShadow light, CssShadow dark) {
    return SchemePair.Shadows.of(light, dark);
  }
}
