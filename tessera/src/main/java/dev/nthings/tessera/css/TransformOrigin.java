package dev.nthings.tessera.css;

/// Anchor point for `transform-origin`, applied with [Styled#transformOrigin(TransformOrigin)].
public enum TransformOrigin implements CssKeyword {
  CENTER("center"),
  TOP("top"),
  BOTTOM("bottom"),
  LEFT("left"),
  RIGHT("right"),
  TOP_LEFT("top left"),
  TOP_RIGHT("top right"),
  BOTTOM_LEFT("bottom left"),
  BOTTOM_RIGHT("bottom right");

  private final String css;

  TransformOrigin(String css) {
    this.css = css;
  }

  @Override
  public String toCss() {
    return css;
  }
}
