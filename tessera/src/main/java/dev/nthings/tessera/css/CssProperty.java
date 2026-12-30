package dev.nthings.tessera.css;

import dev.nthings.tessera.internal.foundation.Identifiers;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// The CSS properties [Declarations] can declare. Declarations are emitted in constant order, and
/// every shorthand precedes its longhands, so a longhand written after its shorthand wins in the
/// cascade. Writing a shorthand removes its longhands ([#longhands()]), so the last call wins
/// either way.
enum CssProperty {
  COLOR_SCHEME,
  CONTENT,
  DISPLAY,
  POSITION,
  INSET,
  INSET_BLOCK_START,
  INSET_BLOCK_END,
  INSET_INLINE_START,
  INSET_INLINE_END,
  Z_INDEX,
  OVERFLOW,
  OVERFLOW_X,
  OVERFLOW_Y,
  OVERFLOW_ANCHOR,
  SCROLL_TIMELINE,
  TIMELINE_SCOPE,

  SCROLL_BEHAVIOR,
  SCROLL_SNAP_TYPE,
  SCROLL_SNAP_ALIGN,
  SCROLL_MARGIN_BLOCK_START,
  SCROLL_MARGIN_BLOCK_END,
  SCROLL_PADDING_BLOCK_START,
  SCROLL_TARGET_GROUP,
  SCROLL_MARKER_GROUP,
  OVERSCROLL_BEHAVIOR_X,
  SCROLLBAR_GUTTER,
  SCROLLBAR_WIDTH,
  SCROLLBAR_COLOR,
  LIST_STYLE,
  COUNTER_RESET,
  COUNTER_INCREMENT,
  FLEX_DIRECTION,
  FLEX_WRAP,
  FLEX_BASIS,
  ALIGN_ITEMS,
  JUSTIFY_CONTENT,
  ALIGN_SELF,
  JUSTIFY_SELF,
  FLEX_GROW,
  FLEX_SHRINK,
  ORDER,
  GRID_TEMPLATE_COLUMNS,
  GRID_TEMPLATE_ROWS,
  GRID_TEMPLATE_AREAS,
  GRID_COLUMN,
  GRID_ROW,
  GAP,
  ROW_GAP,
  COLUMN_GAP,
  INLINE_SIZE,
  BLOCK_SIZE,
  MIN_INLINE_SIZE,
  MAX_INLINE_SIZE,
  MIN_BLOCK_SIZE,
  MAX_BLOCK_SIZE,
  ASPECT_RATIO,
  OBJECT_FIT,
  OBJECT_POSITION,
  CONTENT_VISIBILITY,
  CONTAIN_INTRINSIC_BLOCK_SIZE,
  PADDING_INLINE,
  PADDING_BLOCK,
  PADDING_BLOCK_START,
  PADDING_INLINE_START,
  PADDING_BLOCK_END,
  PADDING_INLINE_END,
  MARGIN_INLINE,
  MARGIN_BLOCK,
  MARGIN_BLOCK_START,
  MARGIN_BLOCK_END,
  MARGIN_INLINE_START,
  MARGIN_INLINE_END,
  BACKGROUND,
  BACKGROUND_IMAGE,
  BACKGROUND_SIZE,
  BACKGROUND_POSITION,
  BACKGROUND_REPEAT,
  BACKGROUND_ORIGIN,
  BACKGROUND_CLIP,
  BACKGROUND_ATTACHMENT,
  BACKGROUND_COLOR,
  MASK,
  MASK_IMAGE,
  MASK_POSITION,
  MASK_SIZE,
  MASK_REPEAT,
  MASK_ORIGIN,
  MASK_CLIP,
  MASK_MODE,
  MASK_COMPOSITE,
  CLIP_PATH,
  ISOLATION,
  MIX_BLEND_MODE,
  FILTER,
  BACKDROP_FILTER,
  COLOR,
  FILL,
  STROKE,
  STOP_COLOR,
  VECTOR_EFFECT,
  STROKE_WIDTH,
  STROKE_DASHARRAY,
  STROKE_DASHOFFSET,
  FONT,
  FONT_FAMILY,
  FONT_SIZE,
  FONT_STYLE,
  FONT_WEIGHT,
  FONT_STRETCH,
  FONT_OPTICAL_SIZING,
  FONT_VARIATION_SETTINGS,
  FONT_FEATURE_SETTINGS,
  FONT_VARIANT_NUMERIC,
  LINE_HEIGHT,
  LETTER_SPACING,
  WORD_SPACING,
  TEXT_INDENT,
  WRITING_MODE,
  TEXT_ALIGN,
  TEXT_TRANSFORM,
  VERTICAL_ALIGN,
  TEXT_WRAP,
  TEXT_OVERFLOW,
  WHITE_SPACE,
  OVERFLOW_WRAP,
  TEXT_DECORATION_LINE,
  TEXT_DECORATION_STYLE,
  TEXT_DECORATION_COLOR,
  TEXT_DECORATION_THICKNESS,
  TEXT_UNDERLINE_OFFSET,
  TEXT_DECORATION_SKIP_INK,
  BORDER,
  BORDER_COLOR,
  BORDER_BLOCK_START,
  BORDER_BLOCK_END,
  BORDER_INLINE_START,
  BORDER_INLINE_END,
  TABLE_LAYOUT,
  BORDER_COLLAPSE,
  BORDER_SPACING,
  BORDER_RADIUS,
  BOX_SHADOW,
  OUTLINE,
  OUTLINE_OFFSET,
  OPACITY,
  TRANSFORM,
  TRANSFORM_ORIGIN,
  TRANSLATE,
  CURSOR,
  TOUCH_ACTION,

