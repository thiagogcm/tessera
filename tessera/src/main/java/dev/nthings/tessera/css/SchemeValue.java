package dev.nthings.tessera.css;

/// Package-private contract for non-color values (such as [CssShadow.LightDark] and
/// [CssImage.LightDark]) whose light and dark branches must be emitted under color-scheme rules
/// because CSS `light-dark()` currently supports only `<color>` values.
interface SchemeValue extends CssValue {
  CssValue lightValue();

  CssValue darkValue();
}
