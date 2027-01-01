package dev.nthings.tessera.css;

/// Visibility of a box that stays in the layout. See [Styled#visibility(Visibility)].
public enum Visibility implements CssKeyword {
  VISIBLE,
  HIDDEN,
  /// Collapses table rows and columns while preserving the sizing of the remaining cells.
  COLLAPSE
}
