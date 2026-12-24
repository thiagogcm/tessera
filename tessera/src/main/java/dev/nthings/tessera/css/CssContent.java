package dev.nthings.tessera.css;

import java.util.List;
import org.owasp.encoder.Encode;

/// A `content` value: text, a counter, or a string custom property, combined as needed. Set it with
/// [Styled#content(CssContent)]. Build values with the static factories.
public sealed interface CssContent extends CssValue permits CssText {

  /// A quoted, CSS-escaped string, such as `"Slide "`.
  static CssContent text(String value) {
    return new CssText("\"" + Encode.forCssString(value) + "\"");
  }

  /// `""`.
  static CssContent empty() {
    return text("");
  }

  /// `counter(name)`, the counter's current value.
  static CssContent counter(Counter counter) {
    return CssText.function("counter", counter);
  }

  /// `var(--name)` of a string-valued custom property.
  static CssContent property(CustomProperty customProperty) {
    return CssText.function("var", customProperty);
  }

  /// The parts joined with spaces.
  static CssContent sequence(CssContent... parts) {
    return new CssText(CssText.joined(" ", List.of(parts)));
  }

  /// `"glyph" / ""`: a glyph hidden from assistive technology.
  static CssContent decorative(String glyph) {
    return withAlternative(text(glyph), empty());
  }

  /// `"glyph" / "name"`: a glyph that assistive technology announces as `name`.
  static CssContent labelled(String glyph, String name) {
    return withAlternative(text(glyph), text(name));
  }

  /// `content / "alternative"`: `content` that assistive technology reads as the concatenation of
  /// `alternative`.
  static CssContent withAlternative(CssContent content, CssContent... alternative) {
    return new CssText(content.toCss() + " / " + sequence(alternative).toCss());
  }
}
