package dev.nthings.tessera.css;

import com.google.errorprone.annotations.CheckReturnValue;

/// A CSS length: a dimension (`px`, `rem`, ...), `auto`, `clamp()` from [#fluid], `min()` or
/// `max()`, `calc()` from [#plus], [#minus], [#times], and [#dividedBy], `round()` from [#roundUp],
/// `anchor()` from [#anchor], or a length token ([DesignToken.Length]). Build values with the
/// static factories.
@CheckReturnValue
public sealed interface CssLength extends CssValue, GridTrack
    permits CssText, CssPercentage, DesignToken.Length {

  /// `calc(this + other)`.
  default CssLength plus(CssLength other) {
    return calc(this, " + ", operand(other));
  }

  /// `calc(this - other)`.
  default CssLength minus(CssLength other) {
    return calc(this, " - ", operand(other));
  }

  /// `calc(this * factor)`.
  default CssLength times(CssNumber factor) {
    return calc(this, " * ", factor.toCss());
  }

  /// `calc(this / divisor)`.
  default CssLength dividedBy(CssNumber divisor) {
    return calc(this, " / ", divisor.toCss());
  }

  /// Edge of the position anchor that `anchor()` resolves to.
  enum AnchorSide implements CssKeyword {
    TOP,
    BOTTOM,
    LEFT,
    RIGHT,
    CENTER,
    /// The anchor's edge on the same side as the inset property, such as its inline-start edge for
    /// `inset-inline-start`, in either writing direction.
    INSIDE
  }

  /// `round(up, this, step)`: the smallest multiple of a positive step at least this large.
  default CssLength roundUp(CssLength step) {
    return new CssText("round(up, " + toCss() + ", " + step.toCss() + ")");
  }

  /// A length in pixels, such as `12px`.
  static CssLength px(double value) {
    return CssText.of(value, "px");
  }

  /// A length in root font sizes, such as `1rem`.
  static CssLength rem(double value) {
    return CssText.of(value, "rem");
  }

  /// A length in the element's font size, such as `1em`.
  static CssLength em(double value) {
    return CssText.of(value, "em");
  }

  /// A length in the width of the `0` glyph, such as `2ch`.
  static CssLength ch(double value) {
    return CssText.of(value, "ch");
  }

  /// A multiple of the element's computed line height, such as `1.5lh`.
  static CssLength lh(double value) {
    return CssText.of(value, "lh");
  }

  /// A percentage, such as `50%`.
  static CssLength pct(double value) {
    return new CssPercentage(value);
  }

  /// A percentage of the nearest query container's inline size, such as `50cqi`.
  static CssLength cqi(double value) {
    return CssText.of(value, "cqi");
  }

  /// A percentage of the dynamic viewport height, such as `100dvh`.
  static CssLength dvh(double value) {
    return CssText.of(value, "dvh");
  }

  /// A percentage of the dynamic viewport width, such as `100dvw`.
  static CssLength dvw(double value) {
    return CssText.of(value, "dvw");
  }

  /// `0px`, valid wherever a length is, including inside `calc()`.
  static CssLength zero() {
    return px(0);
  }

  /// `auto`. Not valid for padding or gap; the methods that take those do not reject it.
  static CssLength auto() {
    return new CssText("auto");
  }

  /// `clamp(min, preferred, max)`: `preferred`, kept between `min` and `max`.
  static CssLength fluid(CssLength min, CssLength preferred, CssLength max) {
    return CssText.function("clamp", min, preferred, max);
  }

  /// `min(first, second)`.
  static CssLength min(CssLength first, CssLength second) {
    return CssText.function("min", first, second);
  }

  /// `max(first, second)`.
  static CssLength max(CssLength first, CssLength second) {
    return CssText.function("max", first, second);
  }

  /// `anchor(side)`: an edge of the position anchor, for inset properties such as
  /// [Styled#insetBlockStart(CssLength)].
  static CssLength anchor(AnchorSide side) {
    return CssText.function("anchor", side);
  }

  /// `anchor(--name side)`: an edge of the element named `anchor`, so one box can span two anchors.
  static CssLength anchor(Anchor anchor, AnchorSide side) {
    return new CssText("anchor(" + anchor.toCss() + " " + side.toCss() + ")");
  }

  private static CssLength calc(CssLength left, String operator, String right) {
    return new CssText("calc(" + operand(left) + operator + right + ")");
  }

  /// The form of `length` as an operand inside `calc()`. A nested calculation keeps its
  /// parentheses, so nesting keeps evaluation order.
  private static String operand(CssLength length) {
    var css = length.toCss();
    return css.startsWith("calc(") ? css.substring("calc".length()) : css;
  }
}
