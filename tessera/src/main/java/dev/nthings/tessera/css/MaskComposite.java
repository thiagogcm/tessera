package dev.nthings.tessera.css;

/// How each mask layer combines with the result of the layers beneath it.
public enum MaskComposite implements CssKeyword {
  ADD,
  SUBTRACT,
  INTERSECT,
  EXCLUDE
}
