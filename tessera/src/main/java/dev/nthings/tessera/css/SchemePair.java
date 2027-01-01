package dev.nthings.tessera.css;

/// A light and a dark value of an image or a shadow. A token that holds one takes each side from
/// the scheme rules of its [Theme], whatever the property can express by itself.
sealed interface SchemePair {
  CssValue light();

  CssValue dark();

  /// What `value` is in the light scheme.
  static CssValue light(CssValue value) {
    return value instanceof SchemePair pair ? pair.light() : value;
  }

  /// What `value` is in the dark scheme.
  static CssValue dark(CssValue value) {
    return value instanceof SchemePair pair ? pair.dark() : value;
  }

  /// Images, which a declaration writes as one `light-dark()` per layer.
  record Images(CssValue light, CssValue dark) implements SchemePair, CssImage {

    /// Pairs `light` and `dark`, taking the matching side of one that is itself a pair.
    static Images of(CssValue light, CssValue dark) {
      return new Images(SchemePair.light(light), SchemePair.dark(dark));
    }

    @Override
    public String toCss() {
      return ImageStack.lightDark(light, dark);
    }
  }

  /// Shadows. CSS `light-dark()` accepts only colors and images, so a declaration can write only
  /// the light side.
  record Shadows(CssValue light, CssValue dark) implements SchemePair, CssShadow {

    /// Pairs `light` and `dark`, taking the matching side of one that is itself a pair.
    static Shadows of(CssValue light, CssValue dark) {
      return new Shadows(SchemePair.light(light), SchemePair.dark(dark));
    }

    @Override
    public String toCss() {
      return light.toCss();
    }
  }
}
