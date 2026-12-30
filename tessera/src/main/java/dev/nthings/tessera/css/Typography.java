package dev.nthings.tessera.css;

import com.google.errorprone.annotations.CheckReturnValue;
import org.jspecify.annotations.Nullable;

/// An immutable text style. Start with [#of(FontStack)] or [#empty()] and keep the result of each
/// call. Unspecified properties follow the cascade. Styles that set the same values are equal. Use
/// [Styled#typography(Typography)] or pass the style directly wherever a [StyleBlock] is accepted.
@CheckReturnValue
public final class Typography implements StyleBlock {
  private static final Typography EMPTY = new Typography(new Declarations());

  /// The label style for controls and callout titles.
  public static final Typography LABEL =
      of(Tokens.CONTROL_FAMILY)
          .size(Tokens.CONTROL_FONT_SIZE)
          .weight(600)
          .lineHeight(Tokens.CONTROL_LINE_HEIGHT)
          .tracking(Tokens.CONTROL_TRACKING);

  private final Declarations settings;

  private Typography(Declarations settings) {
    this.settings = settings;
  }

  /// A style that leaves all properties alone.
  public static Typography empty() {
    return EMPTY;
  }

  /// A style that sets just the font family.
  public static Typography of(FontStack family) {
    return empty().family(family);
  }

  private Typography with(StyleBlock change) {
    var next = new Declarations().mergeFrom(settings);
    change.configure(next);
    return new Typography(next);
  }

  /// Sets a fallback stack or a family token.
  public Typography family(FontStack family) {
    return with(s -> s.fontFamily(family));
  }

  /// Sets the font size, including fluid sizes and tokens.
  public Typography size(CssLength size) {
    return with(s -> s.fontSize(size));
  }

  /// Sets the numeric font weight, between 1 and 1000.
  public Typography weight(int weight) {
    return with(s -> s.fontWeight(weight));
  }

  /// Sets the width as a percentage of normal width.
  public Typography stretch(double percent) {
    return with(s -> s.fontStretch(percent));
  }

  /// Sets unitless line height, a finite, nonnegative multiple of the font size.
  public Typography lineHeight(double multiple) {
    return with(s -> s.lineHeight(multiple));
  }

  /// Sets unitless line height from a number or token.
  public Typography lineHeight(CssNumber multiple) {
    return with(s -> s.lineHeight(multiple));
  }

  /// Sets a line height that descendants inherit as a computed length.
  public Typography lineHeight(CssLength height) {
    return with(s -> s.lineHeight(height));
  }

  /// Sets the first-line indentation.
  public Typography textIndent(CssLength indent) {
    return with(s -> s.textIndent(indent));
  }

  /// Sets the space added between words.
  public Typography wordSpacing(CssLength spacing) {
    return with(s -> s.wordSpacing(spacing));
  }

  /// Sets the writing mode for this text.
  public Typography writingMode(WritingMode mode) {
    return with(s -> s.writingMode(mode));
  }

  /// Sets the space added between characters.
  public Typography tracking(CssLength spacing) {
    return with(s -> s.letterSpacing(spacing));
  }

  /// Chooses how to break lines.
  public Typography wrap(TextWrap wrap) {
    return with(s -> s.textWrap(wrap));
  }

  /// Controls automatic optical sizing.
  public Typography opticalSizing(OpticalSizing sizing) {
    return with(s -> s.opticalSizing(sizing));
  }

  /// Replaces the complete list of variation axes.
  public Typography axes(OpenType.Axis first, OpenType.Axis... rest) {
    return with(s -> s.fontAxes(first, rest));
  }

  /// Replaces the complete list of OpenType features.
  public Typography features(OpenType.Feature first, OpenType.Feature... rest) {
    return with(s -> s.fontFeatures(first, rest));
  }

  @Override
  public void configure(Declarations style) {
    style.mergeFrom(settings);
  }

  @Override
  public boolean equals(@Nullable Object other) {
    return other instanceof Typography typography && typography.toString().equals(toString());
  }

  @Override
  public int hashCode() {
    return toString().hashCode();
  }

  /// The declarations this style writes, as CSS.
  @Override
  public String toString() {
    return settings.toCssBlockBody();
  }
}
