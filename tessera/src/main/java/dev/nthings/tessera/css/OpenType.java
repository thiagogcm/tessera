package dev.nthings.tessera.css;

import org.owasp.encoder.Encode;

/// One setting in a list of OpenType features or variable font axes. Tags are four printable ASCII
/// characters. Case and spaces matter, and the font determines which tags it supports.
public sealed interface OpenType extends CssValue {

  /// A coordinate on a variable font axis. Prefer fontWeight and fontStretch for ordinary weight
  /// and width changes. An explicit axis setting takes priority over those properties.
  record Axis(String tag, double coordinate) implements OpenType {
    public Axis {
      checkTag(tag);
      if (!Double.isFinite(coordinate)) {
        throw new IllegalArgumentException("Font axis coordinate must be finite");
      }
    }

    @Override
    public String toCss() {
      return quoted(tag) + " " + CssNumber.of(coordinate).toCss();
    }
  }

  /// An OpenType feature. Zero disables the feature, one enables it and larger values select a
  /// particular alternative when the font provides one.
  record Feature(String tag, int value) implements OpenType {
    public Feature {
      checkTag(tag);
      if (value < 0) {
        throw new IllegalArgumentException("Font feature value must be nonnegative");
      }
    }

    @Override
    public String toCss() {
      return quoted(tag) + " " + value;
    }
  }

  private static void checkTag(String tag) {
    if (tag.length() != 4 || tag.chars().anyMatch(c -> c < 32 || c > 126)) {
      throw new IllegalArgumentException("Expected four printable ASCII characters in a font tag");
    }
  }

  private static String quoted(String tag) {
    return "\"" + Encode.forCssString(tag) + "\"";
  }
}
