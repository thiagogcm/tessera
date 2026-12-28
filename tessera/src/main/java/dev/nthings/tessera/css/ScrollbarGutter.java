package dev.nthings.tessera.css;

/// Space reserved for classic scrollbars. Overlay scrollbars take no layout space.
public enum ScrollbarGutter implements CssKeyword {
  /// Reserve space only when a classic scrollbar appears.
  AUTO,
  /// Keep the gutter when content fits. This is Tessera's default on the document root.
  STABLE,
  /// Mirror the stable gutter on the opposite inline edge to keep content centered.
  STABLE_BOTH_EDGES;

  @Override
  public String toCss() {
    return this == STABLE_BOTH_EDGES ? "stable both-edges" : CssKeyword.super.toCss();
  }
}
