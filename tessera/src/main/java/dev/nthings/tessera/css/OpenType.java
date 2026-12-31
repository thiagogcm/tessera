package dev.nthings.tessera.css;

/// One setting in a list of OpenType features or variable font axes. Tags are four printable ASCII
/// characters. Case and spaces matter, and the font determines which tags it supports.
public sealed interface OpenType extends CssValue {

  /// A coordinate on a variable font axis. Prefer fontWeight and fontStretch for ordinary weight
  /// and width changes. An explicit axis setting takes priority over those properties.
  record Axis(String tag, double coordinate) implements OpenType {
    public Axis {
      CssIdent.requireFontTag(tag);
      if (!Double.isFinite(coordinate)) {
        throw new IllegalArgumentException("Font axis coordinate must be finite: " + coordinate);
      }
    }

    @Override
    public String toCss() {
      return CssText.spaced(CssText.quoted(tag), CssNumber.of(coordinate)).toCss();
    }
  }

  /// An OpenType feature. Zero disables the feature, one enables it and larger values select a
  /// particular alternative when the font provides one.
  record Feature(String tag, int value) implements OpenType {
    public Feature {
      CssIdent.requireFontTag(tag);
      if (value < 0) {
        throw new IllegalArgumentException("Font feature value must be nonnegative: " + value);
      }
    }

    @Override
    public String toCss() {
      return CssText.spaced(CssText.quoted(tag), CssNumber.of(value)).toCss();
    }
  }
}
