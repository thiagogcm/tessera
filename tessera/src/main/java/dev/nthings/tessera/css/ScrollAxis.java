package dev.nthings.tessera.css;

/// The axes a scroller snaps on ([Styled#scrollSnapMandatory(ScrollAxis)]) and a snap target can be
/// snapped on ([Container#snapped(ScrollAxis)]).
public enum ScrollAxis implements CssKeyword {
  X,
  Y,
  BLOCK,
  INLINE,
  BOTH
}
