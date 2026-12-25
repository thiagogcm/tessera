package dev.nthings.tessera.css;

/// How an element's colors combine with what is painted behind it, set with
/// [Styled#mixBlendMode(BlendMode)].
public enum BlendMode implements CssKeyword {
  NORMAL,
  MULTIPLY,
  SCREEN,
  OVERLAY,
  DARKEN,
  LIGHTEN,
  DIFFERENCE,
  PLUS_LIGHTER
}