  POINTER_EVENTS,
  TRANSITION_PROPERTY,
  TRANSITION_DURATION,
  TRANSITION_TIMING_FUNCTION,
  TRANSITION_DELAY,
  TRANSITION_BEHAVIOR,
  ANIMATION,
  ANIMATION_DURATION,
  ANIMATION_TIMING_FUNCTION,
  ANIMATION_DELAY,
  ANIMATION_ITERATION_COUNT,
  ANIMATION_DIRECTION,
  ANIMATION_TIMELINE,
  ANIMATION_RANGE,
  CONTAINER,
  ANCHOR_NAME,
  POSITION_ANCHOR,
  POSITION_AREA,
  POSITION_TRY_FALLBACKS,
  VIEW_TRANSITION_NAME,
  VIEW_TRANSITION_CLASS,
  APPEARANCE,
  ACCENT_COLOR,
  RESIZE,
  FIELD_SIZING,
  TIMELINE_TRIGGER,
  ANIMATION_TRIGGER;

  private static final Map<String, CssProperty> BY_NAME = new HashMap<>();

  static {
    for (var property : values()) {
      BY_NAME.put(property.cssName(), property);
    }
  }

  static @Nullable CssProperty named(String name) {
    return BY_NAME.get(name);
  }

  private final String cssName = Identifiers.fromConstant(name());

  /// The kebab-case CSS property name, such as `padding-inline`.
  String cssName() {
    return cssName;
  }

  /// The declarable properties that writing this one removes; empty for a longhand. `border-color`
  /// and the side borders overlap without either containing the other, so neither clears the other
  /// and a side border keeps its own color. A [Transition] and an [Animation] write their first
  /// property and then only the others they need, so that first property clears the rest of the
  /// value it replaces.
  List<CssProperty> longhands() {
    return switch (this) {
      case INSET ->
          List.of(INSET_BLOCK_START, INSET_BLOCK_END, INSET_INLINE_START, INSET_INLINE_END);
      case OVERFLOW -> List.of(OVERFLOW_X, OVERFLOW_Y);
      case FONT ->
          List.of(
              FONT_FAMILY,
              FONT_SIZE,
              FONT_STYLE,
              FONT_WEIGHT,
              FONT_STRETCH,
              FONT_OPTICAL_SIZING,
              FONT_VARIATION_SETTINGS,
              FONT_FEATURE_SETTINGS,
              FONT_VARIANT_NUMERIC,
              LINE_HEIGHT);
      case GAP -> List.of(ROW_GAP, COLUMN_GAP);
      case PADDING_INLINE -> List.of(PADDING_INLINE_START, PADDING_INLINE_END);
      case PADDING_BLOCK -> List.of(PADDING_BLOCK_START, PADDING_BLOCK_END);
      case MARGIN_INLINE -> List.of(MARGIN_INLINE_START, MARGIN_INLINE_END);
      case MARGIN_BLOCK -> List.of(MARGIN_BLOCK_START, MARGIN_BLOCK_END);
      case BACKGROUND ->
          List.of(
              BACKGROUND_IMAGE,
              BACKGROUND_SIZE,
              BACKGROUND_POSITION,
              BACKGROUND_REPEAT,
              BACKGROUND_ORIGIN,
              BACKGROUND_CLIP,
              BACKGROUND_ATTACHMENT,
              BACKGROUND_COLOR);
      case MASK ->
          List.of(
              MASK_IMAGE,
              MASK_POSITION,
              MASK_SIZE,
              MASK_REPEAT,
              MASK_ORIGIN,
              MASK_CLIP,
              MASK_MODE,
              MASK_COMPOSITE);
      case BORDER ->
          List.of(
              BORDER_COLOR,
              BORDER_BLOCK_START,
              BORDER_BLOCK_END,
              BORDER_INLINE_START,
              BORDER_INLINE_END);
      case TRANSITION_PROPERTY ->
          List.of(
              TRANSITION_DURATION,
              TRANSITION_TIMING_FUNCTION,
              TRANSITION_DELAY,
              TRANSITION_BEHAVIOR);
      case ANIMATION ->
          List.of(
              ANIMATION_DURATION,
              ANIMATION_TIMING_FUNCTION,
              ANIMATION_DELAY,
              ANIMATION_ITERATION_COUNT,
              ANIMATION_DIRECTION,
              ANIMATION_TIMELINE,
              ANIMATION_RANGE,
              TIMELINE_TRIGGER,
              ANIMATION_TRIGGER);
      default -> List.of();
    };
  }
}
