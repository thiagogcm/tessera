package dev.nthings.tessera.css;

/// A light and a dark value for a token that is not a color. CSS `light-dark()` accepts only
/// colors, so [Theme] emits each side under the scheme rules instead. Anywhere else only `light`
/// can be written.
record SchemePair(CssValue light, CssValue dark) implements CssImage, CssShadow {

  /// Pairs `light` and `dark`, taking the matching side of one that is itself a pair.
  static SchemePair of(CssValue light, CssValue dark) {
    return new SchemePair(light(light), dark(dark));
  }

  /// What `value` is in the light scheme.
  static CssValue light(CssValue value) {
    return value instanceof SchemePair pair ? pair.light() : value;
  }

  /// What `value` is in the dark scheme.
  static CssValue dark(CssValue value) {
    return value instanceof SchemePair pair ? pair.dark() : value;
  }

  @Override
  public String toCss() {
    return light.toCss();
  }
}
