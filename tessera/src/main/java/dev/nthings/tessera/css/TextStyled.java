package dev.nthings.tessera.css;

import static dev.nthings.tessera.css.StyleTarget.put;

import dev.nthings.tessera.internal.css.Tint;

/// Typography, text color, alignment, wrapping, and decoration. Part of [Styled].
///
/// @param <SELF> concrete element or style builder type
interface TextStyled<SELF extends TextStyled<SELF>> extends StyleTarget<SELF> {

  /// Applies only the text properties set by `typography`.
  default SELF typography(Typography typography) {
    return styles(typography::configure);
  }

  /// `color`, the text color. Use [CssColor#contrast()] for text on a filled background.
  default SELF textColor(CssColor color) {
    return put(this, CssProperty.COLOR, color);
  }

  /// `font-size`.
  default SELF fontSize(CssLength size) {
    return put(this, CssProperty.FONT_SIZE, size);
  }

  /// `font: inherit`, making a control follow its parent's font and line height. Apply any
  /// individual overrides after this shorthand.
  default SELF fontInherit() {
    return put(this, CssProperty.FONT, "inherit");
  }

  /// `font-family`, a stack of families or a font family token.
  default SELF fontFamily(FontStack family) {
    return put(this, CssProperty.FONT_FAMILY, family);
  }

  /// Takes the parent's font family.
  default SELF fontFamilyInherit() {
    return put(this, CssProperty.FONT_FAMILY, "inherit");
  }

  /// `font-weight`, from 1 to 1000, such as 400 or 600.
  default SELF fontWeight(int weight) {
    if (weight < 1 || weight > 1000) {
      throw new IllegalArgumentException("Font weight must be from 1 to 1000: " + weight);
    }
    return put(this, CssProperty.FONT_WEIGHT, Integer.toString(weight));
  }

  /// `font-style`.
  default SELF fontStyle(FontStyle style) {
    return put(this, CssProperty.FONT_STYLE, style);
  }

  /// `font-optical-sizing`, for fonts with an optical size axis.
  default SELF opticalSizing(OpticalSizing sizing) {
    return put(this, CssProperty.FONT_OPTICAL_SIZING, sizing);
  }

  /// Sets the complete `font-variation-settings` list, replacing any earlier axes.
  default SELF fontAxes(OpenType.Axis first, OpenType.Axis... rest) {
    return put(this, CssProperty.FONT_VARIATION_SETTINGS, first, rest);
  }

  /// Sets the complete `font-feature-settings` list, replacing any earlier features.
  default SELF fontFeatures(OpenType.Feature first, OpenType.Feature... rest) {
    return put(this, CssProperty.FONT_FEATURE_SETTINGS, first, rest);
  }

  /// `font-variant-numeric: tabular-nums`: equal-width digits, so columns of numbers line up.
  default SELF tabularNums() {
    return put(this, CssProperty.FONT_VARIANT_NUMERIC, "tabular-nums");
  }

  /// A unitless line height, a finite, nonnegative multiple of the font size.
  default SELF lineHeight(double multiple) {
    return put(this, CssProperty.LINE_HEIGHT, CssText.nonNegative("Line height", multiple, ""));
  }

  /// A unitless line height from a number or number token.
  default SELF lineHeight(CssNumber multiple) {
    return lineHeightValue(multiple.toCss());
  }

  /// A length or percentage. Descendants inherit the computed length, even if their font size
  /// changes. Use [#lineHeight(double)] for a multiple of each descendant's own font size.
  default SELF lineHeight(CssLength height) {
    return lineHeightValue(textLength(height));
  }

  private SELF lineHeightValue(String value) {
    if (value.startsWith("-")) {
      throw new IllegalArgumentException("Line height must be nonnegative: " + value);
    }
    return put(this, CssProperty.LINE_HEIGHT, value);
  }

  /// Indents the first line from the inline start edge. A negative indent outdents it.
  default SELF textIndent(CssLength indent) {
    return put(this, CssProperty.TEXT_INDENT, textLength(indent));
  }

  /// Additional space between words. A negative length tightens spacing.
  default SELF wordSpacing(CssLength spacing) {
    var value = textLength(spacing);
    if (value.contains("%")) {
      throw new IllegalArgumentException("Word spacing needs a length: " + value);
    }
    return put(this, CssProperty.WORD_SPACING, value);
  }

  private static String textLength(CssLength length) {
    var value = length.toCss();
    if (value.equals("auto") || value.contains("anchor(")) {
      throw new IllegalArgumentException("Expected a text length: " + value);
    }
    return value;
  }

  /// Sets the writing mode. Logical sizes and spacing follow its inline and block axes.
  default SELF writingMode(WritingMode mode) {
    return put(this, CssProperty.WRITING_MODE, mode);
  }

  /// `text-align`.
  default SELF textAlign(TextAlign alignment) {
    return put(this, CssProperty.TEXT_ALIGN, alignment);
  }

  /// `text-wrap`: [TextWrap#BALANCE] for headings, [TextWrap#PRETTY] for body text.
  default SELF textWrap(TextWrap wrap) {
    return put(this, CssProperty.TEXT_WRAP, wrap);
  }

