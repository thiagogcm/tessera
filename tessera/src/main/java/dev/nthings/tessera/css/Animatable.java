package dev.nthings.tessera.css;

/// Properties a [Transition] can animate.
public enum Animatable implements CssKeyword {
  BACKGROUND,
  BACKGROUND_COLOR,
  COLOR,
  FILL,
  STROKE,
  STROKE_DASHOFFSET,
  BORDER_COLOR,
  OUTLINE_COLOR,
  BOX_SHADOW,
  BACKDROP_FILTER,
  CLIP_PATH,
  FONT_WEIGHT,
  FONT_STRETCH,
  /// The axes set with [Styled#fontAxes]. The browser interpolates them when both states list the
  /// same tags; otherwise the change is discrete.
  FONT_VARIATION_SETTINGS,
  LETTER_SPACING,
  OPACITY,
  TRANSFORM,
  TRANSLATE,
  INSET,
  INLINE_SIZE,
  BLOCK_SIZE,
  GRID_TEMPLATE_ROWS,
  CONTENT_VISIBILITY,
  DISPLAY,
  OVERLAY
}
