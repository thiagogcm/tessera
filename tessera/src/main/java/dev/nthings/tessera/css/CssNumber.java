package dev.nthings.tessera.css;

/// A unitless CSS number: a literal, a custom-property reference, a design token, or a tree
/// counting function. Build values with the static factories.
public sealed interface CssNumber extends CssValue permits CssText, DesignToken.Number {

  /// A literal number, such as `1.5`.
  static CssNumber of(double value) {
    return CssText.of(value, "");
  }

  /// `var(--name)` of a number-valued custom property.
  static CssNumber property(CustomProperty customProperty) {
    return CssText.function("var", customProperty);
  }

  /// `sibling-index()`, the 1-based position among siblings.
  static CssNumber siblingIndex() {
    return CssText.function("sibling-index");
  }

  /// `sibling-count()`, the number of siblings including this element.
  static CssNumber siblingCount() {
    return CssText.function("sibling-count");
  }
}