  /// `text-transform`, controlling letter casing.
  default SELF textTransform(TextTransform transform) {
    return put(this, CssProperty.TEXT_TRANSFORM, transform);
  }

  /// `text-overflow: ellipsis`, marking clipped single-line inline overflow. Pair with
  /// `overflow(Overflow.HIDDEN)` and `whiteSpace(WhiteSpace.NOWRAP)`.
  default SELF textOverflowEllipsis() {
    return put(this, CssProperty.TEXT_OVERFLOW, "ellipsis");
  }

  /// `white-space`.
  default SELF whiteSpace(WhiteSpace mode) {
    return put(this, CssProperty.WHITE_SPACE, mode);
  }

  /// `text-decoration-line: none`, such as for links styled as buttons.
  default SELF textDecorationNone() {
    return put(this, CssProperty.TEXT_DECORATION_LINE, "none");
  }

  /// Underlines at `offset` from the baseline; color and thickness come from the cascade.
  default SELF underlineOffset(CssLength offset) {
    return styles(style ->
        style
            .put(CssProperty.TEXT_DECORATION_LINE, "underline")
            .put(CssProperty.TEXT_UNDERLINE_OFFSET, offset));
  }

  /// Sets a highlight background, a translucent tint of the tone's color (so it follows the light
  /// or dark scheme), with `padding-inline: var(--space-1)` and `border-radius: var(--radius-sm)`.
  /// The text takes `TEXT_PRIMARY`, the color the theme contrast check measures on the tint, so a
  /// highlighted `<mark>` does not keep the browser's fixed mark color.
  default SELF highlight(Tone tone) {
    return styles(style ->
        style
            .put(CssProperty.BACKGROUND, Tint.HIGHLIGHT.fill(tone))
            .put(CssProperty.COLOR, Tokens.TEXT_PRIMARY)
            .put(CssProperty.PADDING_INLINE, Tokens.SPACE_1)
            .put(CssProperty.BORDER_RADIUS, Tokens.RADIUS_SM));
  }

  /// A solid underline that follows the element's text color as it changes.
  default SELF underline() {
    return underline(UnderlineStyle.SOLID, CssColor.currentColor());
  }

  /// Underlines in `color` with `lineStyle`, `0.1em` thick, offset `0.18em` from the baseline, with
  /// `text-decoration-skip-ink: auto`. [#underlineOffset(CssLength)] sets only the offset, keeping
  /// the cascade's color and thickness.
  default SELF underline(UnderlineStyle lineStyle, CssColor color) {
    return styles(style ->
        style
            .put(CssProperty.TEXT_DECORATION_LINE, "underline")
            .put(CssProperty.TEXT_DECORATION_STYLE, lineStyle)
            .put(CssProperty.TEXT_DECORATION_COLOR, color)
            .put(CssProperty.TEXT_DECORATION_THICKNESS, CssLength.em(0.1))
            .put(CssProperty.TEXT_UNDERLINE_OFFSET, CssLength.em(0.18))
            .put(CssProperty.TEXT_DECORATION_SKIP_INK, "auto"));
  }

  /// A solid strikethrough in the muted text token.
  default SELF strikethrough() {
    return strikethrough(Tokens.TEXT_MUTED);
  }

  /// A solid strikethrough in `color`, `0.09em` thick.
  default SELF strikethrough(CssColor color) {
    return styles(style ->
        style
            .put(CssProperty.TEXT_DECORATION_LINE, "line-through")
            .put(CssProperty.TEXT_DECORATION_STYLE, UnderlineStyle.SOLID)
            .put(CssProperty.TEXT_DECORATION_COLOR, color)
            .put(CssProperty.TEXT_DECORATION_THICKNESS, CssLength.em(0.09)));
  }

  /// `font-stretch` as a finite, nonnegative percentage of normal width, such as 87.5 for
  /// semi-condensed. The font needs a width axis or faces of different widths.
  default SELF fontStretch(double percent) {
    return put(this, CssProperty.FONT_STRETCH, CssText.nonNegative("Font stretch", percent, "%"));
  }

  /// `letter-spacing`, the space added between characters. Negative values tighten large type.
  default SELF letterSpacing(CssLength spacing) {
    return put(this, CssProperty.LETTER_SPACING, spacing);
  }

  /// `vertical-align`, for inline content and table cells.
  default SELF verticalAlign(VerticalAlign alignment) {
    return put(this, CssProperty.VERTICAL_ALIGN, alignment);
  }

  /// `overflow-wrap: break-word`: a word too long for its line breaks, but still counts in full
  /// when the box takes its size from its content, as a table column does.
  default SELF overflowWrapBreakWord() {
    return put(this, CssProperty.OVERFLOW_WRAP, "break-word");
  }

  /// `overflow-wrap: anywhere`: a word too long for its line breaks, and the box may shrink to it.
  default SELF overflowWrapAnywhere() {
    return put(this, CssProperty.OVERFLOW_WRAP, "anywhere");
  }
}
